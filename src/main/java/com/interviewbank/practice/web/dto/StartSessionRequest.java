package com.interviewbank.practice.web.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.interviewbank.draw.web.dto.DrawRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import org.jspecify.annotations.Nullable;

/**
 * Start of a practice session (api.md §7): on a saved set ({@code questionSetId}) or on a set drawn now with the
 * parameters of {@code POST /api/question-sets/draw} ({@code draw}); exactly one of them. Every start is a new session.
 */
public record StartSessionRequest(@Nullable Long questionSetId, @Nullable @Valid DrawRequest draw) {

    @JsonIgnore
    @AssertTrue(message = "{validation.practice.one-source}")
    public boolean isOneSource() {
        return (questionSetId == null) != (draw == null);
    }
}
