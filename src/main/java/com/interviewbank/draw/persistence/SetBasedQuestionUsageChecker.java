package com.interviewbank.draw.persistence;

import com.interviewbank.question.service.QuestionUsageChecker;
import org.springframework.stereotype.Component;

/**
 * A question is used when it belongs to a saved set; its language then cannot change, so every set stays in one
 * language (FR-006a).
 */
@Component
class SetBasedQuestionUsageChecker implements QuestionUsageChecker {

    private final QuestionSetRepository sets;

    SetBasedQuestionUsageChecker(QuestionSetRepository sets) {
        this.sets = sets;
    }

    @Override
    public boolean isUsedInSavedSet(long questionId) {
        return sets.isQuestionInAnySet(questionId);
    }
}
