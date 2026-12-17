package com.interviewbank;

import static com.interviewbank.HtmlAssertions.tags;
import static org.assertj.core.api.Assertions.assertThat;

import com.interviewbank.claude.StubClaudeGateway;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Accessibility of the rendered markup on every screen ({@link AllScreens}): labelled fields, grouped choices,
 * difficulty and statuses as text, and no unescaped output in templates (FR-034, SC-007). Contrast of the
 * {@code app.css} colour tokens and 44 px targets are checked by hand (tasks.md T092).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({StubClaudeGateway.Config.class, AllScreens.FailingController.class})
class AccessibilityMarkupIT extends AbstractPostgresIT {

    private static final Pattern CONTROL = Pattern.compile("<(input|select|textarea)\\b([^>]*)>");
    private static final Set<String> NOT_FIELDS = Set.of("hidden", "submit", "button", "reset");
    private static final Pattern TEXT_ELEMENT = Pattern.compile(
            "<(span|strong)\\b[^>]*class=\"([^\"]*\\b(?:badge|status-badge|session-step-state)\\b[^\"]*)\"[^>]*>(.*?)</\\1>",
            Pattern.DOTALL);
    private static final Path TEMPLATES = Path.of("src/main/resources/templates");

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    StubClaudeGateway claude;

    AllScreens screens;

    @BeforeEach
    void setUp() throws Exception {
        screens = new AllScreens(mockMvc, jdbc, claude);
        screens.prepare();
    }

    @AfterEach
    void tearDown() {
        screens.cleanUp();
    }

    @Test
    void everyFieldHasALabel() {
        SoftAssertions softly = new SoftAssertions();
        forEachScreen(softly, (name, html) -> {
            for (Control control : controls(html)) {
                String id = control.attribute("id");
                softly.assertThat(id).as("%s: %s has an id", name, control.tag()).isNotNull();
                if (id != null) {
                    softly.assertThat(tags(html, "label", "for=\"" + id + "\""))
                            .as("%s: <label for=\"%s\">", name, id).isNotEmpty();
                }
            }
        });
        softly.assertAll();
    }

    @Test
    void choiceGroupsAreFieldsetsWithALegend() {
        SoftAssertions softly = new SoftAssertions();
        forEachScreen(softly, (name, html) -> {
            Map<String, List<Control>> groups = new HashMap<>();
            for (Control control : controls(html)) {
                String type = control.attribute("type");
                if ("radio".equals(type) || "checkbox".equals(type)) {
                    groups.computeIfAbsent(control.attribute("name"), key -> new ArrayList<>()).add(control);
                }
            }
            groups.forEach((group, members) -> {
                if (members.size() < 2) {
                    return;
                }
                for (Control member : members) {
                    softly.assertThat(enclosingFieldset(html, member.start()))
                            .as("%s: choice group %s in a <fieldset> with a <legend>", name, group)
                            .contains("<legend");
                }
            });
        });
        softly.assertAll();
    }

    @Test
    void difficultyAndStatusesAreText() {
        SoftAssertions softly = new SoftAssertions();
        List<String> seen = new ArrayList<>();
        forEachScreen(softly, (name, html) -> {
            Matcher matcher = TEXT_ELEMENT.matcher(html);
            while (matcher.find()) {
                seen.add(matcher.group(2));
                String text = matcher.group(3).replaceAll("<[^>]+>", " ").strip();
                softly.assertThat(text).as("%s: text of .%s", name, matcher.group(2)).isNotBlank();
            }
        });
        softly.assertThat(seen).as("badges and statuses found")
                .anyMatch(cls -> cls.contains("badge-")).anyMatch(cls -> cls.contains("status-badge"));
        softly.assertAll();
    }

    @Test
    void templatesNeverWriteUnescapedText() throws IOException {
        try (Stream<Path> files = Files.walk(TEMPLATES)) {
            List<Path> html = files.filter(path -> path.toString().endsWith(".html")).toList();
            assertThat(html).isNotEmpty();
            for (Path file : html) {
                assertThat(Files.readString(file, StandardCharsets.UTF_8)).as(file.toString())
                        .doesNotContain("th:utext", "[(${");
            }
        }
    }

    private void forEachScreen(SoftAssertions softly, ScreenCheck check) {
        for (String lang : List.of("pl", "en")) {
            screens.pages().forEach((name, request) -> softly.check(
                    () -> check.accept(name + " [" + lang + "]", screens.render(name, request, lang))));
        }
    }

    private static List<Control> controls(String html) {
        List<Control> result = new ArrayList<>();
        Matcher matcher = CONTROL.matcher(html);
        while (matcher.find()) {
            Control control = new Control(matcher.group(0), matcher.start());
            String type = control.attribute("type");
            if (!matcher.group(1).equals("input") || type == null || !NOT_FIELDS.contains(type)) {
                result.add(control);
            }
        }
        return result;
    }

    /** The fieldset around a position, from its start tag to the end tag; empty when there is none. */
    private static String enclosingFieldset(String html, int position) {
        int start = html.lastIndexOf("<fieldset", position);
        if (start < 0 || html.lastIndexOf("</fieldset>", position) > start) {
            return "";
        }
        int end = html.indexOf("</fieldset>", position);
        return end < 0 ? "" : html.substring(start, end);
    }

    @FunctionalInterface
    private interface ScreenCheck {
        void accept(String name, String html) throws Exception;
    }

    private record Control(String tag, int start) {

        String attribute(String name) {
            Matcher matcher = Pattern.compile("\\s" + Pattern.quote(name) + "=\"([^\"]*)\"").matcher(tag);
            return matcher.find() ? matcher.group(1) : null;
        }
    }
}
