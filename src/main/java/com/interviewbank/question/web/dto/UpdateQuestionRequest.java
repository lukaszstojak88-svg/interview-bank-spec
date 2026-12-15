package com.interviewbank.question.web.dto;

import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Edit of a question, validated like {@link CreateQuestionRequest} (FR-006a). The category cannot change;
 * without {@code language} the current language is kept.
 */
public record UpdateQuestionRequest(
        @NotBlank @Size(min = 10, max = 1000) String text,
        @NotNull Difficulty difficulty,
        @NotEmpty @Size(max = 20) List<@NotBlank @Size(max = 500) String> goodAnswerPoints,
        @Size(max = 20) @Nullable List<@NotBlank @Size(max = 500) String> redFlags,
        @Size(max = 20) @Nullable List<@NotBlank @Size(max = 500) String> followUps,
        @NotNull @Min(1) @Max(60) Integer timeMinutes,
        @Nullable Language language) {

    /** The text is trimmed before validation, so the length limits apply to what gets saved. */
    public UpdateQuestionRequest {
        text = text == null ? null : text.strip();
    }
}
