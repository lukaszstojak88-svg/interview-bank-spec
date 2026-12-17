package com.interviewbank.practice.persistence;

import com.interviewbank.practice.AnswerStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

/**
 * The answer to, or the skip of, one question of a session (data-model.md: practice_answer). Written once and
 * never changed (FR-026); the unique key {@code (session_id, question_id)} rejects a second one.
 */
@Entity
@Table(name = "practice_answer")
public class PracticeAnswerEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "practice_answer_seq")
    @SequenceGenerator(name = "practice_answer_seq", sequenceName = "practice_answer_seq", allocationSize = 50)
    private Long id;

    @Column(name = "session_id", nullable = false, updatable = false)
    private long sessionId;

    @Column(name = "question_id", nullable = false, updatable = false)
    private long questionId;

    @Column(nullable = false, updatable = false)
    private int position;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 10)
    private AnswerStatus status;

    @Column(name = "answer_text", updatable = false, length = 4000)
    private @Nullable String answerText;

    @JdbcTypeCode(SqlTypes.SMALLINT)
    @Column(nullable = false, updatable = false)
    private int score;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, updatable = false)
    private EvaluationSnapshot evaluation;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PracticeAnswerEntity() {
    }

    private PracticeAnswerEntity(long sessionId, long questionId, int position, AnswerStatus status,
            @Nullable String answerText, int score, EvaluationSnapshot evaluation, Instant now) {
        this.sessionId = sessionId;
        this.questionId = questionId;
        this.position = position;
        this.status = status;
        this.answerText = answerText;
        this.score = score;
        this.evaluation = evaluation;
        this.createdAt = now.truncatedTo(ChronoUnit.MICROS);
    }

    public static PracticeAnswerEntity answered(long sessionId, long questionId, int position, String answerText,
            int score, EvaluationSnapshot evaluation, Instant now) {
        return new PracticeAnswerEntity(sessionId, questionId, position, AnswerStatus.ANSWERED, answerText, score,
                evaluation, now);
    }

    public static PracticeAnswerEntity skipped(long sessionId, long questionId, int position, Instant now) {
        return new PracticeAnswerEntity(sessionId, questionId, position, AnswerStatus.SKIPPED, null, 0,
                EvaluationSnapshot.empty(), now);
    }

    public Long getId() {
        return id;
    }

    public long getSessionId() {
        return sessionId;
    }

    public long getQuestionId() {
        return questionId;
    }

    public int getPosition() {
        return position;
    }

    public AnswerStatus getStatus() {
        return status;
    }

    public @Nullable String getAnswerText() {
        return answerText;
    }

    public int getScore() {
        return score;
    }

    public EvaluationSnapshot getEvaluation() {
        return evaluation;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
