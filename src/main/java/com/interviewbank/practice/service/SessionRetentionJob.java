package com.interviewbank.practice.service;

import com.interviewbank.practice.persistence.PracticeSessionRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes practice sessions with their answers once nobody used them for {@code app.practice.retention-days}
 * (FR-024b). Runs once a day; sets, categories and questions are never touched. Nothing of a deleted session is
 * kept, so its address looks exactly like one that never existed.
 */
@Component
public class SessionRetentionJob {

    private static final Logger log = LoggerFactory.getLogger(SessionRetentionJob.class);

    private final PracticeSessionRepository sessions;
    private final PracticeProperties properties;
    private final Clock clock;

    public SessionRetentionJob(PracticeSessionRepository sessions, PracticeProperties properties, Clock clock) {
        this.sessions = sessions;
        this.properties = properties;
        this.clock = clock;
    }

    /** @return the number of deleted sessions */
    @Scheduled(cron = "${app.practice.retention-cron:0 30 3 * * *}", zone = "UTC")
    @Transactional
    public int purge() {
        Instant cutoff = clock.instant().minus(Duration.ofDays(properties.retentionDays()));
        int deleted = sessions.deleteIdleSince(cutoff);
        log.info("practice session retention removed={} cutoff={}", deleted, cutoff);
        return deleted;
    }
}
