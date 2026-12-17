package com.interviewbank.practice.persistence;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Sessions are looked up only by their public id (FR-024a); there is deliberately no listing query. */
public interface PracticeSessionRepository extends JpaRepository<PracticeSessionEntity, Long> {

    Optional<PracticeSessionEntity> findByPublicId(UUID publicId);

    /** Deletes sessions idle since before {@code cutoff}; their answers go with them ({@code on delete cascade}). */
    @Modifying
    @Query(value = "delete from practice_session where last_activity_at < :cutoff", nativeQuery = true)
    int deleteIdleSince(@Param("cutoff") Instant cutoff);
}
