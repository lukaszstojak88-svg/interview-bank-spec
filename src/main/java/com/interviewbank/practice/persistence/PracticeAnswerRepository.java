package com.interviewbank.practice.persistence;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PracticeAnswerRepository extends JpaRepository<PracticeAnswerEntity, Long> {

    List<PracticeAnswerEntity> findBySessionIdOrderByPositionAsc(long sessionId);

    boolean existsBySessionIdAndQuestionId(long sessionId, long questionId);
}
