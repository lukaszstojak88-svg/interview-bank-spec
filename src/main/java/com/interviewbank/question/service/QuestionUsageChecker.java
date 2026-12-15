package com.interviewbank.question.service;

/**
 * Tells whether a question belongs to a saved question set. The language of such a question cannot change,
 * so every set stays in one language (FR-006a).
 */
public interface QuestionUsageChecker {

    boolean isUsedInSavedSet(long questionId);
}
