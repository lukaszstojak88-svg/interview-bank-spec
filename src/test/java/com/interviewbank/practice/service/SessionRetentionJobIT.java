package com.interviewbank.practice.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.interviewbank.AbstractPostgresIT;
import com.interviewbank.TestDatabase;
import com.interviewbank.practice.persistence.PracticeSessionRepository;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Retention of practice sessions with a fixed clock (FR-024b). */
@SpringBootTest
class SessionRetentionJobIT extends AbstractPostgresIT {

    private static final Instant NOW = Instant.parse("2026-12-16T03:30:00Z");

    @Autowired
    PracticeSessionRepository sessions;

    @Autowired
    PracticeProperties properties;

    @Autowired
    TransactionTemplate transaction;

    @Autowired
    JdbcTemplate jdbc;

    TestDatabase db;
    long question;
    long setId;

    @BeforeEach
    void setUp() {
        db = new TestDatabase(jdbc);
        db.reset();
        question = db.question("java", "Czym jest JVM?").insert();
        setId = db.insertSet(question);
    }

    @AfterEach
    void tearDown() {
        db.reset();
    }

    @Test
    void deletesIdleSessionsWithTheirAnswersAndKeepsTheRest() {
        assertThat(properties.retentionDays()).isEqualTo(90);
        UUID old = session(NOW.minus(Duration.ofDays(91)));
        UUID recent = session(NOW.minus(Duration.ofDays(89)));
        UUID boundary = session(NOW.minus(Duration.ofDays(90)));
        answer(old);
        answer(recent);
        SessionRetentionJob job = new SessionRetentionJob(sessions, properties, Clock.fixed(NOW, ZoneOffset.UTC));

        int deleted = transaction.execute(status -> job.purge());

        assertThat(deleted).isEqualTo(1);
        assertThat(jdbc.queryForList("select public_id from practice_session", UUID.class))
                .containsExactlyInAnyOrder(recent, boundary);
        assertThat(jdbc.queryForObject("select count(*) from practice_answer", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from question_set where id = ?", Long.class, setId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from question where id = ?", Long.class, question))
                .isEqualTo(1);
    }

    @Test
    void retentionFollowsTheLastActivityNotTheCreation() {
        UUID active = session(NOW.minus(Duration.ofDays(200)));
        jdbc.update("update practice_session set last_activity_at = ? where public_id = ?",
                Timestamp.from(NOW.minus(Duration.ofDays(1))), active);
        SessionRetentionJob job = new SessionRetentionJob(sessions, properties, Clock.fixed(NOW, ZoneOffset.UTC));

        Integer deleted = transaction.execute(status -> job.purge());

        assertThat(deleted).isZero();
    }

    private UUID session(Instant lastActivity) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into practice_session (public_id, question_set_id, created_at, last_activity_at) "
                + "values (?, ?, ?, ?)", id, setId, Timestamp.from(lastActivity), Timestamp.from(lastActivity));
        return id;
    }

    private void answer(UUID session) {
        jdbc.update("""
                insert into practice_answer (session_id, question_id, position, status, score, evaluation)
                select id, ?, 1, 'SKIPPED', 0, '{}'::jsonb from practice_session where public_id = ?""",
                question, session);
    }
}
