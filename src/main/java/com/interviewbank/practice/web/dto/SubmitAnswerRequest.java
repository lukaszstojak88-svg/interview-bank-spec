package com.interviewbank.practice.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** An answer to one question of the session: not blank, at most 4000 characters (FR-026). */
public record SubmitAnswerRequest(@NotNull Long questionId, @NotBlank @Size(max = 4000) String answerText) {
}
