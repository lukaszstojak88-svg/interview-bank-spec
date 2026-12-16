package com.interviewbank.draw.service;

import com.interviewbank.category.persistence.CategoryEntity;
import com.interviewbank.category.persistence.CategoryRepository;
import com.interviewbank.common.constant.AppConsts.Messages;
import com.interviewbank.common.exception.ConflictException;
import com.interviewbank.common.exception.NotFoundException;
import com.interviewbank.common.exception.UnprocessableException;
import com.interviewbank.common.i18n.ContentLanguageResolver;
import com.interviewbank.common.web.PageResponse;
import com.interviewbank.draw.persistence.DrawParams;
import com.interviewbank.draw.persistence.QuestionSetEntity;
import com.interviewbank.draw.persistence.QuestionSetRepository;
import com.interviewbank.draw.persistence.SetSummaryRow;
import com.interviewbank.draw.service.DrawStrategy.Candidate;
import com.interviewbank.draw.web.dto.DrawRequest;
import com.interviewbank.draw.web.dto.QuestionSetResponse;
import com.interviewbank.draw.web.dto.QuestionSetSummary;
import com.interviewbank.question.Language;
import com.interviewbank.question.persistence.DrawCandidateRow;
import com.interviewbank.question.persistence.QuestionEntity;
import com.interviewbank.question.persistence.QuestionRepository;
import com.interviewbank.question.service.QuestionService;
import com.interviewbank.question.web.dto.QuestionResponse;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Draws, reads and changes question sets (FR-014–FR-021). Works on the bank only and never calls the AI, so it
 * keeps working when the AI is unavailable (FR-021, SC-006).
 */
@Service
@Transactional(readOnly = true)
public class DrawService {

    private static final Logger log = LoggerFactory.getLogger(DrawService.class);

    /** Seeds chosen by the system stay below this bound: short enough to type in and exact in JavaScript. */
    private static final long SEED_BOUND = 1_000_000_000L;

    private final QuestionSetRepository sets;
    private final QuestionRepository questionRepository;
    private final QuestionService questions;
    private final CategoryRepository categories;
    private final ContentLanguageResolver languageResolver;
    private final MessageSource messages;
    private final DrawStrategy strategy = new DrawStrategy();

    public DrawService(QuestionSetRepository sets, QuestionRepository questionRepository, QuestionService questions,
            CategoryRepository categories, ContentLanguageResolver languageResolver, MessageSource messages) {
        this.sets = sets;
        this.questionRepository = questionRepository;
        this.questions = questions;
        this.categories = categories;
        this.languageResolver = languageResolver;
        this.messages = messages;
    }

    /**
     * Draws a set in one language and saves it with its parameters and seed (FR-014–FR-019). The caller validates
     * the request. Returns the set with warnings in the request language when it differs from the request.
     *
     * @throws NotFoundException when a chosen category does not exist
     * @throws UnprocessableException when no question matches at all
     */
    @Transactional
    public QuestionSetResponse draw(DrawRequest request) {
        Language language = request.language() != null
                ? request.language() : Language.valueOf(languageResolver.currentCode());
        List<String> slugs = request.categories() == null ? List.of()
                : request.categories().stream().map(String::strip).filter(slug -> !slug.isEmpty()).distinct().toList();
        List<CategoryEntity> chosen = slugs.isEmpty() ? categories.findAllByOrderByIdAsc() : slugs.stream()
                .map(slug -> categories.findBySlug(slug)
                        .orElseThrow(() -> new NotFoundException(Messages.ERROR_CATEGORY_NOT_FOUND, slug)))
                .toList();
        List<Long> excluded = request.excludeQuestionIds() == null ? List.of() : List.copyOf(request.excludeQuestionIds());
        boolean skipUsed = Boolean.TRUE.equals(request.excludePreviouslyUsed());

        Set<Long> excludedIds = new HashSet<>(excluded);
        List<Long> categoryIds = chosen.stream().map(CategoryEntity::getId).toList();
        List<Candidate> candidates = questionRepository.findDrawCandidates(language, categoryIds, skipUsed).stream()
                .filter(row -> !excludedIds.contains(row.id()))
                .map(row -> new Candidate(row.id(), row.categoryId(), row.difficulty()))
                .toList();
        if (candidates.isEmpty()) {
            throw new UnprocessableException(Messages.ERROR_DRAW_NO_QUESTIONS);
        }

        long seed = request.seed() != null ? request.seed() : ThreadLocalRandom.current().nextLong(1, SEED_BOUND);
        DrawStrategy.Result result = strategy.draw(candidates, new DrawStrategy.Spec(categoryIds, !slugs.isEmpty(),
                request.totalCount(), request.difficultyDistribution(), seed));
        DrawParams params = new DrawParams(slugs, request.difficultyDistribution(), excluded, skipUsed, language);
        QuestionSetEntity set = sets.save(new QuestionSetEntity(params, seed, request.totalCount(),
                result.questionIds()));
        log.info("question set drawn set={} language={} categories={} requested={} drawn={} warnings={}",
                set.getId(), language, slugs.isEmpty() ? "all" : slugs, request.totalCount(),
                result.questionIds().size(), result.warnings().size());
        return toResponse(set, warningTexts(result.warnings(), chosen));
    }

    /** Saved sets, newest first; a page past the end is empty. */
    public PageResponse<QuestionSetSummary> list(int page, int size) {
        return PageResponse.of(sets.findSummaries(PageRequest.of(page, size)), DrawService::toSummary);
    }

    /** A saved set with the current content of its questions (FR-006a). */
    public QuestionSetResponse get(long id) {
        return toResponse(find(id), null);
    }

    /**
     * Replaces a question of the set with a random active question of the same category, difficulty and language
     * that is not in the set yet (FR-020). The other positions do not change.
     *
     * @throws NotFoundException when the set does not exist or the question is not in it
     * @throws UnprocessableException when there is no such question
     * @throws ConflictException when a parallel replacement in the same set took the chosen question
     */
    @Transactional
    public QuestionSetResponse replace(long setId, long questionId) {
        QuestionSetEntity set = find(setId);
        if (!set.contains(questionId)) {
            throw new NotFoundException(Messages.ERROR_SET_ITEM_NOT_FOUND, String.valueOf(questionId), String.valueOf(setId));
        }
        QuestionEntity current = questionRepository.findById(questionId).orElseThrow(
                () -> new NotFoundException(Messages.ERROR_QUESTION_NOT_FOUND, String.valueOf(questionId)));
        List<Long> options = questionRepository.findDrawCandidates(set.getParams().language(),
                        List.of(current.getCategory().getId()), false).stream()
                .filter(row -> row.difficulty() == current.getDifficulty() && !set.contains(row.id()))
                .map(DrawCandidateRow::id)
                .toList();
        if (options.isEmpty()) {
            throw new UnprocessableException(Messages.ERROR_SET_NO_REPLACEMENT);
        }
        long replacement = options.get(ThreadLocalRandom.current().nextInt(options.size()));
        set.replace(questionId, replacement);
        try {
            sets.flush();
        } catch (DataIntegrityViolationException e) {
            // another replacement in the same set took this question a moment earlier (uq_set_question)
            throw new ConflictException(Messages.ERROR_SET_REPLACE_CONFLICT);
        }
        log.info("question replaced in set set={} question={} replacement={}", setId, questionId, replacement);
        return toResponse(set, null);
    }

    private static QuestionSetSummary toSummary(SetSummaryRow row) {
        return new QuestionSetSummary(row.getId(), row.getCreatedAt(), Language.valueOf(row.getLanguage()),
                row.getQuestionCount(), row.getTotalMinutes(), row.getCategoryNames());
    }

    private QuestionSetEntity find(long id) {
        return sets.findById(id).orElseThrow(() -> new NotFoundException(Messages.ERROR_SET_NOT_FOUND, String.valueOf(id)));
    }

    private QuestionSetResponse toResponse(QuestionSetEntity set, @Nullable List<String> warnings) {
        List<QuestionResponse> current = questions.getAll(set.getQuestionIds());
        List<QuestionSetResponse.Item> items = new ArrayList<>();
        for (int i = 0; i < current.size(); i++) {
            items.add(new QuestionSetResponse.Item(set.positionOf(current.get(i).id()), current.get(i)));
        }
        return new QuestionSetResponse(set.getId(), set.getCreatedAt(), set.getParams().language(), set.getSeed(),
                set.getRequestedCount(), items.size(), items, warnings);
    }

    private List<String> warningTexts(List<DrawWarning> warnings, List<CategoryEntity> chosen) {
        Map<Long, String> names = chosen.stream()
                .collect(Collectors.toMap(CategoryEntity::getId, CategoryEntity::getName));
        return warnings.stream().map(warning -> switch (warning.type()) {
            case CATEGORY_EMPTY -> message(Messages.WARNING_CATEGORY_EMPTY, names.get(warning.categoryId()));
            case CATEGORY_SHORT -> message(Messages.WARNING_CATEGORY_SHORT, names.get(warning.categoryId()),
                    warning.actual(), warning.expected());
            case DIFFICULTY_SHORT -> message(Messages.WARNING_DIFFICULTY_SHORT,
                    message(Messages.DIFFICULTY_PREFIX + warning.difficulty()), warning.actual(), warning.expected());
            case SET_SHORT -> message(Messages.WARNING_SET_SHORT, warning.actual(), warning.expected());
        }).toList();
    }

    private String message(String key, @Nullable Object... args) {
        return messages.getMessage(key, args, LocaleContextHolder.getLocale());
    }
}
