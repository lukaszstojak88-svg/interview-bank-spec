package com.interviewbank.common.ratelimit;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Per-IP limits of AI calls per minute ({@code app.rate-limit.*}, FR-038). */
@Validated
@ConfigurationProperties("app.rate-limit")
public record RateLimitProperties(
        @Min(1) int generatePerMinute,
        @Min(1) int evaluatePerMinute,
        boolean trustForwardedFor) {

    public int perMinute(RateLimitedOperation operation) {
        return switch (operation) {
            case GENERATE -> generatePerMinute;
            case EVALUATE -> evaluatePerMinute;
        };
    }
}
