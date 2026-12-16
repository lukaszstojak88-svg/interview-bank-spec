package com.interviewbank.draw.service.export;

import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import java.time.Instant;
import java.util.List;

/**
 * JSON export of a set (FR-022). Keys and values (enum names) do not depend on the request language; question
 * content and category names are as stored, so the file always shows the current content (FR-006a).
 */
public record QuestionSetExport(
        long id,
        Instant createdAt,
        Language language,
        long seed,
        int totalMinutes,
        List<Question> questions) {

    /** A question at its position in the set (from 1); {@code category} is the slug. */
    public record Question(
            int position,
            long id,
            String category,
            String categoryName,
            Difficulty difficulty,
            int timeMinutes,
            String text,
            List<String> goodAnswerPoints,
            List<String> redFlags,
            List<String> followUps) {
    }
}
