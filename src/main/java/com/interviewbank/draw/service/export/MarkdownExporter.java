package com.interviewbank.draw.service.export;

import com.interviewbank.draw.web.dto.QuestionSetResponse;
import com.interviewbank.question.web.dto.QuestionResponse;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

/**
 * Markdown export of a set (FR-022). Headings and labels come from the message bundle in the request language;
 * question content is written as stored, escaped so that it cannot change the structure of the document.
 */
@Component
public class MarkdownExporter {

    private static final Pattern LINE_BREAKS = Pattern.compile("\\s*\\R\\s*");
    private static final Pattern SPECIAL = Pattern.compile("([\\\\`*_\\[\\]<>#|~])");
    private static final Pattern LIST_MARKER = Pattern.compile("^([-+])");
    private static final Pattern ORDERED_MARKER = Pattern.compile("^(\\d+)([.)])");

    private final MessageSource messages;

    public MarkdownExporter(MessageSource messages) {
        this.messages = messages;
    }

    public String export(QuestionSetResponse set, Map<String, String> categoryNames, Locale locale) {
        StringBuilder out = new StringBuilder();
        out.append("# ").append(message("set.title", locale, set.id().toString())).append("\n\n");
        // a backslash at the end of a line is a hard line break
        out.append(message("set.language", locale)).append(' ')
                .append(message("language." + set.language(), locale)).append(" \\\n");
        out.append(message("set.meta", locale, set.actualCount(), set.categories().size(), set.totalMinutes(),
                Long.toString(set.seed()))).append('\n');
        for (QuestionSetResponse.Item item : set.items()) {
            question(out, item, categoryNames, locale);
        }
        return out.toString();
    }

    private void question(StringBuilder out, QuestionSetResponse.Item item, Map<String, String> categoryNames,
            Locale locale) {
        QuestionResponse q = item.question();
        out.append("\n## ").append(item.position()).append(". ").append(inline(q.text())).append("\n\n");
        field(out, "export.category", inline(categoryNames.getOrDefault(q.category(), q.category())), locale);
        field(out, "export.difficulty", message("difficulty." + q.difficulty(), locale), locale);
        field(out, "export.time", message("question.minutes", locale, q.timeMinutes()), locale);
        list(out, "question.good-answer", q.goodAnswerPoints(), locale);
        list(out, "question.red-flags", q.redFlags(), locale);
        list(out, "question.follow-ups", q.followUps(), locale);
    }

    private void field(StringBuilder out, String labelKey, String value, Locale locale) {
        out.append("- ").append(message(labelKey, locale)).append(": ").append(value).append('\n');
    }

    private void list(StringBuilder out, String headingKey, List<String> entries, Locale locale) {
        out.append("\n### ").append(message(headingKey, locale)).append("\n\n");
        if (entries.isEmpty()) {
            out.append("- ").append(message("question.none", locale)).append('\n');
        }
        entries.forEach(entry -> out.append("- ").append(inline(entry)).append('\n'));
    }

    /** Content on one line, with characters that Markdown would read as syntax escaped. */
    static String inline(String text) {
        String line = LINE_BREAKS.matcher(text.strip()).replaceAll(" ");
        line = SPECIAL.matcher(line).replaceAll("\\\\$1");
        line = LIST_MARKER.matcher(line).replaceFirst("\\\\$1");
        return ORDERED_MARKER.matcher(line).replaceFirst("$1\\\\$2");
    }

    private String message(String key, Locale locale, Object... args) {
        return messages.getMessage(key, args, locale);
    }
}
