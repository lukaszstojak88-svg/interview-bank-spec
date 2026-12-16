package com.interviewbank.question.service;

import com.interviewbank.category.persistence.CategoryEntity;
import com.interviewbank.category.persistence.CategoryRepository;
import com.interviewbank.common.exception.ConflictException;
import com.interviewbank.common.exception.NotFoundException;
import com.interviewbank.common.i18n.ContentLanguageResolver;
import com.interviewbank.common.web.PageResponse;
import com.interviewbank.question.Language;
import com.interviewbank.question.QuestionSource;
import com.interviewbank.question.persistence.QuestionCriteria;
import com.interviewbank.question.persistence.QuestionEntity;
import com.interviewbank.question.persistence.QuestionRepository;
import com.interviewbank.question.persistence.QuestionSpecifications;
import com.interviewbank.question.web.dto.CreateQuestionRequest;
import com.interviewbank.question.web.dto.QuestionFilter;
import com.interviewbank.question.web.dto.QuestionResponse;
import com.interviewbank.question.web.dto.UpdateQuestionRequest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The question bank: add, edit, withdraw, restore and browse questions (FR-003, FR-005–FR-007, FR-041). */
@Service
@Transactional(readOnly = true)
public class QuestionService {

    private static final Logger log = LoggerFactory.getLogger(QuestionService.class);

    private static final String NOT_FOUND = "error.question.not-found";
    private static final String DUPLICATE = "error.question.duplicate";
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final QuestionRepository questions;
    private final CategoryRepository categories;
    private final ContentHasher hasher;
    private final ContentLanguageResolver languageResolver;
    private final QuestionUsageChecker usageChecker;

    public QuestionService(QuestionRepository questions, CategoryRepository categories, ContentHasher hasher,
            ContentLanguageResolver languageResolver, QuestionUsageChecker usageChecker) {
        this.questions = questions;
        this.categories = categories;
        this.hasher = hasher;
        this.languageResolver = languageResolver;
        this.usageChecker = usageChecker;
    }

    public PageResponse<QuestionResponse> search(QuestionFilter filter) {
        QuestionCriteria criteria = new QuestionCriteria(filter.categoryOrNull(), filter.difficulty(),
                filter.phraseOrNull(), filter.language(), filter.showInactive());
        return PageResponse.of(questions.findAll(QuestionSpecifications.matching(criteria),
                PageRequest.of(filter.pageOrDefault(), filter.sizeOrDefault(), NEWEST_FIRST)), QuestionService::toResponse);
    }

    /** True when the bank has no active question at all (empty screens, FR-042). */
    public boolean bankIsEmpty() {
        return !questions.existsByActiveTrue();
    }

    public QuestionResponse get(long id) {
        return toResponse(find(id));
    }

    /**
     * Questions with the given ids, withdrawn ones included, in the order of {@code ids} (a set keeps its order);
     * one query with the categories.
     */
    public List<QuestionResponse> getAll(List<Long> ids) {
        Map<Long, QuestionEntity> byId = questions.findByIdIn(ids).stream()
                .collect(Collectors.toMap(QuestionEntity::getId, Function.identity()));
        return ids.stream().map(byId::get).filter(Objects::nonNull).map(QuestionService::toResponse).toList();
    }

    /** The language of a question in a saved set cannot change (FR-006a). */
    public boolean isLanguageLocked(long id) {
        return usageChecker.isUsedInSavedSet(id);
    }

    /** Adds a question by hand: {@code source=MANUAL}, language given or the request language (FR-041). */
    @Transactional
    public QuestionResponse create(CreateQuestionRequest request) {
        return create(request, QuestionSource.MANUAL);
    }

    /**
     * Adds an active question from the given source; a duplicate within the category (FR-007), also of a withdrawn
     * question, is a {@link ConflictException}. The caller validates the request.
     */
    @Transactional
    public QuestionResponse create(CreateQuestionRequest request, QuestionSource source) {
        CategoryEntity category = categories.findBySlug(request.category())
                .orElseThrow(() -> new NotFoundException("error.category.not-found", request.category()));
        Language language = request.language() != null
                ? request.language() : Language.valueOf(languageResolver.currentCode());
        String text = request.text().strip();
        String hash = hasher.hash(text);
        if (questions.existsByCategoryIdAndContentHash(category.getId(), hash)) {
            throw new ConflictException(DUPLICATE);
        }
        QuestionEntity question = new QuestionEntity(category, language, text, request.difficulty(),
                clean(request.goodAnswerPoints()), clean(request.redFlags()), clean(request.followUps()),
                request.timeMinutes(), source, hash);
        QuestionResponse created = toResponse(saveAndFlush(question));
        // generated questions are summarized by QuestionGenerationService, one line per batch
        log.atLevel(source == QuestionSource.MANUAL ? Level.INFO : Level.DEBUG)
                .log("question created id={} category={} language={} source={}", created.id(), category.getSlug(),
                        language, source);
        return created;
    }

    /** Edits the content; the category never changes, the language only outside saved sets (FR-006a). */
    @Transactional
    public QuestionResponse update(long id, UpdateQuestionRequest request) {
        QuestionEntity question = find(id);
        Language language = request.language() != null ? request.language() : question.getLanguage();
        if (language != question.getLanguage() && usageChecker.isUsedInSavedSet(id)) {
            throw new ConflictException("error.question.language-locked");
        }
        String text = request.text().strip();
        String hash = hasher.hash(text);
        if (questions.existsByCategoryIdAndContentHashAndIdNot(question.getCategory().getId(), hash, id)) {
            throw new ConflictException(DUPLICATE);
        }
        question.edit(text, request.difficulty(), clean(request.goodAnswerPoints()), clean(request.redFlags()),
                clean(request.followUps()), request.timeMinutes(), language, hash, Instant.now());
        QuestionResponse updated = toResponse(saveAndFlush(question));
        log.info("question updated id={} language={}", id, language);
        return updated;
    }

    @Transactional
    public QuestionResponse withdraw(long id) {
        QuestionEntity question = find(id);
        question.withdraw();
        log.info("question withdrawn id={}", id);
        return toResponse(question);
    }

    @Transactional
    public QuestionResponse restore(long id) {
        QuestionEntity question = find(id);
        question.restore();
        log.info("question restored id={}", id);
        return toResponse(question);
    }

    private QuestionEntity find(long id) {
        return questions.findById(id).orElseThrow(() -> new NotFoundException(NOT_FOUND, String.valueOf(id)));
    }

    /** The unique constraint is the last guard when two requests add the same question at once. */
    private QuestionEntity saveAndFlush(QuestionEntity question) {
        try {
            return questions.saveAndFlush(question);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictException(DUPLICATE);
        }
    }

    private static List<String> clean(@Nullable List<String> items) {
        return items == null ? List.of() : items.stream().map(String::strip).filter(s -> !s.isEmpty()).toList();
    }

    static QuestionResponse toResponse(QuestionEntity q) {
        return new QuestionResponse(q.getId(), q.getCategory().getSlug(), q.getLanguage(), q.getDifficulty(),
                q.getText(), q.getGoodAnswerPoints(), q.getRedFlags(), q.getFollowUps(), q.getTimeMinutes(),
                q.getSource(), q.isActive(), q.getCreatedAt(), q.getUpdatedAt());
    }
}
