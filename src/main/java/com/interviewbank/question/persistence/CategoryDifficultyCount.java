package com.interviewbank.question.persistence;

import com.interviewbank.question.Difficulty;

/** Number of active questions of one difficulty in one category (FR-004). */
public record CategoryDifficultyCount(Long categoryId, Difficulty difficulty, long count) {
}
