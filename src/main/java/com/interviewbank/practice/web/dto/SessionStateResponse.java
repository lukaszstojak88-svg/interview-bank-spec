package com.interviewbank.practice.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.interviewbank.practice.AnswerStatus;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * State of a session (api.md §7). A question without an answer carries no good answer points and no red flags
 * (FR-025, SC-005); only the result of an answered or skipped question does.
 */
public record SessionStateResponse(
        UUID id,
        long questionSetId,
        Language language,
        int totalQuestions,
        int completedCount,
        @Nullable Integer currentPosition,
        boolean finished,
        @Nullable Integer averageScore,
        List<Item> questions) {

    /** A question of the session at its position (from 1). {@code status} is null while it waits for an answer. */
    public record Item(
            int position,
            long questionId,
            String category,
            String categoryName,
            Difficulty difficulty,
            Language language,
            String text,
            int timeMinutes,
            @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable AnswerStatus status,
            @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable AnswerResultResponse result) {

        public boolean pending() {
            return status == null;
        }
    }

    public Item item(int position) {
        return questions.get(position - 1);
    }

    /** Completed share of the session in percent, for the progress bar. */
    public int progressPercent() {
        return totalQuestions == 0 ? 0 : Math.round(100f * completedCount / totalQuestions);
    }
}
