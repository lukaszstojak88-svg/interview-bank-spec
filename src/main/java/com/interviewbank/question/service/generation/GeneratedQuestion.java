package com.interviewbank.question.service.generation;

import com.interviewbank.question.Difficulty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * One generated question (claude_integration.md §4, data-model.md: question). Limits are those of a manual
 * question narrowed for the AI: 2–6 good answer points, up to 4 red flags and up to 3 follow-up questions.
 * Missing red flags or follow-ups mean none.
 */
public record GeneratedQuestion(
        @NotBlank @Size(min = 10, max = 1000) String text,
        @NotNull Difficulty difficulty,
        @NotNull @Size(min = 2, max = 6) List<@NotBlank @Size(max = 500) String> goodAnswerPoints,
        @Size(max = 4) @Nullable List<@NotBlank @Size(max = 500) String> redFlags,
        @Size(max = 3) @Nullable List<@NotBlank @Size(max = 500) String> followUps,
        @NotNull @Min(1) @Max(60) Integer timeMinutes) {

    /** Surrounding whitespace does not count towards the length limits, as for a manual question. */
    public GeneratedQuestion {
        text = text == null ? null : text.strip();
    }
}
