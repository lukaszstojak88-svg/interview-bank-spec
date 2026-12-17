package com.interviewbank.practice.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A practice session on a saved set (data-model.md: practice_session). Found only by its random
 * {@code publicId} (FR-024a); {@code lastActivityAt} starts at {@code createdAt} and moves with every answer or
 * skip, so the retention job removes sessions that nobody used for the configured time (FR-024b).
 */
@Entity
@Table(name = "practice_session")
public class PracticeSessionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "practice_session_seq")
    @SequenceGenerator(name = "practice_session_seq", sequenceName = "practice_session_seq", allocationSize = 50)
    private Long id;

    @Column(name = "public_id", nullable = false, updatable = false, unique = true)
    private UUID publicId;

    @Column(name = "question_set_id", nullable = false, updatable = false)
    private long questionSetId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "last_activity_at", nullable = false)
    private Instant lastActivityAt;

    @Column(name = "finished_at")
    private @Nullable Instant finishedAt;

    protected PracticeSessionEntity() {
    }

    public PracticeSessionEntity(UUID publicId, long questionSetId, Instant now) {
        this.publicId = publicId;
        this.questionSetId = questionSetId;
        // timestamptz keeps microseconds: the saved value is the one returned now and read later
        this.createdAt = now.truncatedTo(ChronoUnit.MICROS);
        this.lastActivityAt = this.createdAt;
    }

    public void touch(Instant now) {
        lastActivityAt = now.truncatedTo(ChronoUnit.MICROS);
    }

    public void finish(Instant now) {
        finishedAt = now.truncatedTo(ChronoUnit.MICROS);
    }

    public Long getId() {
        return id;
    }

    public UUID getPublicId() {
        return publicId;
    }

    public long getQuestionSetId() {
        return questionSetId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastActivityAt() {
        return lastActivityAt;
    }

    public @Nullable Instant getFinishedAt() {
        return finishedAt;
    }
}
