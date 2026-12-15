package com.interviewbank.question;

import java.util.Optional;

/** Difficulty asked of the AI: one level, or {@code MIXED} for roughly 30/50/20 easy/medium/hard (FR-008). */
public enum GenerationDifficulty {
    EASY,
    MEDIUM,
    HARD,
    MIXED;

    /** The single level every generated question must have; empty for {@code MIXED}. */
    public Optional<Difficulty> level() {
        return this == MIXED ? Optional.empty() : Optional.of(Difficulty.valueOf(name()));
    }
}
