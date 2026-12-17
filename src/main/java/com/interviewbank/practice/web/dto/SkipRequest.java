package com.interviewbank.practice.web.dto;

import jakarta.validation.constraints.NotNull;

/** Skipping one question of the session: score 0, no AI call. */
public record SkipRequest(@NotNull Long questionId) {
}
