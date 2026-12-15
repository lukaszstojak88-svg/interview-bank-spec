package com.interviewbank.question.web.dto;

import java.util.List;

/**
 * Result of one generation (FR-010): ordered, added, skipped as duplicates (FR-007 only) and rejected as invalid.
 * The AI may return fewer questions than ordered, so the three counters can add up to less than {@code requested}.
 */
public record GenerationSummaryResponse(
        int requested,
        int added,
        int skippedDuplicates,
        int rejected,
        List<QuestionResponse> questions) {
}
