package com.interviewbank.draw.persistence;

import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Parameters of a draw, saved with the set as {@code question_set.params} (data-model.md). The language is always
 * set (given or the request language); an empty category list means all categories. The seed and the requested
 * count have their own columns.
 */
public record DrawParams(
        List<String> categories,
        @Nullable Map<Difficulty, Integer> difficultyDistribution,
        List<Long> excludeQuestionIds,
        boolean excludePreviouslyUsed,
        Language language) {

    /** Missing lists (e.g. in JSON written by hand) become empty. */
    public DrawParams {
        categories = categories == null ? List.of() : List.copyOf(categories);
        difficultyDistribution = difficultyDistribution == null ? null : Map.copyOf(difficultyDistribution);
        excludeQuestionIds = excludeQuestionIds == null ? List.of() : List.copyOf(excludeQuestionIds);
    }
}
