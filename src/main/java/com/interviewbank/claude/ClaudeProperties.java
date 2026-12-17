package com.interviewbank.claude;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Settings of the Claude integration ({@code app.claude.*}). The API key is read from ANTHROPIC_API_KEY only.
 * {@code maxTokensGenerate} is the output limit of question generation (up to 20 questions in one response);
 * {@code maxTokens} applies to the other operations. {@code effortGenerate} and {@code effortEvaluate} set the
 * model's effort per operation; current models refuse {@code temperature}, so there is no such setting.
 */
@Validated
@ConfigurationProperties("app.claude")
public record ClaudeProperties(
        @NotBlank String model,
        @Min(256) @Max(64000) int maxTokens,
        @Min(256) @Max(64000) int maxTokensGenerate,
        @NotNull ClaudeEffort effortGenerate,
        @NotNull ClaudeEffort effortEvaluate,
        @NotNull Duration timeout,
        @Min(0) @Max(5) int maxRetries,
        @Min(0) @Max(3) int maxValidationRetries,
        String baseUrl) {
}
