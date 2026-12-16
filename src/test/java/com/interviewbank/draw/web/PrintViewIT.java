package com.interviewbank.draw.web;

import static com.interviewbank.HtmlAssertions.assertNoMissingMessages;
import static com.interviewbank.HtmlAssertions.attr;
import static com.interviewbank.HtmlAssertions.tags;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewbank.AbstractPostgresIT;
import com.interviewbank.TestDatabase;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

/** Print version of a set (FR-023): no navigation, buttons or forms, questions not split across pages. */
@SpringBootTest
@AutoConfigureMockMvc
class PrintViewIT extends AbstractPostgresIT {

    private static final Pattern PRINT_RULES = Pattern.compile("@media print\\s*\\{(.*?)\\n}", Pattern.DOTALL);

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    TestDatabase db;

    long setId;

    @BeforeEach
    void setUp() {
        db = new TestDatabase(jdbc);
        db.reset();
        setId = db.insertSet(db.question("java", "Czym jest JVM?").insert(),
                db.question("sql", "Czym jest indeks?").insert());
    }

    @AfterEach
    void tearDown() {
        db.reset();
    }

    @Test
    void setPageHasAPrintButtonAndExportLinksHiddenInPrint() throws Exception {
        String html = render(get("/sets/{id}", setId));

        String print = single(tags(html, "button", "data-print"));
        assertThat(attr(print, "type")).isEqualTo("button");
        assertThat(attr(print, "class")).contains("no-print");
        assertThat(html).contains(">Drukuj<");
        assertThat(tags(html, "script", "src=\"/js/print.js\"")).hasSize(1);

        assertThat(attr(single(tags(html, "div", "class=\"set-actions no-print\"")), "class")).contains("no-print");
        assertThat(tags(html, "a", "href=\"/sets/" + setId + "/export.md\"", "download")).hasSize(1);
        assertThat(tags(html, "a", "href=\"/sets/" + setId + "/export.json\"", "download")).hasSize(1);
        assertThat(html).contains(">Pobierz Markdown<", ">Pobierz JSON<");
    }

    @Test
    void navigationFormsAndButtonsAreHiddenInPrintAndQuestionsAreNotSplit() throws Exception {
        String html = render(get("/sets/{id}", setId));
        assertThat(tags(html, "header", "class=\"site-header\"")).hasSize(1);
        assertThat(tags(html, "a", "class=\"skip-link\"")).hasSize(1);
        assertThat(tags(html, "li", "class=\"card set-item\"")).hasSize(2);
        assertThat(tags(html, "form")).isNotEmpty();
        assertThat(tags(html, "form")).allSatisfy(form -> assertThat(form).contains("method=\"post\""));

        String print = printRules();
        assertThat(print).contains(".site-header", ".skip-link", ".no-print", "form", ".btn", ".flash-list");
        assertThat(print).containsPattern("\\.set-item[^{]*\\{[^}]*break-inside: avoid");
        assertThat(print).containsPattern("body[^{]*\\{[^}]*background: #FFFFFF[^}]*color: #000000");
    }

    @Test
    void printLabelsAreTranslated() throws Exception {
        String html = render(get("/sets/{id}", setId).cookie(new Cookie("lang", "en")));

        assertThat(html).contains(">Print<", ">Download Markdown<", ">Download JSON<");
    }

    private String printRules() throws Exception {
        String css = mockMvc.perform(get("/css/app.css")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Matcher matcher = PRINT_RULES.matcher(css);
        assertThat(matcher.find()).as("@media print block in app.css").isTrue();
        return matcher.group(1);
    }

    private static String single(java.util.List<String> tags) {
        assertThat(tags).hasSize(1);
        return tags.getFirst();
    }

    private String render(RequestBuilder request) throws Exception {
        String html = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertNoMissingMessages(html);
        return html;
    }
}
