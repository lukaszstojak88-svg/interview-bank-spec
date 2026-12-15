package com.interviewbank.common.text;

import org.jspecify.annotations.Nullable;

/** Small text helpers shared by forms, DTOs and services. */
public final class Texts {

    public static final String EMPTY = "";

    private Texts() {
    }

    /** Form fields are never {@code null}: a missing value becomes {@link #EMPTY}. */
    public static String nullToEmpty(@Nullable String value) {
        return value == null ? EMPTY : value;
    }

    /** {@code null} for a missing or blank value, otherwise the value without surrounding whitespace. */
    public static @Nullable String blankToNull(@Nullable String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
