package com.interviewbank.practice.persistence;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.interviewbank.practice.PointStatus;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The evaluation of one answer as stored in {@code practice_answer.evaluation}: the text of every point at the
 * moment of the evaluation with its status and comment, red flags hit, feedback and hint. A later edit of the
 * question does not change it. A skipped question stores the empty snapshot ({@code {}}).
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record EvaluationSnapshot(
        List<Point> points,
        List<String> redFlagsHit,
        @Nullable String feedback,
        @Nullable String betterAnswerHint) {

    public EvaluationSnapshot {
        points = points == null ? List.of() : List.copyOf(points);
        redFlagsHit = redFlagsHit == null ? List.of() : List.copyOf(redFlagsHit);
    }

    public static EvaluationSnapshot empty() {
        return new EvaluationSnapshot(List.of(), List.of(), null, null);
    }

    /** One good answer point with its status and the model's comment. */
    public record Point(String text, PointStatus status, @Nullable String comment) {
    }

    public List<PointStatus> statuses() {
        return points.stream().map(Point::status).toList();
    }
}
