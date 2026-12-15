package com.interviewbank.question.service;

/** Used until question sets exist (US3): no question belongs to a set. */
public class NoUsageQuestionUsageChecker implements QuestionUsageChecker {

    @Override
    public boolean isUsedInSavedSet(long questionId) {
        return false;
    }
}
