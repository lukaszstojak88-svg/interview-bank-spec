package com.interviewbank.question.persistence;

import java.util.Collection;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionRepository extends JpaRepository<QuestionEntity, Long>,
        JpaSpecificationExecutor<QuestionEntity> {

    /** Bank list; the category is fetched in the same query (no N+1). */
    @Override
    @EntityGraph(attributePaths = "category")
    Page<QuestionEntity> findAll(@Nullable Specification<QuestionEntity> spec, Pageable pageable);

    /** Counters of all categories in one aggregate query; withdrawn questions are not counted (FR-004). */
    @Query("""
            select new com.interviewbank.question.persistence.CategoryDifficultyCount(
                q.category.id, q.difficulty, count(q))
            from QuestionEntity q
            where q.active = true
            group by q.category.id, q.difficulty""")
    List<CategoryDifficultyCount> countActiveByCategoryAndDifficulty();

    /** Counters of the given categories only, e.g. one page of the category screen or a single category. */
    @Query("""
            select new com.interviewbank.question.persistence.CategoryDifficultyCount(
                q.category.id, q.difficulty, count(q))
            from QuestionEntity q
            where q.active = true and q.category.id in :categoryIds
            group by q.category.id, q.difficulty""")
    List<CategoryDifficultyCount> countActiveByCategoryAndDifficulty(@Param("categoryIds") Collection<Long> categoryIds);

    long countByActiveTrue();

    /** All questions of a category, withdrawn included; a category can be deleted only at zero (FR-002). */
    long countByCategoryId(Long categoryId);

    boolean existsByCategoryIdAndContentHash(Long categoryId, String contentHash);

    boolean existsByCategoryIdAndContentHashAndIdNot(Long categoryId, String contentHash, Long id);

    boolean existsByActiveTrue();

    /** Texts of the questions of a category, withdrawn included, newest first; the page limits how many. */
    @Query("""
            select q.text from QuestionEntity q
            where q.category.id = :categoryId
            order by q.createdAt desc, q.id desc""")
    List<String> findNewestTexts(@Param("categoryId") Long categoryId, Pageable pageable);
}
