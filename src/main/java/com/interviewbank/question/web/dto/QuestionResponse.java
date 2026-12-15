package com.interviewbank.question.web.dto;

import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import com.interviewbank.question.QuestionSource;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A question of the bank; {@code category} is the category slug (api.md §4). */
public record QuestionResponse(
        Long id,
        String category,
        Language language,
        Difficulty difficulty,
        String text,
        List<String> goodAnswerPoints,
        List<String> redFlags,
        List<String> followUps,
        int timeMinutes,
        QuestionSource source,
        boolean active,
        Instant createdAt,
        @Nullable Instant updatedAt) {
}
