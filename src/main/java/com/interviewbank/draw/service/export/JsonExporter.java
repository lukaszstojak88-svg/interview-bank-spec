package com.interviewbank.draw.service.export;

import com.interviewbank.draw.web.dto.QuestionSetResponse;
import com.interviewbank.question.web.dto.QuestionResponse;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Builds the JSON export of a set; Spring MVC writes it with the application's JSON mapper (FR-022). */
@Component
public class JsonExporter {

    public QuestionSetExport export(QuestionSetResponse set, Map<String, String> categoryNames) {
        return new QuestionSetExport(set.id(), set.createdAt(), set.language(), set.seed(), set.totalMinutes(),
                set.items().stream().map(item -> question(item, categoryNames)).toList());
    }

    private static QuestionSetExport.Question question(QuestionSetResponse.Item item,
            Map<String, String> categoryNames) {
        QuestionResponse q = item.question();
        return new QuestionSetExport.Question(item.position(), q.id(), q.category(),
                categoryNames.getOrDefault(q.category(), q.category()), q.difficulty(), q.timeMinutes(), q.text(),
                q.goodAnswerPoints(), q.redFlags(), q.followUps());
    }
}
