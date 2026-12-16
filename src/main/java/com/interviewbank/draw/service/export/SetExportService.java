package com.interviewbank.draw.service.export;

import com.interviewbank.category.service.CategoryService;
import com.interviewbank.draw.service.DrawService;
import com.interviewbank.draw.web.dto.QuestionSetResponse;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** Export of a saved set with the current content of its questions and categories (FR-022, FR-006a). */
@Service
public class SetExportService {

    private static final Logger log = LoggerFactory.getLogger(SetExportService.class);

    private static final String FILENAME = "question-set-%d.%s";

    private final DrawService draws;
    private final CategoryService categories;
    private final MarkdownExporter markdown;
    private final JsonExporter json;

    public SetExportService(DrawService draws, CategoryService categories, MarkdownExporter markdown,
            JsonExporter json) {
        this.draws = draws;
        this.categories = categories;
        this.markdown = markdown;
        this.json = json;
    }

    /** @throws com.interviewbank.common.exception.NotFoundException when there is no such set */
    public ExportFile export(long setId, ExportFormat format, Locale locale) {
        QuestionSetResponse set = draws.get(setId);
        Map<String, String> names = categories.namesBySlug();
        Object body = switch (format) {
            case MD -> markdown.export(set, names, locale);
            case JSON -> json.export(set, names);
        };
        log.debug("question set exported set={} format={} questions={}", setId, format, set.items().size());
        return new ExportFile(FILENAME.formatted(setId, format.extension()), format, body);
    }
}
