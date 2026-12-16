package com.interviewbank.practice.web.dto;

import com.interviewbank.practice.AnswerStatus;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Summary of a session (FR-030). Averages count a skipped question as 0; questions not answered yet are left out.
 * Review topics are the points marked missing or partial and the skipped questions.
 */
public record SessionSummaryResponse(
        UUID id,
        long questionSetId,
        int totalQuestions,
        int completedCount,
        int skippedCount,
        @Nullable Integer averageScore,
        int coveredPoints,
        int totalPoints,
        List<RedFlagHit> redFlagsHit,
        List<CategoryScore> categories,
        List<AnswerLine> answers,
        List<String> reviewTopics) {

    public record RedFlagHit(int position, String categoryName, String redFlag) {
    }

    public record CategoryScore(String category, String categoryName, int score, int questions) {
    }

    public record AnswerLine(int position, long questionId, String categoryName, String text,
            AnswerStatus status, int score) {
    }
}
