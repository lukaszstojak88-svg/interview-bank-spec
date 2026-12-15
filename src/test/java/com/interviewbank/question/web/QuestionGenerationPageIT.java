package com.interviewbank.question.web;

import static com.interviewbank.HtmlAssertions.assertNoMissingMessages;
import static com.interviewbank.HtmlAssertions.tags;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewbank.AbstractPostgresIT;
import com.interviewbank.TestClients;
import com.interviewbank.TestClients.Client;
import com.interviewbank.TestDatabase;
import com.interviewbank.claude.StubClaudeGateway;
import com.interviewbank.claude.exception.ClaudeResponseInvalidException;
import com.interviewbank.claude.exception.ClaudeUnavailableException;
import com.interviewbank.common.concurrency.InFlightGuard;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.service.generation.GeneratedQuestion;
import com.interviewbank.question.service.generation.GeneratedQuestions;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Generation form on the category screen (mockup 01, contracts/mvc-pages.md, FR-008–FR-012, FR-041). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(StubClaudeGateway.Config.class)
class QuestionGenerationPageIT extends AbstractPostgresIT {

    private static final String OPERATION = "generate-questions";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    StubClaudeGateway gateway;

    @Autowired
    InFlightGuard inFlightGuard;

    @Autowired
    JdbcTemplate jdbc;

    TestDatabase db;

    @BeforeEach
    void setUp() {
        db = new TestDatabase(jdbc);
        db.reset();
        gateway.reset();
    }

    @AfterEach
    void tearDown() {
        db.reset();
        gateway.reset();
    }

    @Test
    void formHasAllFieldsWithDefaultsAndTheDurationHint() throws Exception {
        String panel = panel(render(get("/")));

        assertThat(tags(panel, "form", "action=\"/categories/generate\"", "method=\"post\"")).hasSize(1);
        assertThat(panel).contains("Generuj pytania", "Generowanie może potrwać kilkanaście sekund.");
        assertThat(tags(panel, "label", "for=\"category\"")).hasSize(1);
        assertThat(tags(panel, "option", "value=\"java\"")).hasSize(1);
        assertThat(tags(panel, "option", "value=\"architecture\"")).hasSize(1);
        assertThat(tags(panel, "input", "name=\"count\"", "value=\"10\"", "min=\"1\"", "max=\"20\"")).hasSize(1);
        assertThat(tags(panel, "label", "for=\"count\"")).hasSize(1);
        assertThat(tags(panel, "option", "value=\"MID\"", "selected")).hasSize(1);
        assertThat(tags(panel, "label", "for=\"seniority\"")).hasSize(1);
        assertThat(panel).contains("<fieldset", "<legend");
        assertThat(tags(panel, "input", "type=\"radio\"", "name=\"difficulty\"")).hasSize(4);
        assertThat(tags(panel, "input", "type=\"radio\"", "value=\"MIXED\"", "checked")).hasSize(1);
        assertThat(panel).contains(">Łatwe<", ">Średnie<", ">Trudne<", ">Mieszane<");
        assertThat(tags(panel, "option", "value=\"PL\"", "selected")).hasSize(1);
        assertThat(tags(panel, "label", "for=\"language\"")).hasSize(1);
        assertThat(tags(panel, "button", "type=\"submit\"", "data-busy-text=\"Generuję…\"")).hasSize(1);
    }

    @Test
    void englishInterfaceDefaultsTheLanguageToEnglish() throws Exception {
        String panel = panel(render(get("/").cookie(new Cookie("lang", "en"))));

        assertThat(panel).contains("Generate questions", "Generation can take a dozen or so seconds.", ">Mixed<");
        assertThat(tags(panel, "option", "value=\"EN\"", "selected")).hasSize(1);
        assertThat(tags(panel, "button", "data-busy-text=\"Generating…\"")).hasSize(1);
    }

    @Test
    void generatesAndShowsTheSummaryNextToTheForm() throws Exception {
        db.question("spring", "Jak działa @Transactional?").insert();
        gateway.enqueue(OPERATION, new GeneratedQuestions(List.of(
                question("Jak działa @Transactional?"),
                question("Czym jest kontekst aplikacji Springa?"),
                question("Jak działa proxy w Springu?"),
                new GeneratedQuestion("Za krótkie", Difficulty.MEDIUM, List.of(), List.of(), List.of(), 5))));

        MvcResult result = mockMvc.perform(form("spring", "4").param("language", "EN"))
                .andExpect(redirectedUrl("/#generate"))
                .andReturn();
        String panel = panel(render(get("/").flashAttrs(result.getFlashMap())));

        assertThat(panel).contains("Gotowe: kategoria Spring", "Zamówiono: 4", "Dodano: 2",
                "Pominięto jako duplikaty: 1", "Odrzucono jako niepoprawne: 1");
        assertThat(panel).containsPattern("Generowanie trwało \\d+ s\\.");
        assertThat(jdbc.queryForList("select language from question where source = 'AI'", String.class))
                .containsExactly("EN", "EN");
        String list = render(get("/questions").param("category", "spring").param("language", "EN"));
        assertThat(list).contains("Czym jest kontekst aplikacji Springa?", "wygenerowane przez AI");
    }

    @Test
    void summaryIsInEnglishInTheEnglishInterface() throws Exception {
        gateway.enqueue(OPERATION, new GeneratedQuestions(List.of(question("What is a bean scope in Spring?"))));

        MvcResult result = mockMvc.perform(form("spring", "1").cookie(new Cookie("lang", "en")))
                .andExpect(redirectedUrl("/#generate"))
                .andReturn();
        String panel = panel(render(get("/").cookie(new Cookie("lang", "en")).flashAttrs(result.getFlashMap())));

        assertThat(panel).contains("Done: category Spring", "Requested: 1", "Added: 1", "Skipped as duplicates: 0",
                "Rejected as invalid: 0");
        assertThat(jdbc.queryForObject("select language from question", String.class)).isEqualTo("EN");
    }

    @Test
    void invalidFormIsShownAgainWithErrorsAtTheFields() throws Exception {
        String html = render(form("spring", "50", "HARD", "MID"));
        String panel = panel(html);

        assertThat(panel).contains("Popraw zaznaczone pola", "Wartość może wynosić najwyżej 20");
        assertThat(tags(panel, "input", "name=\"count\"", "aria-invalid=\"true\"", "value=\"50\"")).hasSize(1);
        assertThat(tags(panel, "input", "value=\"HARD\"", "checked")).hasSize(1);
        assertThat(html).contains("data-category=\"java\"");
        assertThat(gateway.requests()).isEmpty();
    }

    @Test
    void valuesThatAreNotNumbersOrKnownLevelsAreFieldErrors() throws Exception {
        String panel = panel(render(form("spring", "abc", "EXTREME", "MID")));

        assertThat(tags(panel, "p", "id=\"count-error\"")).hasSize(1);
        assertThat(tags(panel, "p", "id=\"difficulty-error\"")).hasSize(1);
        assertThat(panel).contains("Niepoprawna wartość");
        assertThat(gateway.requests()).isEmpty();
    }

    @Test
    void emptyCategoryIsAFieldError() throws Exception {
        String panel = panel(render(form("", "3")));

        assertThat(tags(panel, "p", "id=\"category-error\"")).hasSize(1);
        assertThat(panel).contains("To pole jest wymagane");
        assertThat(gateway.requests()).isEmpty();
    }

    @Test
    void unknownCategoryIsAFieldError() throws Exception {
        String panel = panel(render(form("no-such", "3")));

        assertThat(tags(panel, "p", "id=\"category-error\"")).hasSize(1);
        assertThat(gateway.requests()).isEmpty();
    }

    @Test
    void unavailableAiIsShownAtTheFormAndKeepsTheValues() throws Exception {
        gateway.enqueue(OPERATION, ClaudeUnavailableException.missingKey());

        MvcResult result = mockMvc.perform(form("sql", "7", "MIXED", "SENIOR"))
                .andExpect(redirectedUrl("/#generate"))
                .andReturn();
        String panel = panel(render(get("/").flashAttrs(result.getFlashMap())));

        assertThat(panel).contains("Usługa AI nie jest skonfigurowana (brak klucza API).");
        assertThat(tags(panel, "option", "value=\"sql\"", "selected")).hasSize(1);
        assertThat(tags(panel, "input", "name=\"count\"", "value=\"7\"")).hasSize(1);
        assertThat(tags(panel, "option", "value=\"SENIOR\"", "selected")).hasSize(1);
        assertThat(db.countQuestions()).isZero();
    }

    @Test
    void invalidAiResponseIsShownAtTheForm() throws Exception {
        gateway.enqueue(OPERATION, new ClaudeResponseInvalidException("questions must not be null"));

        MvcResult result = mockMvc.perform(form("sql", "3")).andExpect(redirectedUrl("/#generate")).andReturn();

        assertThat(panel(render(get("/").flashAttrs(result.getFlashMap()))))
                .contains("Usługa AI zwróciła niepoprawną odpowiedź. Spróbuj ponownie.");
    }

    @Test
    void generationInProgressIsShownAtTheForm() throws Exception {
        Client client = TestClients.newClient();
        AtomicReference<MvcResult> result = new AtomicReference<>();

        inFlightGuard.run(InFlightGuard.key(client.ip(), "generate", "java"), () -> {
            try {
                result.set(mockMvc.perform(form("java", "3").with(client)).andReturn());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
            return null;
        });

        assertThat(result.get().getResponse().getRedirectedUrl()).isEqualTo("/#generate");
        assertThat(panel(render(get("/").flashAttrs(result.get().getFlashMap()))))
                .contains("Ta operacja jest już w toku. Poczekaj na jej zakończenie.");
        assertThat(gateway.requests()).isEmpty();
    }

    @Test
    void rateLimitIsShownAtTheForm() throws Exception {
        Client client = TestClients.newClient();
        for (int i = 1; i <= 3; i++) {
            gateway.enqueue(OPERATION, new GeneratedQuestions(List.of(question("Pytanie %d o SQL i indeksy?".formatted(i)))));
            mockMvc.perform(form("sql", "1").with(client)).andExpect(redirectedUrl("/#generate"));
        }

        // the filter answers before Spring MVC, so its flash message is kept in the session, not in the result
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(form("sql", "1").with(client).session(session).header("Referer", "http://localhost/"))
                .andExpect(redirectedUrl("/#generate"));
        String panel = panel(render(get("/").session(session)));

        assertThat(panel).containsPattern("Zbyt wiele żądań, spróbuj za \\d+ s\\.");
        assertThat(gateway.requests()).hasSize(3);
    }

    private MockHttpServletRequestBuilder form(String category, String count) {
        return form(category, count, "MIXED", "MID");
    }

    private MockHttpServletRequestBuilder form(String category, String count, String difficulty, String seniority) {
        return post("/categories/generate")
                .with(TestClients.newClient())
                .param("category", category)
                .param("count", count)
                .param("difficulty", difficulty)
                .param("seniority", seniority);
    }

    private String render(RequestBuilder request) throws Exception {
        String html = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertNoMissingMessages(html);
        return html;
    }

    /** The generation panel: from {@code <aside ... id="generate">} to its closing tag. */
    private static String panel(String html) {
        int start = html.indexOf("id=\"generate\"");
        assertThat(start).as("generation panel present").isPositive();
        int end = html.indexOf("</aside>", start);
        assertThat(end).as("generation panel closed").isGreaterThan(start);
        return html.substring(start, end);
    }

    private static GeneratedQuestion question(String text) {
        return new GeneratedQuestion(text, Difficulty.MEDIUM, List.of("first point", "second point"), List.of(),
                List.of(), 5);
    }
}
