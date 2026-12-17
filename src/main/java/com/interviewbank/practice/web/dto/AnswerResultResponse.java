package com.interviewbank.practice.web.dto;

import com.interviewbank.practice.AnswerStatus;
import com.interviewbank.practice.PointStatus;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The result of one question (api.md §7): the score computed by {@code ScoringPolicy} and the evaluation stored at
 * the time of the answer. A skipped question has score 0 and no evaluation.
 */
public record AnswerResultResponse(
        long questionId,
        int position,
        AnswerStatus status,
        int score,
        @Nullable String answerText,
        List<PointResult> points,
        List<String> redFlagsHit,
        @Nullable String feedback,
        @Nullable String betterAnswerHint) {

    /** One good answer point as it was when the answer was evaluated. */
    public record PointResult(String point, PointStatus status, @Nullable String comment) {
    }

    public long coveredCount() {
        return count(PointStatus.COVERED);
    }

    public long partialCount() {
        return count(PointStatus.PARTIAL);
    }

    public long missingCount() {
        return count(PointStatus.MISSING);
    }

    private long count(PointStatus status) {
        return points.stream().filter(point -> point.status() == status).count();
    }
}
