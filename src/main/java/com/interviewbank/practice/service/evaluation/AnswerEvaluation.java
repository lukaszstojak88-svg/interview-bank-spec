package com.interviewbank.practice.service.evaluation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Response of the model to {@code evaluate-answer} (claude_integration.md §5): statuses of the points, red flags
 * hit, feedback and a hint, without a numeric score. The points are checked against the criteria of the question
 * by {@link AnswerEvaluationValidator}, not here.
 */
public record AnswerEvaluation(
        @NotNull List<PointAssessment> points,
        @NotNull List<String> redFlagsHit,
        @NotBlank String feedback,
        @NotBlank String betterAnswerHint) {
}
