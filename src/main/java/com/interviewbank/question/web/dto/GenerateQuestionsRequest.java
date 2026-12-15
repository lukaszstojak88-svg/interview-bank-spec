package com.interviewbank.question.web.dto;

import com.interviewbank.question.GenerationDifficulty;
import com.interviewbank.question.Language;
import com.interviewbank.question.Seniority;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.Nullable;

/**
 * Order of AI questions for one category (contracts/rest-api.md "Generowanie"). Without {@code language} the
 * language of the request is used (FR-041).
 */
public record GenerateQuestionsRequest(
        @NotNull @Min(1) @Max(20) Integer count,
        @NotNull GenerationDifficulty difficulty,
        @NotNull Seniority seniority,
        @Nullable Language language) {
}
