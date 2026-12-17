package com.interviewbank.category.service;

import static com.interviewbank.common.text.Texts.blankToNull;

import com.interviewbank.category.persistence.CategoryEntity;
import com.interviewbank.category.persistence.CategoryRepository;
import com.interviewbank.category.web.dto.CategoryResponse;
import com.interviewbank.category.web.dto.CreateCategoryRequest;
import com.interviewbank.category.web.dto.UpdateCategoryRequest;
import com.interviewbank.common.exception.ConflictException;
import com.interviewbank.common.exception.NotFoundException;
import com.interviewbank.common.web.PageResponse;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.persistence.CategoryDifficultyCount;
import com.interviewbank.question.persistence.QuestionRepository;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Categories with their counters; add, rename and delete an empty category (FR-001, FR-002, FR-004). */
@Service
@Transactional(readOnly = true)
public class CategoryService {

    private static final Logger log = LoggerFactory.getLogger(CategoryService.class);

    private static final String NOT_FOUND = "error.category.not-found";

    private final CategoryRepository categories;
    private final QuestionRepository questions;

    public CategoryService(CategoryRepository categories, QuestionRepository questions) {
        this.categories = categories;
        this.questions = questions;
    }

    /**
     * All categories in creation order with counters of active questions (two queries in total). Used where every
     * category is needed: the REST list (contract: plain array) and the category choice in filters and forms.
     */
    /** Names of all categories by slug, without question counters (e.g. to label questions of a set). */
    public Map<String, String> namesBySlug() {
        Map<String, String> names = new LinkedHashMap<>();
        categories.findAllByOrderByIdAsc().forEach(category -> names.put(category.getSlug(), category.getName()));
        return names;
    }

    public List<CategoryResponse> list() {
        Map<Long, Map<Difficulty, Long>> counts = byCategory(questions.countActiveByCategoryAndDifficulty());
        return categories.findAllByOrderByIdAsc().stream()
                .map(category -> toResponse(category, counts.getOrDefault(category.getId(), Map.of())))
                .toList();
    }

    /** One page of categories in creation order; counters are computed only for the categories on the page. */
    public PageResponse<CategoryResponse> page(int page, int size) {
        Page<CategoryEntity> categoryPage = categories.findAll(PageRequest.of(page, size, Sort.by("id")));
        List<Long> ids = categoryPage.getContent().stream().map(CategoryEntity::getId).toList();
        Map<Long, Map<Difficulty, Long>> counts = ids.isEmpty()
                ? Map.of() : byCategory(questions.countActiveByCategoryAndDifficulty(ids));
        return PageResponse.of(categoryPage,
                category -> toResponse(category, counts.getOrDefault(category.getId(), Map.of())));
    }

    /** Number of active questions in the whole bank (FR-004, FR-042). */
    public long countActiveQuestions() {
        return questions.countByActiveTrue();
    }

    public CategoryResponse get(String slug) {
        CategoryEntity category = find(slug);
        Map<Long, Map<Difficulty, Long>> counts =
                byCategory(questions.countActiveByCategoryAndDifficulty(List.of(category.getId())));
        return toResponse(category, counts.getOrDefault(category.getId(), Map.of()));
    }

    /** A category can be deleted only when it has no questions at all, withdrawn ones included. */
    public boolean canDelete(String slug) {
        return questions.countByCategoryId(find(slug).getId()) == 0;
    }

    @Transactional
    public CategoryResponse create(CreateCategoryRequest request) {
        if (categories.existsBySlug(request.slug())) {
            throw duplicate(request.slug());
        }
        try {
            CategoryEntity saved = categories.saveAndFlush(
                    new CategoryEntity(request.slug(), request.name().strip(), blankToNull(request.description())));
            log.info("category created slug={}", saved.getSlug());
            return toResponse(saved, Map.of());
        } catch (DataIntegrityViolationException e) {
            throw duplicate(request.slug());
        }
    }

    @Transactional
    public CategoryResponse update(String slug, UpdateCategoryRequest request) {
        find(slug).rename(request.name().strip(), blankToNull(request.description()));
        log.info("category updated slug={}", slug);
        return get(slug);
    }

    @Transactional
    public CategoryResponse delete(String slug) {
        CategoryEntity category = find(slug);
        if (questions.countByCategoryId(category.getId()) > 0) {
            throw new ConflictException("error.category.has-questions", slug);
        }
        try {
            categories.delete(category);
            categories.flush();
        } catch (DataIntegrityViolationException e) {
            // a question was added between the check and the delete; the foreign key refused it
            throw new ConflictException("error.category.has-questions", slug);
        }
        log.info("category deleted slug={}", slug);
        return toResponse(category, Map.of());
    }

    private CategoryEntity find(String slug) {
        return categories.findBySlug(slug).orElseThrow(() -> new NotFoundException(NOT_FOUND, slug));
    }

    private static Map<Long, Map<Difficulty, Long>> byCategory(List<CategoryDifficultyCount> rows) {
        Map<Long, Map<Difficulty, Long>> counts = new HashMap<>();
        for (CategoryDifficultyCount row : rows) {
            counts.computeIfAbsent(row.categoryId(), id -> new HashMap<>()).put(row.difficulty(), row.count());
        }
        return counts;
    }

    private static ConflictException duplicate(String slug) {
        return new ConflictException("error.category.duplicate-slug", slug);
    }

    private static CategoryResponse toResponse(CategoryEntity category, Map<Difficulty, Long> counts) {
        Map<Difficulty, Long> byDifficulty = new LinkedHashMap<>();
        long total = 0;
        for (Difficulty difficulty : Difficulty.values()) {
            long count = counts.getOrDefault(difficulty, 0L);
            byDifficulty.put(difficulty, count);
            total += count;
        }
        return new CategoryResponse(category.getSlug(), category.getName(), category.getDescription(), total,
                byDifficulty);
    }
}
