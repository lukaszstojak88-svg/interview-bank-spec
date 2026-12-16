package com.interviewbank.draw.service;

import com.interviewbank.question.Difficulty;
import org.jspecify.annotations.Nullable;

/**
 * Why a drawn set differs from what was asked for (FR-017). {@code actual} of {@code expected} questions ended up
 * in the category, at the difficulty or in the whole set; texts are resolved by {@link DrawService}.
 */
public record DrawWarning(Type type, @Nullable Long categoryId, @Nullable Difficulty difficulty, int actual,
        int expected) {

    public enum Type {
        /** An explicitly chosen category has no matching question. */
        CATEGORY_EMPTY,
        /** A category got fewer questions than its equal share; the rest went to other categories. */
        CATEGORY_SHORT,
        /** A difficulty got fewer questions than the distribution asked for; the rest went to other levels. */
        DIFFICULTY_SHORT,
        /** The bank has too few matching questions: the set is shorter than requested. */
        SET_SHORT
    }
}
