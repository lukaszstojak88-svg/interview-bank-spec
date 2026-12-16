package com.interviewbank.practice.service;

import com.interviewbank.practice.PointStatus;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * The score of an answer, computed in code from the statuses of its points and the number of red flags hit
 * (FR-028, constitution V): {@code clamp(round(100 × Σ weight / points − penalty × red flags), 0, 100)}.
 * The AI never gives a number, so the content of an answer cannot change how the score is computed (SC-004).
 */
@Component
public class ScoringPolicy {

    private final ScoringProperties weights;

    public ScoringPolicy(ScoringProperties weights) {
        this.weights = weights;
    }

    public int score(List<PointStatus> statuses, int redFlagsHit) {
        if (statuses.isEmpty()) {
            throw new IllegalArgumentException("An answer is scored against at least one point");
        }
        double sum = statuses.stream().mapToDouble(this::weight).sum();
        double base = 100.0 * sum / statuses.size();
        long rounded = Math.round(base - (double) weights.redFlagPenalty() * redFlagsHit);
        return (int) Math.clamp(rounded, 0, 100);
    }

    private double weight(PointStatus status) {
        return switch (status) {
            case COVERED -> weights.covered();
            case PARTIAL -> weights.partial();
            case MISSING -> weights.missing();
        };
    }
}
