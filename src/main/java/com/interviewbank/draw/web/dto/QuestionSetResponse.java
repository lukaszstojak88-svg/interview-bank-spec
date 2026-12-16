package com.interviewbank.draw.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.interviewbank.question.Language;
import com.interviewbank.question.web.dto.QuestionResponse;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A saved set with the current content of its questions (api.md §6). {@code warnings} come only with a new
 * draw, in the request language; a set read later has none.
 */
public record QuestionSetResponse(
        Long id,
        Instant createdAt,
        Language language,
        long seed,
        int requestedCount,
        int actualCount,
        List<Item> items,
        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable List<String> warnings) {

    /** A question at its position in the set (from 1). */
    public record Item(int position, QuestionResponse question) {
    }

    /** Distinct categories of the set (slugs), in the order of their first question. */
    public List<String> categories() {
        return items.stream().map(item -> item.question().category()).distinct().toList();
    }

    /** Sum of the answer times of all questions. */
    public int totalMinutes() {
        return items.stream().mapToInt(item -> item.question().timeMinutes()).sum();
    }
}
