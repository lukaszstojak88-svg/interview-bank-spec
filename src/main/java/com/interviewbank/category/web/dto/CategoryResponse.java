package com.interviewbank.category.web.dto;

import com.interviewbank.question.Difficulty;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * A category with the number of its active questions, overall and per difficulty (FR-004). {@code byDifficulty}
 * always has the keys {@code EASY, MEDIUM, HARD} in this order.
 */
public record CategoryResponse(
        String slug,
        String name,
        @Nullable String description,
        long questionCount,
        Map<Difficulty, Long> byDifficulty) {
}
