package com.interviewbank.question.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewbank.AbstractPostgresIT;
import com.interviewbank.TestClients;
import com.interviewbank.TestClients.Client;
import com.interviewbank.TestDatabase;
import com.interviewbank.claude.StubClaudeGateway;
import com.interviewbank.claude.exception.ClaudeApiException;
import com.interviewbank.claude.exception.ClaudeResponseInvalidException;
import com.interviewbank.claude.exception.ClaudeUnavailableException;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.service.generation.GeneratedQuestion;
import com.interviewbank.question.service.generation.GeneratedQuestions;
import jakarta.servlet.http.Cookie;
import java.net.URI;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** REST endpoint of AI question generation (contracts/rest-api.md "Generowanie", FR-008–FR-012, FR-038). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(StubClaudeGateway.Config.class)
class QuestionGenerationApiIT extends AbstractPostgresIT {

    private static final String OPERATION = "generate-questions";
    private static final String URL = "/api/categories/{slug}/questions/generate";
    private static final String BODY = """
            {"count": %d, "difficulty": "MIXED", "seniority": "MID"%s}""";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    StubClaudeGateway gateway;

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
    void generatesQuestionsAndReturnsTheSummary() throws Exception {
        db.question("java", "Czym jest JVM?").insert();
        gateway.enqueue(OPERATION, response(
                question("Czym jest JVM?", Difficulty.EASY),
                question("Jak działa Garbage Collector?", Difficulty.HARD),
                new GeneratedQuestion("Za krótkie", Difficulty.EASY, List.of(), List.of(), List.of(), 5)));

        generate("java", BODY.formatted(3, ", \"language\": \"PL\""))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.requested").value(3))
                .andExpect(jsonPath("$.added").value(1))
                .andExpect(jsonPath("$.skippedDuplicates").value(1))
                .andExpect(jsonPath("$.rejected").value(1))
                .andExpect(jsonPath("$.questions", hasSize(1)))
                .andExpect(jsonPath("$.questions[0].id").isNumber())
                .andExpect(jsonPath("$.questions[0].category").value("java"))
                .andExpect(jsonPath("$.questions[0].text").value("Jak działa Garbage Collector?"))
                .andExpect(jsonPath("$.questions[0].difficulty").value("HARD"))
                .andExpect(jsonPath("$.questions[0].language").value("PL"))
                .andExpect(jsonPath("$.questions[0].source").value("AI"))
                .andExpect(jsonPath("$.questions[0].active").value(true))
                .andExpect(jsonPath("$.questions[0].goodAnswerPoints", hasSize(2)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"count\": 0, \"difficulty\": \"MIXED\", \"seniority\": \"MID\"}",
            "{\"count\": 21, \"difficulty\": \"MIXED\", \"seniority\": \"MID\"}",
            "{\"difficulty\": \"MIXED\", \"seniority\": \"MID\"}",
            "{\"count\": 5, \"seniority\": \"MID\"}",
            "{\"count\": 5, \"difficulty\": \"MIXED\"}",
            "{\"count\": 5, \"difficulty\": \"EXTREME\", \"seniority\": \"MID\"}",
            "{\"count\": 5, \"difficulty\": \"MIXED\", \"seniority\": \"LEAD\"}",
            "{\"count\": 5, \"difficulty\": \"MIXED\", \"seniority\": \"MID\", \"language\": \"DE\"}"})
    void rejectsInvalidRequests(String body) throws Exception {
        generate("java", body)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(gateway.requests()).isEmpty();
    }

    @Test
    void reportsTheInvalidField() throws Exception {
        generate("java", BODY.formatted(21, ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", hasItem("count")));
    }

    @Test
    void unknownCategoryIsNotFound() throws Exception {
        generate("no-such", BODY.formatted(1, ""))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void withoutLanguageTheRequestLanguageIsUsed() throws Exception {
        gateway.enqueue(OPERATION, response(question("Why is String immutable?", Difficulty.EASY)));
        gateway.enqueue(OPERATION, response(question("Dlaczego String jest niezmienny?", Difficulty.EASY)));

        generate("java", BODY.formatted(1, ""), new Cookie("lang", "en"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.questions[0].language").value("EN"));
        generate("java", BODY.formatted(1, ""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.questions[0].language").value("PL"));
        assertThat(gateway.requests().get(0).system()).contains("English");
        assertThat(gateway.requests().get(1).system()).contains("Polish");
    }

    @Test
    void secondConcurrentRequestForTheSameCategoryFromTheSameClientIsAConflict() throws Exception {
        Client client = TestClients.newClient();
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        gateway.enqueue(OPERATION, (Supplier<Object>) () -> {
            started.countDown();
            await(release);
            return response(question("Jak działa Garbage Collector?", Difficulty.HARD));
        });
        CompletableFuture<Integer> first = CompletableFuture.supplyAsync(() -> statusOf(
                request("java", BODY.formatted(1, "")).with(client)));
        assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();

        try {
            mockMvc.perform(request("java", BODY.formatted(1, "")).with(client))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value("Ta operacja jest już w toku. Poczekaj na jej zakończenie."));
        } finally {
            release.countDown();
        }

        assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo(201);
        assertThat(gateway.requests()).hasSize(1);
    }

    @Test
    void fourthGenerationWithinAMinuteIsRateLimited() throws Exception {
        Client client = TestClients.newClient();
        for (int i = 1; i <= 3; i++) {
            gateway.enqueue(OPERATION, response(question("Pytanie numer %d o Javę?".formatted(i), Difficulty.EASY)));
            mockMvc.perform(request("java", BODY.formatted(1, "")).with(client)).andExpect(status().isCreated());
        }

        mockMvc.perform(request("java", BODY.formatted(1, "")).with(client))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(429));
        assertThat(gateway.requests()).hasSize(3);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/categories/java/questions/generate;x=1",
            "/api/categories/java/questions/gener%61te",
            "/api/categories/j%61va/questions/generate"})
    void limitCannotBeBypassedWithPathParametersOrEncoding(String path) throws Exception {
        Client client = TestClients.newClient();
        for (int i = 1; i <= 3; i++) {
            gateway.enqueue(OPERATION, response(question("Pytanie numer %d o Javę?".formatted(i), Difficulty.EASY)));
            mockMvc.perform(request("java", BODY.formatted(1, "")).with(client)).andExpect(status().isCreated());
        }

        mockMvc.perform(post(URI.create(path)).contentType(MediaType.APPLICATION_JSON).content(BODY.formatted(1, ""))
                        .with(client))
                .andExpect(status().isTooManyRequests());
        assertThat(gateway.requests()).hasSize(3);
    }

    @Test
    void missingApiKeyIsServiceUnavailable() throws Exception {
        gateway.enqueue(OPERATION, ClaudeUnavailableException.missingKey());

        generate("java", BODY.formatted(1, ""))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(
                        "Usługa AI nie jest skonfigurowana (brak klucza API). Pozostałe funkcje działają normalnie."));
        assertThat(db.countQuestions()).isZero();
    }

    @Test
    void invalidAiResponseIsBadGateway() throws Exception {
        gateway.enqueue(OPERATION, new ClaudeResponseInvalidException("questions must not be null"));
        gateway.enqueue(OPERATION, new ClaudeApiException(new IllegalStateException("400")));

        generate("java", BODY.formatted(1, ""))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value("Usługa AI zwróciła niepoprawną odpowiedź. Spróbuj ponownie."));
        generate("java", BODY.formatted(1, ""), new Cookie("lang", "en"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.title").value("AI service error"));
        assertThat(db.countQuestions()).isZero();
    }

    private ResultActions generate(String slug, String body, Cookie... cookies) throws Exception {
        MockHttpServletRequestBuilder request = request(slug, body).with(TestClients.newClient());
        if (cookies.length > 0) {
            request.cookie(cookies);
        }
        return mockMvc.perform(request);
    }

    private static MockHttpServletRequestBuilder request(String slug, String body) {
        return post(URL, slug).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private int statusOf(MockHttpServletRequestBuilder request) {
        try {
            return mockMvc.perform(request).andReturn().getResponse().getStatus();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("not released");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static GeneratedQuestions response(GeneratedQuestion... questions) {
        return new GeneratedQuestions(List.of(questions));
    }

    private static GeneratedQuestion question(String text, Difficulty difficulty) {
        return new GeneratedQuestion(text, difficulty, List.of("first point", "second point"), List.of(), List.of(), 5);
    }
}
