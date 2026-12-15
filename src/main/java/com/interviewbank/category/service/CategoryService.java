package com.interviewbank.category.service;

import com.interviewbank.category.persistence.CategoryEntity;
import com.interviewbank.category.persistence.CategoryRepository;
import com.interviewbank.category.web.dto.CategoryResponse;
import com.interviewbank.category.web.dto.CreateCategoryRequest;
import com.interviewbank.category.web.dto.UpdateCategoryRequest;
import com.interviewbank.common.exception.ConflictException;
import com.interviewbank.common.exception.NotFoundException;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.persistence.CategoryDifficultyCount;
import com.interviewbank.question.persistence.QuestionRepository;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Categories with their counters; add, rename and delete an empty category (FR-001, FR-002, FR-004). */
@Service
@Transactional(readOnly = true)
public class CategoryService {

    private static final String NOT_FOUND = "error.category.not-found";

    private final CategoryRepository categories;
    private final QuestionRepository questions;

    public CategoryService(CategoryRepository categories, QuestionRepository questions) {
        this.categories = categories;
        this.questions = questions;
    }

    /** All categories in creation order with counters of active questions (two queries in total). */
    public List<CategoryResponse> list() {
        Map<Long, Map<Difficulty, Long>> counts = new HashMap<>();
        for (CategoryDifficultyCount count : questions.countActiveByCategoryAndDifficulty()) {
            counts.computeIfAbsent(count.categoryId(), id -> new HashMap<>()).put(count.difficulty(), count.count());
        }
        return categories.findAllByOrderByIdAsc().stream()
                .map(category -> toResponse(category, counts.getOrDefault(category.getId(), Map.of())))
                .toList();
    }

    public CategoryResponse get(String slug) {
        CategoryEntity category = find(slug);
        return list().stream().filter(c -> c.slug().equals(category.getSlug())).findFirst().orElseThrow();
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
            return toResponse(saved, Map.of());
        } catch (DataIntegrityViolationException e) {
            throw duplicate(request.slug());
        }
    }

    @Transactional
    public CategoryResponse update(String slug, UpdateCategoryRequest request) {
        find(slug).rename(request.name().strip(), blankToNull(request.description()));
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
        return toResponse(category, Map.of());
    }

    private CategoryEntity find(String slug) {
        return categories.findBySlug(slug).orElseThrow(() -> new NotFoundException(NOT_FOUND, slug));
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

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
