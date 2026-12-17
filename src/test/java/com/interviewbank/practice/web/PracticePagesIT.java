package com.interviewbank.practice.web;

import static com.interviewbank.HtmlAssertions.assertNoMissingMessages;
import static com.interviewbank.HtmlAssertions.attr;
import static com.interviewbank.HtmlAssertions.firstText;
import static com.interviewbank.HtmlAssertions.tags;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewbank.AbstractPostgresIT;
import com.interviewbank.TestClients;
import com.interviewbank.TestClients.Client;
import com.interviewbank.TestDatabase;
import com.interviewbank.claude.StubClaudeGateway;
import com.interviewbank.claude.exception.ClaudeUnavailableException;
import com.interviewbank.practice.PointStatus;
import com.interviewbank.practice.service.evaluation.AnswerEvaluation;
import com.interviewbank.practice.service.evaluation.PointAssessment;
import jakarta.servlet.http.Cookie;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;

/** Practice screens (mockups 04–06, contracts/mvc-pages.md, FR-024–FR-030, SC-005). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(StubClaudeGateway.Config.class)
class PracticePagesIT extends AbstractPostgresIT {

    private static final String OPERATION = "evaluate-answer";
    private static final Cookie ENGLISH = new Cookie("lang", "en");
    private static final String CRITERION = "kod bajtowy";
    private static final String RED_FLAG = "myli JVM z JDK";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    StubClaudeGateway claude;

    TestDatabase db;
    long first;
    long second;
    long setId;

    @BeforeEach
    void setUp() {
        db = new TestDatabase(jdbc);
        db.reset();
        claude.reset();
        first = db.question("java", "Czym jest JVM?").difficulty("HARD").timeMinutes(5)
                .lists("[\"kod bajtowy\", \"zarządzanie pamięcią\"]", "[\"myli JVM z JDK\"]", "[]").insert();
        second = db.question("sql", "Czym jest indeks?")
                .lists("[\"przyspiesza wyszukiwanie\"]", "[\"twierdzi, że indeks nic nie kosztuje\"]", "[]").insert();
        setId = db.insertSet(first, second);
    }

    @AfterEach
    void tearDown() {
        claude.reset();
        db.reset();
    }

    @Test
    void startPageHasDrawParametersAndAnEmptyState() throws Exception {
        String html = render(get("/practice"));
        assertThat(firstText(html, "h1")).isEqualTo("Trening");
        assertThat(tags(html, "form", "action=\"/practice\"", "method=\"post\"")).hasSize(1);
        assertThat(tags(html, "input", "name=\"categories\"")).hasSize(6);
        assertThat(tags(html, "a", "class=\"nav-link\"", "href=\"/practice\"", "aria-current=\"page\"")).hasSize(1);

        db.reset();
        assertThat(render(get("/practice"))).contains("Bank pytań jest pusty");
    }

    @Test
    void startWithDrawParametersOpensTheFirstQuestionOfANewSession() throws Exception {
        String location = mockMvc.perform(post("/practice").param("totalCount", "1").param("categories", "sql")
                        .param("language", "PL"))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();

        assertThat(location).matches("/practice/[0-9a-f-]{36}/q/1");
        assertThat(render(get(location))).contains("Czym jest indeks?");
    }

    @Test
    void startWithoutMatchingQuestionsStaysOnTheForm() throws Exception {
        String html = render(post("/practice").param("totalCount", "1").param("language", "EN"));

        assertThat(html).contains("Bank nie zawiera pytań spełniających warunki losowania");
    }

    @Test
    void setPageButtonStartsANewSessionEachTime() throws Exception {
        String setPage = render(get("/sets/{id}", setId));
        String form = tags(setPage, "form", "action=\"/practice\"").getFirst();
        assertThat(attr(form, "class")).contains("no-print");
        assertThat(tags(setPage, "input", "name=\"questionSetId\"", "value=\"" + setId + "\"")).hasSize(1);
        assertThat(setPage).contains(">Trenuj na tym zestawie<");

        String one = startOnSet();
        String two = startOnSet();
        assertThat(one).isNotEqualTo(two);
        assertThat(jdbc.queryForObject("select count(*) from practice_session", Long.class)).isEqualTo(2);
    }

    @Test
    void questionPageHasNoCriteriaAndShowsProgress() throws Exception {
        String session = startOnSet();

        String html = render(get("/practice/{id}/q/1", session));

        assertThat(firstText(html, "h1")).isEqualTo("Czym jest JVM?");
        assertThat(html).doesNotContain(CRITERION, "zarządzanie pamięcią", RED_FLAG, "przyspiesza wyszukiwanie",
                "twierdzi, że indeks nic nie kosztuje");
        assertThat(html).contains("Pytanie 1 z 2", "Ukończone: 0 z 2", "sugerowany czas: 5 min", ">Trudne<",
                "0 / 4000 znaków");
        assertThat(tags(html, "div", "role=\"progressbar\"", "aria-valuenow=\"0\"")).hasSize(1);
        assertThat(tags(html, "textarea", "name=\"answerText\"", "maxlength=\"4000\"")).hasSize(1);
        assertThat(tags(html, "label", "for=\"answerText\"")).hasSize(1);
        assertThat(tags(html, "button", "formaction=\"/practice/" + session + "/q/1/skip\"")).hasSize(1);
        assertThat(tags(html, "h1", "lang=\"pl\"")).hasSize(1);
    }

    @Test
    void answerLeadsToTheEvaluationAndTheNextQuestion() throws Exception {
        String session = startOnSet();
        claude.enqueue(OPERATION, new AnswerEvaluation(List.of(
                new PointAssessment(CRITERION, PointStatus.COVERED, "Dobrze."),
                new PointAssessment("zarządzanie pamięcią", PointStatus.PARTIAL, "Częściowo.")),
                List.of(RED_FLAG), "Dobra podstawa.", "Dopowiedz GC."));

        mockMvc.perform(post("/practice/{id}/q/1", session).with(TestClients.newClient())
                        .param("answerText", "JVM uruchamia kod bajtowy."))
                .andExpect(redirectedUrl("/practice/" + session + "/q/1/feedback"));

        String feedback = render(get("/practice/{id}/q/1/feedback", session));
        assertThat(feedback).contains(CRITERION, "✓ Pokryte", "◐ Częściowo", "Dobrze.", RED_FLAG, "Dobra podstawa.",
                "Dopowiedz GC.", "JVM uruchamia kod bajtowy.", ">60<", "pokryte: 1, częściowo: 1, brak: 0");
        assertThat(feedback).doesNotContain("przyspiesza wyszukiwanie");
        assertThat(tags(feedback, "a", "href=\"/practice/" + session + "/q/2\"")).hasSize(1);
        assertThat(feedback).doesNotContain("Spróbuj ponownie");

        // the answered question goes to its evaluation; a second answer is not possible
        mockMvc.perform(get("/practice/{id}/q/1", session))
                .andExpect(redirectedUrl("/practice/" + session + "/q/1/feedback"));
        mockMvc.perform(post("/practice/{id}/q/1", session).with(TestClients.newClient()).param("answerText", "x"))
                .andExpect(redirectedUrl("/practice/" + session + "/q/1/feedback"));
        assertThat(claude.requests()).hasSize(1);
    }

    @Test
    void emptyOrTooLongAnswerStaysOnTheQuestionWithAFieldError() throws Exception {
        String session = startOnSet();

        String blank = render(post("/practice/{id}/q/1", session).with(TestClients.newClient())
                .param("answerText", "   "));
        assertThat(blank).contains("Wpisz odpowiedź albo pomiń pytanie.");
        assertThat(tags(blank, "textarea", "aria-invalid=\"true\"")).hasSize(1);

        String tooLong = render(post("/practice/{id}/q/1", session).with(TestClients.newClient())
                .param("answerText", "x".repeat(4001)));
        assertThat(tooLong).contains("Odpowiedź może mieć najwyżej 4000 znaków.");
        assertThat(claude.requests()).isEmpty();
    }

    @Test
    void unavailableAiComesBackToTheQuestionWithTheAnswerKept() throws Exception {
        String session = startOnSet();
        claude.enqueue(OPERATION, new ClaudeUnavailableException("error.ai.unavailable", new IOException("timeout")));
        MockHttpSession http = new MockHttpSession();

        MvcResult result = mockMvc.perform(post("/practice/{id}/q/1", session).session(http)
                        .with(TestClients.newClient()).param("answerText", "Moja odpowiedź."))
                .andExpect(redirectedUrl("/practice/" + session + "/q/1"))
                .andExpect(flash().attribute("answerText", "Moja odpowiedź."))
                .andReturn();

        String html = render(get("/practice/{id}/q/1", session).session(http)
                .flashAttrs(result.getFlashMap()));
        assertThat(html).contains("Usługa AI jest chwilowo niedostępna", "Moja odpowiedź.");
    }

    @Test
    void rateLimitComesBackToTheQuestionWithAMessage() throws Exception {
        String session = startOnSet();
        Client client = TestClients.newClient();
        String page = "http://localhost/practice/" + session + "/q/1";
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/practice/{id}/q/1", session).with(client).param("answerText", " "));
        }

        MockHttpSession http = new MockHttpSession();

        mockMvc.perform(post("/practice/{id}/q/1", session).session(http).with(client).header("Referer", page)
                        .param("answerText", "Odpowiedź."))
                .andExpect(redirectedUrl("/practice/" + session + "/q/1"));

        // the limit filter keeps its message in the HTTP session's flash map for the next page
        assertThat(render(get("/practice/{id}/q/1", session).session(http))).contains("Zbyt wiele żądań, spróbuj za");
        assertThat(claude.requests()).isEmpty();
    }

    @Test
    void skipMovesOnAndTheSummaryMarksTheQuestionSkipped() throws Exception {
        String session = startOnSet();

        mockMvc.perform(post("/practice/{id}/q/1/skip", session))
                .andExpect(redirectedUrl("/practice/" + session + "/q/2"));
        mockMvc.perform(post("/practice/{id}/q/2/skip", session))
                .andExpect(redirectedUrl("/practice/" + session + "/summary"));

        String summary = render(get("/practice/{id}/summary", session));
        assertThat(firstText(summary, "h1")).isEqualTo("Podsumowanie sesji");
        assertThat(summary).contains("0 · pominięte", "Do powtórki", "Java: Czym jest JVM?",
                "SQL / PostgreSQL: Czym jest indeks?", "Ukończone pytania: 2 z 2");
        assertThat(tags(summary, "li", "data-status=\"SKIPPED\"")).hasSize(2);
        assertThat(tags(summary, "a", "href=\"/practice/" + session + "/q/1/feedback\"")).hasSize(1);

        String skipped = render(get("/practice/{id}/q/1/feedback", session));
        assertThat(skipped).contains("Pytanie pominięte").doesNotContain(CRITERION);
        assertThat(claude.requests()).isEmpty();
    }

    @Test
    void unknownExpiredAndMalformedSessionsShowTheSamePage() throws Exception {
        String session = startOnSet();
        jdbc.update("delete from practice_session");

        String unknownId = UUID.randomUUID().toString();
        String deleted = expired("/practice/" + session + "/q/1");
        String unknown = expired("/practice/" + unknownId + "/q/1");
        String malformed = expired("/practice/abc/summary");

        assertThat(firstText(deleted, "h1")).isEqualTo("Sesja wygasła lub nie istnieje");
        // the pages differ only in the requested address, which the language switcher links keep
        assertThat(deleted.replace(session, "ID")).isEqualTo(unknown.replace(unknownId, "ID"));
        assertThat(firstText(malformed, "h1")).isEqualTo(firstText(deleted, "h1"));
    }

    @Test
    void sessionAddressesDoNotAppearInTheBankOrSets() throws Exception {
        String session = startOnSet();

        for (String page : List.of("/", "/questions", "/sets", "/sets/" + setId, "/draw", "/practice")) {
            assertThat(render(get(page))).as(page).doesNotContain(session);
        }
    }

    @Test
    void pagesAreTranslated() throws Exception {
        String session = startOnSet();

        assertThat(render(get("/practice/{id}/q/1", session).cookie(ENGLISH)))
                .contains("Question 1 of 2", "Send for evaluation", "Skip question", "0 / 4000 characters");
        mockMvc.perform(post("/practice/{id}/q/1/skip", session));
        assertThat(render(get("/practice/{id}/summary", session).cookie(ENGLISH)))
                .contains("Session summary", "0 · skipped", "To review");
        assertThat(render(get("/practice").cookie(ENGLISH))).contains("Start practice");

        String expired = mockMvc.perform(get("/practice/{id}/summary", UUID.randomUUID()).cookie(ENGLISH))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(expired).contains("The session has expired or does not exist");
    }

    private String startOnSet() throws Exception {
        String location = mockMvc.perform(post("/practice").param("questionSetId", String.valueOf(setId)))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        assertThat(location).matches("/practice/[0-9a-f-]{36}/q/1");
        return location.substring("/practice/".length(), location.indexOf("/q/"));
    }

    private String expired(String url) throws Exception {
        String html = mockMvc.perform(get(url)).andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertNoMissingMessages(html);
        return html;
    }

    private String render(RequestBuilder request) throws Exception {
        String html = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertNoMissingMessages(html);
        return html;
    }
}
