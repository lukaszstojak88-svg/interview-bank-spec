package com.interviewbank.draw.web.dto;

import com.interviewbank.question.Language;
import java.time.Instant;

/** A saved set in the list of sets: no question content, only what identifies it. */
public record QuestionSetSummary(
        long id,
        Instant createdAt,
        Language language,
        int questionCount,
        int totalMinutes,
        String categoryNames) {
}
