package com.interviewbank.category.web;

/**
 * Summary of one generation shown next to the form after the redirect (mockup 01, FR-010): what was ordered,
 * added, skipped as duplicates and rejected as invalid, and how long it took.
 */
public record GenerationOutcome(
        String categoryName,
        int requested,
        int added,
        int skippedDuplicates,
        int rejected,
        long seconds) {
}
