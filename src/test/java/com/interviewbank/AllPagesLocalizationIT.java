package com.interviewbank;

import static com.interviewbank.HtmlAssertions.assertNoMissingMessages;
import static com.interviewbank.HtmlAssertions.tags;
import static org.assertj.core.api.Assertions.assertThat;

import com.interviewbank.claude.StubClaudeGateway;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Every screen ({@link AllScreens}) renders in Polish and English without missing message keys, with the right
 * {@code <html lang>} and the language switcher marking the current language (SC-009, FR-043).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import({StubClaudeGateway.Config.class, AllScreens.FailingController.class})
class AllPagesLocalizationIT extends AbstractPostgresIT {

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

    @ParameterizedTest
    @ValueSource(strings = {"pl", "en"})
    void everyScreenIsFullyTranslated(String lang) {
        SoftAssertions softly = new SoftAssertions();
        screens.pages().forEach((name, request) -> softly.check(() -> {
            String html = screens.render(name, request, lang);
            softly.check(() -> assertNoMissingMessages(html));
            softly.assertThat(tags(html, "html", "lang=\"" + lang + "\"")).as("%s <html lang>", name).hasSize(1);
            softly.assertThat(tags(html, "a", "hreflang=\"pl\"")).as("%s switcher PL", name).hasSize(1);
            softly.assertThat(tags(html, "a", "hreflang=\"en\"")).as("%s switcher EN", name).hasSize(1);
            softly.assertThat(tags(html, "a", "hreflang=\"" + lang + "\"", "aria-current=\"true\""))
                    .as("%s switcher marks the current language", name).hasSize(1);
        }));
        softly.assertAll();
    }

    @Test
    void englishScreensHaveNoPolishInterfaceText() throws IOException {
        List<String> polishOnly = polishOnlyTexts();
        assertThat(polishOnly).as("Polish texts to look for").hasSizeGreaterThan(50);
        SoftAssertions softly = new SoftAssertions();
        screens.pages().forEach((name, request) -> softly.check(() -> {
            String html = screens.render(name, request, "en");
            for (String text : polishOnly) {
                softly.assertThat(html).as("%s [en] shows Polish text", name).doesNotContain(text);
            }
        }));
        softly.assertAll();
    }

    /**
     * Polish message values that differ from their English value and can be found verbatim in the HTML: long
     * enough to be specific, without MessageFormat arguments and characters that Thymeleaf escapes.
     */
    private static List<String> polishOnlyTexts() throws IOException {
        Properties pl = load("messages.properties");
        Properties en = load("messages_en.properties");
        return pl.stringPropertyNames().stream()
                .map(key -> Map.entry(pl.getProperty(key).strip(), en.getProperty(key, "").strip()))
                .filter(entry -> entry.getKey().length() >= 12 && !entry.getKey().equals(entry.getValue()))
                .map(Map.Entry::getKey)
                .filter(text -> !text.matches(".*[{}'\"&<>].*"))
                .distinct()
                .toList();
    }

    private static Properties load(String name) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = new InputStreamReader(
                AllPagesLocalizationIT.class.getResourceAsStream("/" + name), StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }
}
