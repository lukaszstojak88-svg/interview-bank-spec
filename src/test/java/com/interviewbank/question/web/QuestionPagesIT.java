package com.interviewbank.question.web;

import static com.interviewbank.HtmlAssertions.assertNoMissingMessages;
import static com.interviewbank.HtmlAssertions.attr;
import static com.interviewbank.HtmlAssertions.firstText;
import static com.interviewbank.HtmlAssertions.tags;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewbank.AbstractPostgresIT;
import com.interviewbank.TestDatabase;
import jakarta.servlet.http.Cookie;
import java.net.URI;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Question bank screens: list (mockup 02), add, edit, withdraw, restore (contracts/mvc-pages.md, FR-003–FR-007). */
@SpringBootTest
@AutoConfigureMockMvc
class QuestionPagesIT extends AbstractPostgresIT {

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
    void emptyBankExplainsHowToAddQuestions() throws Exception {
        String html = render(get("/questions"));

        assertThat(firstText(html, "h1")).isEqualTo("Bank pytań");
        assertThat(html).contains("Bank jest pusty");
        assertThat(tags(html, "a", "href=\"/questions/new\"")).isNotEmpty();
        assertThat(tags(html, "a", "href=\"/#generate\"")).isNotEmpty();
    }

    @Test
    void listsQuestionsWithDetailsSourceDifficultyAndContentLanguage() throws Exception {
        db.question("java", "Czym różni się HashMap od ConcurrentHashMap?").difficulty("MEDIUM").source("AI")
                .lists("[\"brak blokady całej mapy\"]", "[\"uważa HashMap za bezpieczną\"]",
                        "[\"Jak działa computeIfAbsent?\"]")
                .timeMinutes(4).insert();
        db.question("testing", "What is the difference between a mock and a stub?").difficulty("EASY")
                .language("EN").timeMinutes(3).insert();

        String html = render(get("/questions"));

        assertThat(tags(html, "details", "class=\"question-card\"")).hasSize(2);
        assertThat(html).contains("brak blokady całej mapy", "uważa HashMap za bezpieczną", "Jak działa computeIfAbsent?");
        assertThat(html).contains("Dobra odpowiedź zawiera", "Red flagi", "Pytania pogłębiające");
        assertThat(html).contains("4 min · wygenerowane przez AI", "3 min · dodane ręcznie");
        assertThat(html).contains(">Średnie<", ">Łatwe<", ">Java<", ">Testowanie<");
        assertThat(tags(html, "h2", "lang=\"en\"")).hasSize(1);
        assertThat(tags(html, "h2", "lang=\"pl\"")).hasSize(1);
        assertThat(html).contains("Pytania: 2");
    }

    @Test
    void filtersByCategoryDifficultyPhraseAndLanguage() throws Exception {
        db.question("java", "Jak działa Garbage Collector?").difficulty("HARD").insert();
        db.question("java", "How does the garbage collector work?").difficulty("HARD").language("EN").insert();
        db.question("java", "Czym jest klasa?").difficulty("EASY").insert();
        db.question("spring", "Jak działa proxy w Springu?").difficulty("HARD").insert();

        assertThat(render(get("/questions").param("category", "spring")))
                .contains("Jak działa proxy w Springu?").doesNotContain("Czym jest klasa?");
        assertThat(render(get("/questions").param("difficulty", "EASY")))
                .contains("Czym jest klasa?").doesNotContain("Jak działa proxy w Springu?");
        assertThat(render(get("/questions").param("q", "garbage").param("language", "EN")))
                .contains("How does the garbage collector work?").doesNotContain("Jak działa Garbage Collector?");

        String filtered = render(get("/questions").param("category", "java").param("q", "klasa"));
        assertThat(attr(tags(filtered, "option", "value=\"java\"", "selected").getFirst(), "value")).isEqualTo("java");
        assertThat(attr(tags(filtered, "input", "name=\"q\"").getFirst(), "value")).isEqualTo("klasa");
    }

    @Test
    void noMatchUnderFiltersIsExplained() throws Exception {
        db.question("java", "Czym jest klasa?").insert();

        assertThat(render(get("/questions").param("q", "kubernetes")))
                .contains("Żadne pytanie nie pasuje do filtrów.").doesNotContain("Bank jest pusty");
    }

    @Test
    void withdrawnQuestionsAreHiddenUnlessRequested() throws Exception {
        db.question("java", "Pytanie aktywne").insert();
        db.question("java", "Pytanie wycofane").inactive().insert();

        assertThat(render(get("/questions"))).doesNotContain("Pytanie wycofane");
        String all = render(get("/questions").param("includeInactive", "true"));
        assertThat(all).contains("Pytanie wycofane", "Wycofane");
        assertThat(tags(all, "input", "name=\"includeInactive\"", "checked")).hasSize(1);
    }

    @Test
    void pagesTheList() throws Exception {
        for (int i = 1; i <= 25; i++) {
            db.question("java", "Pytanie numer %02d o Javie".formatted(i)).insert();
        }

        String first = render(get("/questions").param("category", "java"));
        assertThat(tags(first, "details", "class=\"question-card\"")).hasSize(20);
        assertThat(first).contains("Strona 1 z 2");
        assertThat(attr(tags(first, "a", "rel=\"next\"").getFirst(), "href"))
                .isEqualTo("/questions?category=java&page=1");

        String second = render(get("/questions").param("category", "java").param("page", "1"));
        assertThat(tags(second, "details", "class=\"question-card\"")).hasSize(5);
        assertThat(attr(tags(second, "a", "rel=\"prev\"").getFirst(), "href"))
                .isEqualTo("/questions?category=java");
    }

    @Test
    void listHasEditAndWithdrawActions() throws Exception {
        long id = db.question("java", "Pytanie aktywne").insert();
        long withdrawn = db.question("java", "Pytanie wycofane").inactive().insert();

        String html = render(get("/questions").param("includeInactive", "true"));

        assertThat(tags(html, "a", "href=\"/questions/" + id + "/edit\"")).hasSize(1);
        assertThat(tags(html, "form", "action=\"/questions/" + id + "/withdraw\"", "method=\"post\"")).hasSize(1);
        assertThat(tags(html, "form", "action=\"/questions/" + withdrawn + "/restore\"", "method=\"post\"")).hasSize(1);
        assertThat(attr(tags(html, "input", "name=\"returnTo\"").getFirst(), "value"))
                .isEqualTo("/questions?includeInactive=true");
    }

    @Test
    void newQuestionFormDefaultsToTheUiLanguageAndGivenCategory() throws Exception {
        String pl = render(get("/questions/new").param("category", "sql"));
        assertThat(firstText(pl, "h1")).isEqualTo("Nowe pytanie");
        assertThat(tags(pl, "option", "value=\"PL\"", "selected")).hasSize(1);
        assertThat(tags(pl, "option", "value=\"sql\"", "selected")).hasSize(1);
        for (String field : new String[] {"text", "goodAnswerPoints", "redFlags", "followUps", "timeMinutes"}) {
            assertThat(tags(pl, "label", "for=\"" + field + "\"")).as(field).hasSize(1);
        }

        String en = render(get("/questions/new").cookie(new Cookie("lang", "en")));
        assertThat(firstText(en, "h1")).isEqualTo("New question");
        assertThat(tags(en, "option", "value=\"EN\"", "selected")).hasSize(1);
    }

    @Test
    void createsAQuestionFromTheForm() throws Exception {
        MvcResult result = mockMvc.perform(validForm(post("/questions")).param("category", "java"))
                .andExpect(redirectedUrl("/questions?category=java"))
                .andReturn();

        assertThat(String.valueOf(result.getFlashMap().get("flashMessages"))).contains("Dodano pytanie.");
        Map<String, Object> row = jdbc.queryForMap("""
                select text, difficulty, language, source, time_minutes, good_answer_points::text as points,
                       red_flags::text as flags, follow_ups::text as follow_ups
                from question""");
        assertThat(row).containsEntry("text", "Czym jest JVM i jak działa?")
                .containsEntry("difficulty", "HARD")
                .containsEntry("language", "EN")
                .containsEntry("source", "MANUAL");
        assertThat(((Number) row.get("time_minutes")).intValue()).isEqualTo(6);
        assertThat(row.get("points")).isEqualTo("[\"wykonuje bajtkod\", \"zarządza pamięcią\"]");
        assertThat(row.get("flags")).isEqualTo("[]");
        assertThat(row.get("follow_ups")).isEqualTo("[\"A JIT?\"]");
    }

    @Test
    void invalidQuestionKeepsValuesAndShowsErrors() throws Exception {
        String html = render(post("/questions").param("category", "java").param("text", "Za krotko")
                .param("difficulty", "EASY").param("goodAnswerPoints", " \n ").param("timeMinutes", "0")
                .param("language", "PL"));

        assertThat(html).contains("Popraw zaznaczone pola", ">Za krotko</textarea>");
        assertThat(tags(html, "p", "id=\"text-error\"")).hasSize(1);
        assertThat(tags(html, "p", "id=\"goodAnswerPoints-error\"")).hasSize(1);
        assertThat(tags(html, "p", "id=\"timeMinutes-error\"")).hasSize(1);
        assertThat(db.countQuestions()).isZero();
    }

    @Test
    void duplicateQuestionIsAFieldError() throws Exception {
        db.question("java", "czym jest jvm i jak działa").insert();

        String html = render(validForm(post("/questions")).param("category", "java"));

        assertThat(html).contains("Takie pytanie już istnieje w tej kategorii.");
        assertThat(db.countQuestions()).isEqualTo(1);
    }

    @Test
    void editFormShowsCurrentValuesWithAnEditableLanguage() throws Exception {
        long id = db.question("java", "Czym jest JVM?").lists("[\"a\", \"b\"]", "[]", "[]").insert();

        String html = render(get("/questions/{id}/edit", id));

        assertThat(firstText(html, "h1")).isEqualTo("Edycja pytania");
        assertThat(html).contains(">Czym jest JVM?</textarea>", ">a\nb</textarea>");
        assertThat(tags(html, "select", "name=\"language\"")).hasSize(1);
        assertThat(tags(html, "select", "name=\"language\"", "disabled")).isEmpty();
        assertThat(tags(html, "form", "action=\"/questions/" + id + "/edit\"")).hasSize(1);
    }

    @Test
    void savesAnEditedQuestion() throws Exception {
        long id = db.question("java", "Czym jest JVM?").insert();

        MvcResult result = mockMvc.perform(validForm(post("/questions/{id}/edit", id)))
                .andExpect(redirectedUrl("/questions?category=java"))
                .andReturn();

        assertThat(String.valueOf(result.getFlashMap().get("flashMessages"))).contains("Zapisano zmiany w pytaniu.");
        Map<String, Object> row = jdbc.queryForMap("select text, language, updated_at from question where id = ?", id);
        assertThat(row).containsEntry("text", "Czym jest JVM i jak działa?").containsEntry("language", "EN");
        assertThat(row.get("updated_at")).isNotNull();
    }

    @Test
    void editingAMissingQuestionShowsTheNotFoundPage() throws Exception {
        mockMvc.perform(get("/questions/{id}/edit", 999_999)).andExpect(status().isNotFound());
    }

    @Test
    void withdrawsAndRestoresWithPostRedirectGet() throws Exception {
        long id = db.question("java", "Czym jest JVM?").insert();

        MvcResult withdrawn = mockMvc.perform(post("/questions/{id}/withdraw", id)
                        .param("returnTo", "/questions?category=java"))
                .andExpect(redirectedUrl("/questions?category=java"))
                .andReturn();
        assertThat(String.valueOf(withdrawn.getFlashMap().get("flashMessages"))).contains("Pytanie zostało wycofane.");
        assertThat(jdbc.queryForObject("select active from question where id = ?", Boolean.class, id)).isFalse();

        mockMvc.perform(post("/questions/{id}/restore", id))
                .andExpect(redirectedUrl("/questions"));
        assertThat(jdbc.queryForObject("select active from question where id = ?", Boolean.class, id)).isTrue();
    }

    @Test
    void returnToMustBeALocalQuestionsAddress() throws Exception {
        long id = db.question("java", "Czym jest JVM?").insert();

        mockMvc.perform(post("/questions/{id}/withdraw", id).param("returnTo", "https://example.com/questions"))
                .andExpect(redirectedUrl("/questions"));
        mockMvc.perform(post("/questions/{id}/restore", id).param("returnTo", "//example.com/questions"))
                .andExpect(redirectedUrl("/questions"));
        mockMvc.perform(post("/questions/{id}/withdraw", id).param("returnTo", "/questions?q={x}"))
                .andExpect(redirectedUrl("/questions"));
    }

    @Test
    void withdrawingAMissingQuestionShowsTheNotFoundPage() throws Exception {
        mockMvc.perform(post("/questions/{id}/withdraw", 999_999)).andExpect(status().isNotFound());
    }

    @Test
    void everyScreenRendersInEnglish() throws Exception {
        long id = db.question("java", "Czym jest JVM?").source("AI").insert();
        Cookie en = new Cookie("lang", "en");

        String list = render(get("/questions").cookie(en));
        assertThat(firstText(list, "h1")).isEqualTo("Question bank");
        assertThat(list).contains("A good answer includes", "generated by AI", "Medium");

        assertThat(firstText(render(get("/questions/{id}/edit", id).cookie(en)), "h1")).isEqualTo("Edit question");
        assertThat(render(get("/questions").cookie(en).param("q", "nothing")))
                .contains("No question matches the filters.");
    }

    @Test
    void pagingAndReturnLinksKeepAPlusInTheSearchPhrase() throws Exception {
        for (int i = 1; i <= 21; i++) {
            db.question("java", "Pytanie %02d o C++ i szablony".formatted(i)).insert();
        }

        String html = render(get("/questions").param("q", "C++").param("size", "20"));

        assertThat(attr(tags(html, "a", "rel=\"next\"").getFirst(), "href")).isEqualTo("/questions?q=C%2B%2B&page=1");
        assertThat(attr(tags(html, "input", "name=\"returnTo\"").getFirst(), "value")).isEqualTo("/questions?q=C%2B%2B");
        String second = render(get(URI.create("/questions?q=C%2B%2B&page=1")));
        assertThat(tags(second, "details", "class=\"question-card\"")).hasSize(1);
    }

    @Test
    void pagingLinksKeepACustomPageSize() throws Exception {
        for (int i = 1; i <= 7; i++) {
            db.question("java", "Pytanie numer %02d o Javie".formatted(i)).insert();
        }

        String html = render(get("/questions").param("size", "5"));

        assertThat(tags(html, "details", "class=\"question-card\"")).hasSize(5);
        assertThat(attr(tags(html, "a", "rel=\"next\"").getFirst(), "href")).isEqualTo("/questions?size=5&page=1");
    }

    @Test
    void invalidFilterAndPagingValuesAreIgnored() throws Exception {
        db.question("java", "Czym jest klasa?").insert();
        db.question("spring", "Jak działa proxy w Springu?").insert();

        String html = render(get("/questions?difficulty=VERY_HARD&language=DE&page=-1&size=500"));

        assertThat(tags(html, "details", "class=\"question-card\"")).hasSize(2);
        assertThat(tags(html, "option", "value=\"\"", "selected")).isEmpty();
    }

    @Test
    void questionFormLinksErrorsToFields() throws Exception {
        String html = render(post("/questions").param("category", "java").param("text", "Za krotko")
                .param("difficulty", "EASY").param("goodAnswerPoints", "").param("timeMinutes", "5"));

        assertThat(tags(html, "textarea", "name=\"text\"", "aria-describedby=\"text-error\"")).hasSize(1);
        assertThat(tags(html, "textarea", "name=\"goodAnswerPoints\"",
                "aria-describedby=\"goodAnswerPoints-hint goodAnswerPoints-error\"")).hasSize(1);
        assertThat(tags(html, "textarea", "name=\"redFlags\"", "aria-describedby=\"redFlags-hint\"")).hasSize(1);
    }

    private static MockHttpServletRequestBuilder validForm(MockHttpServletRequestBuilder request) {
        return request.param("text", "Czym jest JVM i jak działa?")
                .param("difficulty", "HARD")
                .param("goodAnswerPoints", "wykonuje bajtkod\r\n\r\n  zarządza pamięcią  ")
                .param("redFlags", "")
                .param("followUps", "A JIT?")
                .param("timeMinutes", "6")
                .param("language", "EN");
    }

    private String render(RequestBuilder request) throws Exception {
        String html = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertNoMissingMessages(html);
        return html;
    }
}
