package com.interviewbank.draw.web.dto;

import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Parameters of a draw (api.md §6, contracts/rest-api.md "Losowanie"). Only {@code totalCount} is required: no
 * categories means all of them, no {@code language} means the request language, no {@code seed} means a random
 * one, which is saved with the set.
 */
@DistributionMatchesTotal
public record DrawRequest(
        @NotNull @Min(1) @Max(50) Integer totalCount,
        @Nullable List<@NotNull String> categories,
        @Nullable Map<Difficulty, Integer> difficultyDistribution,
        @Nullable List<@NotNull Long> excludeQuestionIds,
        @Nullable Boolean excludePreviouslyUsed,
        @Nullable Long seed,
        @Nullable Language language) {
}
