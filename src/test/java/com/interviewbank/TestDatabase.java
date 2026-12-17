package com.interviewbank;

import com.interviewbank.question.service.ContentHasher;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Test data written with plain SQL, so tests do not depend on the code under test. All integration tests
 * share one PostgreSQL container: call {@link #reset()} before each test that changes data.
 */
public final class TestDatabase {

    private static final String SEEDED = "'java','spring','sql','jpa','testing','architecture'";
    private static final ContentHasher HASHER = new ContentHasher();

    private final JdbcTemplate jdbc;

    public TestDatabase(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Restores the FR-042 start state: no questions, only the six seeded categories with their seeded names
     * (changeset 002) and no description, even if a test renamed one and failed before cleaning up.
     */
    public void reset() {
        jdbc.update("delete from practice_session");
        jdbc.update("delete from question_set");
        jdbc.update("delete from question");
        jdbc.update("delete from category where slug not in (" + SEEDED + ")");
        jdbc.update("""
                update category set description = null, name = case slug
                    when 'java' then 'Java'
                    when 'spring' then 'Spring'
                    when 'sql' then 'SQL / PostgreSQL'
                    when 'jpa' then 'JPA / Hibernate'
                    when 'testing' then 'Testowanie'
                    when 'architecture' then 'Architektura'
                end""");
    }

    public long insertCategory(String slug, String name) {
        return jdbc.queryForObject(
                "insert into category (slug, name) values (?, ?) returning id", Long.class, slug, name);
    }

    public long categoryId(String slug) {
        return jdbc.queryForObject("select id from category where slug = ?", Long.class, slug);
    }

    public QuestionRow question(String categorySlug, String text) {
        return new QuestionRow(categorySlug, text);
    }

    /** Saves a question set with the given questions at positions 1..n (language PL, seed 1). */
    public long insertSet(long... questionIds) {
        long setId = jdbc.queryForObject("""
                insert into question_set (params, seed, requested_count)
                values ('{"language": "PL"}'::jsonb, 1, ?) returning id""", Long.class, questionIds.length);
        for (int i = 0; i < questionIds.length; i++) {
            jdbc.update("insert into question_set_item (question_set_id, question_id, position) values (?, ?, ?)",
                    setId, questionIds[i], i + 1);
        }
        return setId;
    }

    /** Question ids of a set in the order of their positions. */
    public List<Long> setQuestionIds(long setId) {
        return jdbc.queryForList(
                "select question_id from question_set_item where question_set_id = ? order by position",
                Long.class, setId);
    }

    public long countQuestions() {
        return jdbc.queryForObject("select count(*) from question", Long.class);
    }

    /** Builder for one question row with sensible defaults. */
    public final class QuestionRow {

        private final String categorySlug;
        private final String text;
        private String difficulty = "MEDIUM";
        private String language = "PL";
        private String source = "MANUAL";
        private boolean active = true;
        private int timeMinutes = 5;
        private String goodAnswerPoints = "[\"point one\", \"point two\"]";
        private String redFlags = "[\"red flag\"]";
        private String followUps = "[\"follow up?\"]";
        private Instant createdAt = Instant.parse("2026-12-01T10:00:00Z");

        private QuestionRow(String categorySlug, String text) {
            this.categorySlug = categorySlug;
            this.text = text;
        }

        public QuestionRow difficulty(String value) {
            this.difficulty = value;
            return this;
        }

        public QuestionRow language(String value) {
            this.language = value;
            return this;
        }

        public QuestionRow source(String value) {
            this.source = value;
            return this;
        }

        public QuestionRow inactive() {
            this.active = false;
            return this;
        }

        public QuestionRow timeMinutes(int value) {
            this.timeMinutes = value;
            return this;
        }

        public QuestionRow lists(String goodAnswerPointsJson, String redFlagsJson, String followUpsJson) {
            this.goodAnswerPoints = goodAnswerPointsJson;
            this.redFlags = redFlagsJson;
            this.followUps = followUpsJson;
            return this;
        }

        public QuestionRow createdAt(Instant value) {
            this.createdAt = value;
            return this;
        }

        public long insert() {
            return jdbc.queryForObject("""
                    insert into question (category_id, language, text, difficulty, good_answer_points, red_flags,
                                          follow_ups, time_minutes, source, content_hash, active, created_at)
                    values (?, ?, ?, ?, ?::jsonb, ?::jsonb, ?::jsonb, ?, ?, ?, ?, ?)
                    returning id""", Long.class,
                    categoryId(categorySlug), language, text, difficulty, goodAnswerPoints, redFlags, followUps,
                    timeMinutes, source, HASHER.hash(text), active, Timestamp.from(createdAt));
        }
    }
}
