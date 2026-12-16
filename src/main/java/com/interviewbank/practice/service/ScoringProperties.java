package com.interviewbank.practice.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Weights of the score rule (FR-028, {@code app.scoring.*}). */
@ConfigurationProperties("app.scoring")
public record ScoringProperties(double covered, double partial, double missing, int redFlagPenalty) {
}
