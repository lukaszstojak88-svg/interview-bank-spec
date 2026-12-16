package com.interviewbank.question.persistence;

import com.interviewbank.question.Difficulty;

/** What the draw needs to know about a candidate question (database.md §4): id, category and difficulty. */
public record DrawCandidateRow(long id, long categoryId, Difficulty difficulty) {
}
