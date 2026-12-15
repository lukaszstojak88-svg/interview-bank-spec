package com.interviewbank.question.web.dto;

import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.jspecify.annotations.Nullable;

/** Query parameters of the bank list (FR-005): filters and paging; {@code size} at most 100. */
public record QuestionFilter(
        @Nullable String category,
        @Nullable Difficulty difficulty,
        @Nullable String q,
        @Nullable Language language,
        @Nullable Boolean includeInactive,
        @Nullable @Min(0) Integer page,
        @Nullable @Min(1) @Max(100) Integer size) {

    public static final int DEFAULT_SIZE = 20;

    public @Nullable String categoryOrNull() {
        return blankToNull(category);
    }

    public @Nullable String phraseOrNull() {
        return blankToNull(q);
    }

    public int pageOrDefault() {
        return page == null ? 0 : page;
    }

    public int sizeOrDefault() {
        return size == null ? DEFAULT_SIZE : size;
    }

    public boolean showInactive() {
        return Boolean.TRUE.equals(includeInactive);
    }

    /** True when any filter narrows the list (paging does not count). */
    public boolean narrowed() {
        return categoryOrNull() != null || difficulty != null || phraseOrNull() != null || language != null;
    }

    private static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
