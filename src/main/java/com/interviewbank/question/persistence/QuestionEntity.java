package com.interviewbank.question.persistence;

import com.interviewbank.category.persistence.CategoryEntity;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import com.interviewbank.question.QuestionSource;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

/**
 * A question of the bank (data-model.md: question). The category and source never change; content fields
 * change only through {@link #edit}, which also takes the recomputed content hash.
 */
@Entity
@Table(name = "question")
public class QuestionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "question_seq")
    @SequenceGenerator(name = "question_seq", sequenceName = "question_seq", allocationSize = 50)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false, updatable = false)
    private CategoryEntity category;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 2)
    private Language language;

    @Column(nullable = false, length = 1000)
    private String text;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Difficulty difficulty;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "good_answer_points", nullable = false)
    private List<String> goodAnswerPoints = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "red_flags", nullable = false)
    private List<String> redFlags = new ArrayList<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "follow_ups", nullable = false)
    private List<String> followUps = new ArrayList<>();

    @Column(name = "time_minutes", nullable = false)
    private short timeMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private QuestionSource source;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private @Nullable Instant updatedAt;

    protected QuestionEntity() {
    }

    @SuppressWarnings("java:S107") // mirrors the columns of the table
    public QuestionEntity(CategoryEntity category, Language language, String text, Difficulty difficulty,
            List<String> goodAnswerPoints, List<String> redFlags, List<String> followUps, int timeMinutes,
            QuestionSource source, String contentHash) {
        this.category = category;
        this.language = language;
        this.text = text;
        this.difficulty = difficulty;
        this.goodAnswerPoints = new ArrayList<>(goodAnswerPoints);
        this.redFlags = new ArrayList<>(redFlags);
        this.followUps = new ArrayList<>(followUps);
        this.timeMinutes = (short) timeMinutes;
        this.source = source;
        this.contentHash = contentHash;
        this.createdAt = Instant.now();
    }

    /** Replaces the editable content (FR-006a); the category stays the same. */
    @SuppressWarnings("java:S107")
    public void edit(String newText, Difficulty newDifficulty, List<String> newGoodAnswerPoints,
            List<String> newRedFlags, List<String> newFollowUps, int newTimeMinutes, Language newLanguage,
            String newContentHash, Instant now) {
        this.text = newText;
        this.difficulty = newDifficulty;
        this.goodAnswerPoints = new ArrayList<>(newGoodAnswerPoints);
        this.redFlags = new ArrayList<>(newRedFlags);
        this.followUps = new ArrayList<>(newFollowUps);
        this.timeMinutes = (short) newTimeMinutes;
        this.language = newLanguage;
        this.contentHash = newContentHash;
        this.updatedAt = now;
    }

    public void withdraw() {
        this.active = false;
    }

    public void restore() {
        this.active = true;
    }

    public Long getId() {
        return id;
    }

    public CategoryEntity getCategory() {
        return category;
    }

    public Language getLanguage() {
        return language;
    }

    public String getText() {
        return text;
    }

    public Difficulty getDifficulty() {
        return difficulty;
    }

    public List<String> getGoodAnswerPoints() {
        return List.copyOf(goodAnswerPoints);
    }

    public List<String> getRedFlags() {
        return List.copyOf(redFlags);
    }

    public List<String> getFollowUps() {
        return List.copyOf(followUps);
    }

    public int getTimeMinutes() {
        return timeMinutes;
    }

    public QuestionSource getSource() {
        return source;
    }

    public String getContentHash() {
        return contentHash;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public @Nullable Instant getUpdatedAt() {
        return updatedAt;
    }
}
