package com.interviewbank.claude;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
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
 * {@code maxTokens} applies to the other operations.
 */
@Validated
@ConfigurationProperties("app.claude")
public record ClaudeProperties(
        @NotBlank String model,
        @Min(256) @Max(64000) int maxTokens,
        @Min(256) @Max(64000) int maxTokensGenerate,
        @DecimalMin("0.0") @DecimalMax("1.0") double temperatureGenerate,
        @DecimalMin("0.0") @DecimalMax("1.0") double temperatureEvaluate,
        @NotNull Duration timeout,
        @Min(0) @Max(5) int maxRetries,
        @Min(0) @Max(3) int maxValidationRetries,
        String baseUrl) {
}
