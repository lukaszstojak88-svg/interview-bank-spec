package com.interviewbank.practice.service.evaluation;

import com.interviewbank.practice.PointStatus;
import org.jspecify.annotations.Nullable;

/** The model's assessment of one good answer point; matched to the criteria by {@link AnswerEvaluationValidator}. */
public record PointAssessment(@Nullable String point, @Nullable PointStatus status, @Nullable String comment) {
}
