package com.interviewbank.draw.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.interviewbank.draw.service.export.MarkdownExporter;
import com.interviewbank.draw.web.dto.QuestionSetResponse;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import com.interviewbank.question.QuestionSource;
import com.interviewbank.question.web.dto.QuestionResponse;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

/** Markdown export of a set (FR-022): headings in the request language, question content as it is. */
class MarkdownExporterTest {

    private static final Map<String, String> CATEGORY_NAMES = Map.of("java", "Java SE", "testing", "Testowanie");

    private final MarkdownExporter exporter = new MarkdownExporter(messageSource());

    @Test
    void exportsEveryFieldWithPolishHeadings() {
        String markdown = exporter.export(set(), CATEGORY_NAMES, Locale.of("pl"));

        assertThat(markdown).isEqualTo("""
                # Zestaw #18

                Język pytań: polski \\
                Pytania: 2 · kategorie: 2 · około 9 min · seed 42

                ## 1. Czym jest JVM?

                - Kategoria: Java SE
                - Trudność: Łatwe
                - Czas: 4 min

                ### Dobra odpowiedź zawiera

                - kod bajtowy
                - zarządzanie pamięcią

                ### Red flagi

                - myli JVM z JDK

                ### Pytania pogłębiające

                - Czym jest JIT?

                ## 2. Co robi \\*\\*mock\\*\\* w \\`Mockito\\`?

                - Kategoria: Testowanie
                - Trudność: Trudne
                - Czas: 5 min

                ### Dobra odpowiedź zawiera

                - \\- zastępuje zależność
                - 1\\. weryfikacja wywołań \\# \\[link\\](x) \\<b\\> a\\_b

                ### Red flagi

                - brak

                ### Pytania pogłębiające

                - brak
                """);
    }

    @Test
    void headingsFollowTheRequestLanguageButContentIsNotTranslated() {
        String markdown = exporter.export(set(), CATEGORY_NAMES, Locale.ENGLISH);

        assertThat(markdown).startsWith("""
                # Set #18

                Question language: Polish \\
                Questions: 2 · categories: 2 · about 9 min · seed 42

                ## 1. Czym jest JVM?

                - Category: Java SE
                - Difficulty: Easy
                - Time: 4 min

                ### A good answer includes

                - kod bajtowy
                """);
        assertThat(markdown).contains("### Red flags", "### Follow-up questions", "- none", "- Difficulty: Hard");
    }

    @Test
    void lineBreaksInContentDoNotBreakTheStructure() {
        QuestionResponse question = question(7, "java", Difficulty.MEDIUM, "Pierwsza linia\n\n# druga\r\n- trzecia",
                List.of("punkt\n## nagłówek"), List.of(), List.of(), 3);
        QuestionSetResponse set = new QuestionSetResponse(5L, Instant.EPOCH, Language.PL, 1, 1, 1,
                List.of(new QuestionSetResponse.Item(1, question)), null);

        String markdown = exporter.export(set, Map.of(), Locale.of("pl"));

        assertThat(markdown).contains("## 1. Pierwsza linia \\# druga - trzecia\n");
        assertThat(markdown).contains("- punkt \\#\\# nagłówek\n");
        assertThat(markdown).contains("- Kategoria: java\n");
        assertThat(markdown.lines().filter(line -> line.startsWith("## "))).hasSize(1);
    }

    private static QuestionSetResponse set() {
        QuestionResponse first = question(101, "java", Difficulty.EASY, "Czym jest JVM?",
                List.of("kod bajtowy", "zarządzanie pamięcią"), List.of("myli JVM z JDK"),
                List.of("Czym jest JIT?"), 4);
        QuestionResponse second = question(102, "testing", Difficulty.HARD, "Co robi **mock** w `Mockito`?",
                List.of("- zastępuje zależność", "1. weryfikacja wywołań # [link](x) <b> a_b"), List.of(), List.of(), 5);
        return new QuestionSetResponse(18L, Instant.parse("2026-12-16T10:00:00Z"), Language.PL, 42, 2, 2,
                List.of(new QuestionSetResponse.Item(1, first), new QuestionSetResponse.Item(2, second)), null);
    }

    private static QuestionResponse question(long id, String category, Difficulty difficulty, String text,
            List<String> goodAnswerPoints, List<String> redFlags, List<String> followUps, int minutes) {
        return new QuestionResponse(id, category, Language.PL, difficulty, text, goodAnswerPoints, redFlags,
                followUps, minutes, QuestionSource.MANUAL, true, Instant.EPOCH, null);
    }

    private static ResourceBundleMessageSource messageSource() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        return source;
    }
}
