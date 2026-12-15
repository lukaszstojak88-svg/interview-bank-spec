package com.interviewbank.question.persistence;

import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import org.jspecify.annotations.Nullable;

/** Filters of the question bank (FR-005); {@code null} means "any". */
public record QuestionCriteria(
        @Nullable String categorySlug,
        @Nullable Difficulty difficulty,
        @Nullable String phrase,
        @Nullable Language language,
        boolean includeInactive) {
}
