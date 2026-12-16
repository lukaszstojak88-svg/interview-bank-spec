package com.interviewbank.draw.persistence;

import java.time.Instant;

/**
 * One row of the saved sets list: the set with its question count, total answer time and the current names of its
 * categories (joined with " · ", in alphabetical order).
 */
public interface SetSummaryRow {

    long getId();

    Instant getCreatedAt();

    String getLanguage();

    int getQuestionCount();

    int getTotalMinutes();

    String getCategoryNames();
}
