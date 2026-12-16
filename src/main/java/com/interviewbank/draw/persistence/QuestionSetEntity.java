package com.interviewbank.draw.persistence;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.ListIndexBase;
import org.hibernate.type.SqlTypes;

/**
 * A saved question set (data-model.md: question_set / question_set_item). The items are an indexed list of
 * question ids stored in {@code question_set_item}, with the list index as {@code position} (from 1); replacing
 * a question updates the row of that position only. The set never changes otherwise (FR-006a, FR-019).
 */
@Entity
@Table(name = "question_set")
public class QuestionSetEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "question_set_seq")
    @SequenceGenerator(name = "question_set_seq", sequenceName = "question_set_seq", allocationSize = 50)
    private Long id;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, updatable = false)
    private DrawParams params;

    @Column(nullable = false, updatable = false)
    private long seed;

    @Column(name = "requested_count", nullable = false, updatable = false)
    private int requestedCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @ElementCollection
    @CollectionTable(name = "question_set_item", joinColumns = @JoinColumn(name = "question_set_id"))
    @OrderColumn(name = "position")
    @ListIndexBase(1)
    @Column(name = "question_id", nullable = false)
    private List<Long> questionIds = new ArrayList<>();

    protected QuestionSetEntity() {
    }

    public QuestionSetEntity(DrawParams params, long seed, int requestedCount, List<Long> questionIds) {
        this.params = params;
        this.seed = seed;
        this.requestedCount = requestedCount;
        this.questionIds = new ArrayList<>(questionIds);
        // timestamptz keeps microseconds: the saved value is the one returned now and read later
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    /** Puts {@code newQuestionId} at the position of {@code oldQuestionId}; the caller checks both. */
    public void replace(long oldQuestionId, long newQuestionId) {
        questionIds.set(questionIds.indexOf(oldQuestionId), newQuestionId);
    }

    public boolean contains(long questionId) {
        return questionIds.contains(questionId);
    }

    /** Position (from 1) of a question of the set. */
    public int positionOf(long questionId) {
        return questionIds.indexOf(questionId) + 1;
    }

    public Long getId() {
        return id;
    }

    public DrawParams getParams() {
        return params;
    }

    public long getSeed() {
        return seed;
    }

    public int getRequestedCount() {
        return requestedCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<Long> getQuestionIds() {
        return List.copyOf(questionIds);
    }
}
