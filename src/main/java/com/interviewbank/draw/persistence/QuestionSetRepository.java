package com.interviewbank.draw.persistence;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface QuestionSetRepository extends JpaRepository<QuestionSetEntity, Long> {

    /** True when the question belongs to any saved set (uses the {@code question_id} index). */
    @Query(value = "select exists (select 1 from question_set_item where question_id = :questionId)",
            nativeQuery = true)
    boolean isQuestionInAnySet(@Param("questionId") long questionId);

    /**
     * Saved sets, newest first, with one aggregate query per page (no loading of the questions). Ids come from a
     * sequence, so the id order is the creation order.
     */
    @Query(value = """
            select s.id as id, s.created_at as createdAt, s.params ->> 'language' as language,
                   count(i.question_id) as questionCount, coalesce(sum(q.time_minutes), 0) as totalMinutes,
                   coalesce(string_agg(distinct c.name, ' · ' order by c.name), '') as categoryNames
            from question_set s
            left join question_set_item i on i.question_set_id = s.id
            left join question q on q.id = i.question_id
            left join category c on c.id = q.category_id
            group by s.id
            order by s.id desc""",
            countQuery = "select count(*) from question_set",
            nativeQuery = true)
    Page<SetSummaryRow> findSummaries(Pageable pageable);
}
