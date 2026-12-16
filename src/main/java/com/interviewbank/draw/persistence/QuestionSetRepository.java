package com.interviewbank.draw.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionSetRepository extends JpaRepository<QuestionSetEntity, Long> {

    /** True when the question belongs to any saved set (uses the {@code question_id} index). */
    @Query(value = "select exists (select 1 from question_set_item where question_id = :questionId)",
            nativeQuery = true)
    boolean isQuestionInAnySet(@Param("questionId") long questionId);
}
