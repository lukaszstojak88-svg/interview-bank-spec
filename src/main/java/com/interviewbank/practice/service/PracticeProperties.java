package com.interviewbank.practice.service;

import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** {@code app.practice.*}: sessions idle for {@code retentionDays} are deleted with their answers (FR-024b). */
@Validated
@ConfigurationProperties("app.practice")
public record PracticeProperties(@Min(1) int retentionDays) {
}
