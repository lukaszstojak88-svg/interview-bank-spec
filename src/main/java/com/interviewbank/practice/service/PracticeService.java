package com.interviewbank.practice.service;

import com.interviewbank.category.service.CategoryService;
import com.interviewbank.claude.ClaudeGateway;
import com.interviewbank.claude.ClaudeProperties;
import com.interviewbank.claude.ClaudeRequest;
import com.interviewbank.claude.prompt.PromptTemplates;
import com.interviewbank.common.concurrency.InFlightGuard;
import com.interviewbank.common.exception.ConflictException;
import com.interviewbank.common.exception.InvalidRequestException;
import com.interviewbank.draw.service.DrawService;
import com.interviewbank.draw.web.dto.QuestionSetResponse;
import com.interviewbank.practice.AnswerStatus;
import com.interviewbank.practice.PointStatus;
import com.interviewbank.practice.persistence.EvaluationSnapshot;
import com.interviewbank.practice.persistence.PracticeAnswerEntity;
import com.interviewbank.practice.persistence.PracticeAnswerRepository;
import com.interviewbank.practice.persistence.PracticeSessionEntity;
import com.interviewbank.practice.persistence.PracticeSessionRepository;
import com.interviewbank.practice.service.evaluation.AnswerEvaluation;
import com.interviewbank.practice.service.evaluation.AnswerEvaluationValidator;
import com.interviewbank.practice.web.dto.AnswerResultResponse;
import com.interviewbank.practice.web.dto.SessionStateResponse;
import com.interviewbank.practice.web.dto.SessionSummaryResponse;
import com.interviewbank.practice.web.dto.StartSessionRequest;
import com.interviewbank.question.Language;
import com.interviewbank.question.web.dto.QuestionResponse;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Practice sessions (FR-024–FR-030): start on a saved or newly drawn set, answer or skip each question once, see
 * the evaluation and the summary. The score comes from {@link ScoringPolicy}, never from the AI (FR-028); the
 * candidate's answer is data inside {@code <answer>} (FR-029) and never reaches the logs (FR-040).
 * <p>
 * Not transactional as a whole: no database transaction stays open during the AI call. The answer is written in
 * one short transaction afterwards, and the unique key turns a parallel second answer into a conflict.
 */
@Service
public class PracticeService {

    static final String OPERATION = "evaluate-answer";
    /** Operation name in the key of the "in progress" lock (research.md D9). */
    static final String IN_FLIGHT_OPERATION = "evaluate";
    static final int MAX_ANSWER_LENGTH = 4000;
    private static final Logger log = LoggerFactory.getLogger(PracticeService.class);
    private static final String USER_MESSAGE = "Evaluate the answer now.";

    private final PracticeSessionRepository sessions;
    private final PracticeAnswerRepository answers;
    private final DrawService draws;
    private final CategoryService categories;
    private final ClaudeGateway gateway;
    private final PromptTemplates prompts;
    private final ClaudeProperties claudeProperties;
    private final AnswerEvaluationValidator evaluationValidator;
    private final ScoringPolicy scoring;
    private final InFlightGuard inFlightGuard;
    private final TransactionTemplate transaction;
    private final Clock clock;

    @SuppressWarnings("java:S107") // collaborators of one use case
    public PracticeService(PracticeSessionRepository sessions, PracticeAnswerRepository answers, DrawService draws,
            CategoryService categories, ClaudeGateway gateway, PromptTemplates prompts,
            ClaudeProperties claudeProperties, AnswerEvaluationValidator evaluationValidator, ScoringPolicy scoring,
            InFlightGuard inFlightGuard, TransactionTemplate transaction, Clock clock) {
        this.sessions = sessions;
        this.answers = answers;
        this.draws = draws;
        this.categories = categories;
        this.gateway = gateway;
        this.prompts = prompts;
        this.claudeProperties = claudeProperties;
        this.evaluationValidator = evaluationValidator;
        this.scoring = scoring;
        this.inFlightGuard = inFlightGuard;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * Starts a new session on a saved set or on a set drawn now; every call creates a new session with a random
     * id (FR-024, FR-024a).
     *
     * @throws com.interviewbank.common.exception.NotFoundException when the set or a chosen category does not exist
     * @throws com.interviewbank.common.exception.UnprocessableException when the draw finds no question
     */
    public SessionStateResponse start(StartSessionRequest request) {
        if (!request.isOneSource()) {
            throw new InvalidRequestException("validation.practice.one-source");
        }
        QuestionSetResponse set = request.questionSetId() != null
                ? draws.get(request.questionSetId())
                : draws.draw(Objects.requireNonNull(request.draw()));
        PracticeSessionEntity session = sessions.save(
                new PracticeSessionEntity(UUID.randomUUID(), set.id(), clock.instant()));
        log.info("practice session started session={} set={} questions={}", session.getId(), set.id(),
                set.items().size());
        return state(new Context(session, set, List.of(), categories.namesBySlug()));
    }

    /** @throws SessionNotFoundException for an unknown, removed or malformed id */
    public SessionStateResponse state(String publicId) {
        return state(load(publicId));
    }

    /**
     * {@link #answer} for one client: while an evaluation of this session runs, another one from the same client is
     * a {@link ConflictException} instead of a second AI call (FR-012). REST and the form use this method.
     */
    public AnswerResultResponse answerFor(String clientIp, String publicId, long questionId, String answerText) {
        return inFlightGuard.run(InFlightGuard.key(clientIp, IN_FLIGHT_OPERATION, publicId),
                () -> answer(publicId, questionId, answerText));
    }

    /**
     * Evaluates an answer with the AI, scores it in code and saves it with a snapshot of the evaluation. When the AI
     * fails nothing is saved, so the question can be answered again (scenario 8).
     *
     * @throws InvalidRequestException for an empty or too long answer, or a question outside the session
     * @throws ConflictException when the question was already answered or skipped
     */
    public AnswerResultResponse answer(String publicId, long questionId, String answerText) {
        if (answerText == null || answerText.isBlank()) {
            throw new InvalidRequestException("validation.practice.answer.blank");
        }
        if (answerText.length() > MAX_ANSWER_LENGTH) {
            throw new InvalidRequestException("validation.practice.answer.too-long", String.valueOf(MAX_ANSWER_LENGTH));
        }
        Context context = load(publicId);
        QuestionSetResponse.Item item = context.open(questionId);
        QuestionResponse question = item.question();

        AnswerEvaluation evaluation = gateway.completeJson(prompt(question, answerText), AnswerEvaluation.class);
        EvaluationSnapshot snapshot = evaluationValidator.validate(evaluation, question.goodAnswerPoints(),
                question.redFlags());
        int score = scoring.score(snapshot.statuses(), snapshot.redFlagsHit().size());

        PracticeAnswerEntity saved = save(context, PracticeAnswerEntity.answered(context.session().getId(),
                questionId, item.position(), answerText, score, snapshot, clock.instant()));
        log.info("practice answer evaluated session={} position={} score={} redFlags={}",
                context.session().getId(), item.position(), score, snapshot.redFlagsHit().size());
        return toResult(saved);
    }

    /**
     * Skips a question: score 0, no AI call, counted as 0 and listed for review in the summary (FR-026, FR-030).
     *
     * @throws InvalidRequestException for a question outside the session
     * @throws ConflictException when the question was already answered or skipped
     */
    public AnswerResultResponse skip(String publicId, long questionId) {
        Context context = load(publicId);
        QuestionSetResponse.Item item = context.open(questionId);
        PracticeAnswerEntity saved = save(context, PracticeAnswerEntity.skipped(context.session().getId(), questionId,
                item.position(), clock.instant()));
        log.debug("practice question skipped session={} position={}", context.session().getId(), item.position());
        return toResult(saved);
    }

    /** Summary of the answers given so far (FR-030). */
    public SessionSummaryResponse summary(String publicId) {
        Context context = load(publicId);
        Map<Long, QuestionSetResponse.Item> items = context.set().items().stream()
                .collect(Collectors.toMap(item -> item.question().id(), Function.identity()));
        List<SessionSummaryResponse.AnswerLine> lines = new ArrayList<>();
        List<SessionSummaryResponse.RedFlagHit> redFlags = new ArrayList<>();
        Set<String> topics = new LinkedHashSet<>();
        Map<String, List<Integer>> scoresByCategory = new LinkedHashMap<>();
        int covered = 0;
        int total = 0;
        for (PracticeAnswerEntity answer : context.answers()) {
            QuestionSetResponse.Item item = items.get(answer.getQuestionId());
            if (item == null) {
                continue; // the question was replaced in the set after it was answered
            }
            QuestionResponse question = item.question();
            String categoryName = context.categoryName(question.category());
            lines.add(new SessionSummaryResponse.AnswerLine(answer.getPosition(), question.id(), categoryName,
                    question.text(), answer.getStatus(), answer.getScore()));
            scoresByCategory.computeIfAbsent(question.category(), key -> new ArrayList<>()).add(answer.getScore());
            if (answer.getStatus() == AnswerStatus.SKIPPED) {
                total += question.goodAnswerPoints().size();
                topics.add(categoryName + ": " + question.text());
                continue;
            }
            EvaluationSnapshot evaluation = answer.getEvaluation();
            total += evaluation.points().size();
            for (EvaluationSnapshot.Point point : evaluation.points()) {
                if (point.status() == PointStatus.COVERED) {
                    covered++;
                } else {
                    topics.add(categoryName + ": " + point.text());
                }
            }
            evaluation.redFlagsHit().forEach(flag ->
                    redFlags.add(new SessionSummaryResponse.RedFlagHit(answer.getPosition(), categoryName, flag)));
        }
        List<SessionSummaryResponse.CategoryScore> byCategory = scoresByCategory.entrySet().stream()
                .map(entry -> new SessionSummaryResponse.CategoryScore(entry.getKey(),
                        context.categoryName(entry.getKey()), average(entry.getValue()), entry.getValue().size()))
                .sorted(Comparator.comparingInt(SessionSummaryResponse.CategoryScore::score).reversed())
                .toList();
        int skipped = (int) context.answers().stream().filter(a -> a.getStatus() == AnswerStatus.SKIPPED).count();
        log.debug("practice summary session={} completed={} of={} skipped={}", context.session().getId(),
                context.answers().size(), context.set().items().size(), skipped);
        return new SessionSummaryResponse(context.session().getPublicId(), context.set().id(),
                context.set().items().size(), context.answers().size(), skipped, averageOrNull(context.answers()),
                covered, total, List.copyOf(redFlags), byCategory, List.copyOf(lines), List.copyOf(topics));
    }

    private PracticeAnswerEntity save(Context context, PracticeAnswerEntity answer) {
        try {
            return Objects.requireNonNull(transaction.execute(status -> {
                PracticeAnswerEntity saved = answers.saveAndFlush(answer);
                PracticeSessionEntity session = sessions.findById(context.session().getId())
                        .orElseThrow(SessionNotFoundException::new);
                session.touch(clock.instant());
                if (context.answers().size() + 1 >= context.set().items().size()) {
                    session.finish(clock.instant());
                }
                return saved;
            }));
        } catch (DataIntegrityViolationException e) {
            // a parallel request answered or skipped the same question a moment earlier (uq_answer_session_question)
            throw new ConflictException("error.practice.already-answered");
        }
    }

    private Context load(String publicId) {
        PracticeSessionEntity session = parse(publicId).flatMap(sessions::findByPublicId)
                .orElseThrow(SessionNotFoundException::new);
        return new Context(session, draws.get(session.getQuestionSetId()),
                answers.findBySessionIdOrderByPositionAsc(session.getId()), categories.namesBySlug());
    }

    private static Optional<UUID> parse(String publicId) {
        try {
            return Optional.of(UUID.fromString(publicId));
        } catch (IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }
    }

    private SessionStateResponse state(Context context) {
        Map<Long, PracticeAnswerEntity> byQuestion = context.answers().stream()
                .collect(Collectors.toMap(PracticeAnswerEntity::getQuestionId, Function.identity()));
        List<SessionStateResponse.Item> items = context.set().items().stream().map(item -> {
            QuestionResponse q = item.question();
            PracticeAnswerEntity answer = byQuestion.get(q.id());
            return new SessionStateResponse.Item(item.position(), q.id(), q.category(),
                    context.categoryName(q.category()), q.difficulty(), q.language(), q.text(), q.timeMinutes(),
                    answer == null ? null : answer.getStatus(), answer == null ? null : toResult(answer));
        }).toList();
        Integer current = items.stream().filter(SessionStateResponse.Item::pending)
                .map(SessionStateResponse.Item::position).findFirst().orElse(null);
        PracticeSessionEntity session = context.session();
        return new SessionStateResponse(session.getPublicId(), context.set().id(), context.set().language(),
                items.size(), context.answers().size(), current, current == null, averageOrNull(context.answers()),
                items);
    }

    private ClaudeRequest prompt(QuestionResponse question, String answerText) {
        String system = prompts.render(OPERATION, Map.of(
                "point_count", String.valueOf(question.goodAnswerPoints().size()),
                "language", languageName(question.language()),
                "question", question.text(),
                "good_answer_points", bullets(question.goodAnswerPoints()),
                "red_flags", question.redFlags().isEmpty() ? "(none)" : bullets(question.redFlags()),
                "answer", answerText));
        return new ClaudeRequest(OPERATION, system, USER_MESSAGE, claudeProperties.temperatureEvaluate(),
                claudeProperties.maxTokens());
    }

    private static String bullets(List<String> items) {
        // one line per item, so a multi-line text cannot break the list
        return items.stream().map(item -> "- " + item.replaceAll("\\s+", " ").strip())
                .collect(Collectors.joining("\n"));
    }

    private static String languageName(Language language) {
        return switch (language) {
            case PL -> "Polish";
            case EN -> "English";
        };
    }

    private static AnswerResultResponse toResult(PracticeAnswerEntity answer) {
        EvaluationSnapshot evaluation = answer.getEvaluation();
        return new AnswerResultResponse(answer.getQuestionId(), answer.getPosition(), answer.getStatus(),
                answer.getScore(), answer.getAnswerText(),
                evaluation.points().stream().map(point -> new AnswerResultResponse.PointResult(point.text(),
                        point.status(), point.comment())).toList(),
                evaluation.redFlagsHit(), evaluation.feedback(), evaluation.betterAnswerHint());
    }

    private static @Nullable Integer averageOrNull(List<PracticeAnswerEntity> answers) {
        return answers.isEmpty() ? null : average(answers.stream().map(PracticeAnswerEntity::getScore).toList());
    }

    private static int average(List<Integer> scores) {
        return (int) Math.round(scores.stream().mapToInt(Integer::intValue).average().orElse(0));
    }

    /** A loaded session with its set (current content of the questions), answers so far and category names. */
    private record Context(PracticeSessionEntity session, QuestionSetResponse set, List<PracticeAnswerEntity> answers,
            Map<String, String> categoryNames) {

        /** The item of a question of this session that has no answer yet. */
        QuestionSetResponse.Item open(long questionId) {
            QuestionSetResponse.Item item = set.items().stream()
                    .filter(candidate -> candidate.question().id() == questionId).findFirst()
                    .orElseThrow(() -> new InvalidRequestException("error.practice.question-not-in-session",
                            String.valueOf(questionId)));
            if (answers.stream().anyMatch(answer -> answer.getQuestionId() == questionId)) {
                throw new ConflictException("error.practice.already-answered");
            }
            return item;
        }

        String categoryName(String slug) {
            return categoryNames.getOrDefault(slug, slug);
        }
    }
}
