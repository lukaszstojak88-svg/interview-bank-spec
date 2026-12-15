package com.interviewbank.question.service.generation;

import com.interviewbank.category.persistence.CategoryEntity;
import com.interviewbank.category.persistence.CategoryRepository;
import com.interviewbank.claude.ClaudeGateway;
import com.interviewbank.claude.ClaudeProperties;
import com.interviewbank.claude.ClaudeRequest;
import com.interviewbank.claude.prompt.PromptTemplates;
import com.interviewbank.common.concurrency.InFlightGuard;
import com.interviewbank.common.exception.ConflictException;
import com.interviewbank.common.exception.NotFoundException;
import com.interviewbank.common.i18n.ContentLanguageResolver;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.GenerationDifficulty;
import com.interviewbank.question.Language;
import com.interviewbank.question.QuestionSource;
import com.interviewbank.question.persistence.QuestionRepository;
import com.interviewbank.question.service.QuestionService;
import com.interviewbank.question.web.dto.CreateQuestionRequest;
import com.interviewbank.question.web.dto.GenerateQuestionsRequest;
import com.interviewbank.question.web.dto.GenerationSummaryResponse;
import com.interviewbank.question.web.dto.QuestionResponse;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/**
 * Generates questions with the AI and adds the valid ones to the bank as active {@code AI} questions (FR-008–FR-011,
 * FR-008a). Not transactional on purpose: no database transaction stays open during the AI call, and each question
 * is saved in its own transaction, so one duplicate found by the unique constraint does not undo the others.
 */
@Service
public class QuestionGenerationService {

    static final String OPERATION = "generate-questions";
    /** Operation name in the key of the "in progress" lock (research.md D9). */
    static final String IN_FLIGHT_OPERATION = "generate";
    static final int MAX_EXISTING_QUESTIONS = 100;
    private static final Logger log = LoggerFactory.getLogger(QuestionGenerationService.class);
    private static final String USER_MESSAGE = "Write the questions now.";
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private final CategoryRepository categories;
    private final QuestionRepository questions;
    private final QuestionService questionService;
    private final ClaudeGateway gateway;
    private final PromptTemplates prompts;
    private final ClaudeProperties claudeProperties;
    private final ContentLanguageResolver languageResolver;
    private final Validator validator;
    private final InFlightGuard inFlightGuard;

    @SuppressWarnings("java:S107") // collaborators of one use case
    public QuestionGenerationService(CategoryRepository categories, QuestionRepository questions,
            QuestionService questionService, ClaudeGateway gateway, PromptTemplates prompts,
            ClaudeProperties claudeProperties, ContentLanguageResolver languageResolver, Validator validator,
            InFlightGuard inFlightGuard) {
        this.categories = categories;
        this.questions = questions;
        this.questionService = questionService;
        this.gateway = gateway;
        this.prompts = prompts;
        this.claudeProperties = claudeProperties;
        this.languageResolver = languageResolver;
        this.validator = validator;
        this.inFlightGuard = inFlightGuard;
    }

    /**
     * {@link #generate} for one client: while it runs, another request of the same client for the same category is
     * a {@link ConflictException} instead of a second AI call (FR-012). REST and the form use this method.
     */
    public GenerationSummaryResponse generateFor(String clientIp, String categorySlug,
            GenerateQuestionsRequest request) {
        return inFlightGuard.run(InFlightGuard.key(clientIp, IN_FLIGHT_OPERATION, categorySlug),
                () -> generate(categorySlug, request));
    }

    /**
     * Asks the AI for {@code request.count()} questions of the category and saves the valid, non-duplicate ones.
     * Errors of the AI gateway pass through before anything is saved.
     */
    public GenerationSummaryResponse generate(String categorySlug, GenerateQuestionsRequest request) {
        CategoryEntity category = categories.findBySlug(categorySlug)
                .orElseThrow(() -> new NotFoundException("error.category.not-found", categorySlug));
        Language language = request.language() != null
                ? request.language() : Language.valueOf(languageResolver.currentCode());

        GeneratedQuestions response = gateway.completeJson(prompt(category, request, language), GeneratedQuestions.class);

        int count = request.count();
        Difficulty requiredLevel = request.difficulty().level().orElse(null);
        List<QuestionResponse> added = new ArrayList<>();
        int duplicates = 0;
        int rejected = 0;
        List<GeneratedQuestion> generated = response.questions();
        for (int i = 0; i < generated.size(); i++) {
            GeneratedQuestion question = generated.get(i);
            if (i >= count || !isValid(question, requiredLevel)) {
                rejected++;
                continue;
            }
            try {
                added.add(questionService.create(toCreateRequest(category, question, language), QuestionSource.AI));
            } catch (ConflictException e) {
                duplicates++;
            }
        }
        log.info("generated questions category={} language={} requested={} returned={} added={} duplicates={} "
                + "rejected={}", category.getSlug(), language, count, generated.size(), added.size(), duplicates,
                rejected);
        return new GenerationSummaryResponse(count, added.size(), duplicates, rejected, List.copyOf(added));
    }

    private ClaudeRequest prompt(CategoryEntity category, GenerateQuestionsRequest request, Language language) {
        List<String> existing = questions.findNewestTexts(category.getId(), PageRequest.of(0, MAX_EXISTING_QUESTIONS));
        String system = prompts.render(OPERATION, Map.of(
                "count", String.valueOf(request.count()),
                "category_name", category.getName(),
                "seniority", request.seniority().name(),
                "difficulty_rule", difficultyRule(request.difficulty()),
                "language", languageName(language),
                "category_description", category.getDescription() == null ? "" : category.getDescription(),
                "existing_questions", existing.isEmpty() ? "(none)" : existing.stream()
                        // one line per question, so a multi-line text cannot break the list
                        .map(text -> "- " + WHITESPACE.matcher(text).replaceAll(" "))
                        .collect(Collectors.joining("\n"))));
        return new ClaudeRequest(OPERATION, system, USER_MESSAGE, claudeProperties.temperatureGenerate(),
                claudeProperties.maxTokensGenerate());
    }

    private static String difficultyRule(GenerationDifficulty difficulty) {
        return difficulty.level()
                .map(level -> "every question must be " + level.name() + ".")
                .orElse("mixed: about 30% EASY, 50% MEDIUM and 20% HARD questions.");
    }

    private static String languageName(Language language) {
        return switch (language) {
            case PL -> "Polish";
            case EN -> "English";
        };
    }

    /** Valid by Bean Validation and, when one level was ordered, of that level. */
    private boolean isValid(@Nullable GeneratedQuestion question, @Nullable Difficulty requiredLevel) {
        return question != null && validator.validate(question).isEmpty()
                && (requiredLevel == null || requiredLevel == question.difficulty());
    }

    private static CreateQuestionRequest toCreateRequest(CategoryEntity category, GeneratedQuestion question,
            Language language) {
        return new CreateQuestionRequest(category.getSlug(), question.text(), question.difficulty(),
                question.goodAnswerPoints(), orEmpty(question.redFlags()), orEmpty(question.followUps()),
                question.timeMinutes(), language);
    }

    private static List<String> orEmpty(@Nullable List<String> items) {
        return items == null ? List.of() : items;
    }
}
