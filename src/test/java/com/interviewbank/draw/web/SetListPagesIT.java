package com.interviewbank.draw.web;

import static com.interviewbank.HtmlAssertions.assertNoMissingMessages;
import static com.interviewbank.HtmlAssertions.attr;
import static com.interviewbank.HtmlAssertions.firstText;
import static com.interviewbank.HtmlAssertions.tags;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewbank.AbstractPostgresIT;
import com.interviewbank.TestDatabase;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

/** List of saved sets (contracts/mvc-pages.md "GET /sets"): newest first, paged, links to each set. */
@SpringBootTest
@AutoConfigureMockMvc
class SetListPagesIT extends AbstractPostgresIT {

    private static final Cookie ENGLISH = new Cookie("lang", "en");

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    TestDatabase db;

    @BeforeEach
    void setUp() {
        db = new TestDatabase(jdbc);
        db.reset();
    }

    @AfterEach
    void tearDown() {
        db.reset();
    }

    @Test
    void emptyListInvitesToDrawASet() throws Exception {
        String html = render(get("/sets"));

        assertThat(firstText(html, "h1")).isEqualTo("Zapisane zestawy");
        assertThat(html).contains("Nie ma jeszcze zapisanych zestawów.");
        assertThat(tags(html, "a", "href=\"/draw\"", "class=\"btn btn-primary\"")).hasSize(1);
        assertThat(tags(html, "a", "class=\"nav-link\"", "href=\"/sets\"", "aria-current=\"page\"")).hasSize(1);
    }

    @Test
    void listsSetsNewestFirstWithTheirSummary() throws Exception {
        long jvm = db.question("java", "Czym jest JVM?").timeMinutes(4).insert();
        long index = db.question("sql", "Czym jest indeks?").timeMinutes(6).insert();
        long mock = db.question("testing", "What is a mock?").language("EN").timeMinutes(3).insert();
        long older = db.insertSet(jvm, index);
        long newer = db.insertSet(mock);
        jdbc.update("update question_set set params = '{\"language\": \"EN\"}'::jsonb where id = ?", newer);
        jdbc.update("update category set name = 'SQL / Postgres' where slug = 'sql'");

        String html = render(get("/sets"));

        List<String> items = tags(html, "li", "class=\"card set-summary\"");
        assertThat(items).extracting(item -> attr(item, "data-set"))
                .containsExactly(String.valueOf(newer), String.valueOf(older));
        assertThat(attr(tags(html, "a", "href=\"/sets/" + older + "\"").getFirst(), "href"))
                .isEqualTo("/sets/" + older);
        assertThat(html).contains("Zestaw #" + older, "Zestaw #" + newer, "Zestawy: 2.");
        assertThat(html).contains("Pytania: 2 · około 10 min", "Pytania: 1 · około 3 min");
        assertThat(html).contains("Java · SQL / Postgres", "Testowanie");
        assertThat(html).contains(">polski<", ">angielski<");
        assertThat(tags(html, "time", "datetime=")).hasSize(2);
    }

    @Test
    void listIsPagedByTwenty() throws Exception {
        long question = db.question("java", "Czym jest JVM?").insert();
        long first = 0;
        for (int i = 0; i < 21; i++) {
            long id = db.insertSet(question);
            first = i == 0 ? id : first;
        }

        String firstPage = render(get("/sets"));
        assertThat(tags(firstPage, "li", "class=\"card set-summary\"")).hasSize(20);
        assertThat(firstPage).doesNotContain("data-set=\"" + first + "\"");
        assertThat(attr(tags(firstPage, "a", "rel=\"next\"").getFirst(), "href")).isEqualTo("/sets?page=1");

        String secondPage = render(get("/sets").param("page", "1"));
        assertThat(tags(secondPage, "li", "class=\"card set-summary\"")).extracting(item -> attr(item, "data-set"))
                .containsExactly(String.valueOf(first));
        assertThat(attr(tags(secondPage, "a", "rel=\"prev\"").getFirst(), "href")).isEqualTo("/sets");
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "abc", "99"})
    void invalidOrTooHighPageShowsAPageWithoutErrors(String page) throws Exception {
        db.insertSet(db.question("java", "Czym jest JVM?").insert());

        String html = render(get("/sets").param("page", page));

        assertThat(firstText(html, "h1")).isEqualTo("Zapisane zestawy");
    }

    @Test
    void listIsTranslatedAndTheSetPageLinksBackToIt() throws Exception {
        long setId = db.insertSet(db.question("java", "Czym jest JVM?").timeMinutes(4).insert());

        String html = render(get("/sets").cookie(ENGLISH));
        assertThat(firstText(html, "h1")).isEqualTo("Saved sets");
        assertThat(html).contains("Set #" + setId, "Questions: 1 · about 4 min", ">Polish<", ">Sets<");

        String detail = render(get("/sets/{id}", setId));
        assertThat(tags(detail, "a", "href=\"/sets\"", "no-print")).hasSize(1);
        assertThat(tags(detail, "a", "class=\"nav-link\"", "href=\"/sets\"", "aria-current=\"page\"")).hasSize(1);
    }

    private String render(RequestBuilder request) throws Exception {
        String html = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertNoMissingMessages(html);
        return html;
    }
}
