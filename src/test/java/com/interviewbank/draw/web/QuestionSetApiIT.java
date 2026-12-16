package com.interviewbank.draw.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewbank.AbstractPostgresIT;
import com.interviewbank.TestDatabase;
import com.interviewbank.claude.StubClaudeGateway;
import com.interviewbank.claude.exception.ClaudeUnavailableException;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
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

/** REST API of question sets (contracts/rest-api.md "Losowanie", FR-006a, FR-014–FR-021, SC-006). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(StubClaudeGateway.Config.class)
class QuestionSetApiIT extends AbstractPostgresIT {

    private static final String UPDATE = """
            {"text": "%s", "difficulty": "MEDIUM", "goodAnswerPoints": ["punkt"], "timeMinutes": 5,
             "language": "%s"}""";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    StubClaudeGateway claude;

    TestDatabase db;

    @BeforeEach
    void setUp() {
        db = new TestDatabase(jdbc);
        db.reset();
        claude.reset();
    }

    @AfterEach
    void tearDown() {
        claude.reset();
        db.reset();
    }

    @Test
    void drawsAndSavesASet() throws Exception {
        long question = db.question("java", "Czym jest JVM?").difficulty("EASY").timeMinutes(3).insert();
        db.question("java", "Czym jest JIT?").difficulty("EASY").insert();

        draw("""
                {"totalCount": 2, "categories": ["java"], "difficultyDistribution": {"EASY": 2},
                 "excludeQuestionIds": [], "excludePreviouslyUsed": false, "seed": 42, "language": "PL"}""")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("http://localhost/api/question-sets/")))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.createdAt").isString())
                .andExpect(jsonPath("$.language").value("PL"))
                .andExpect(jsonPath("$.seed").value(42))
                .andExpect(jsonPath("$.requestedCount").value(2))
                .andExpect(jsonPath("$.actualCount").value(2))
                .andExpect(jsonPath("$.warnings", hasSize(0)))
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.items[0].position").value(1))
                .andExpect(jsonPath("$.items[1].position").value(2))
                .andExpect(jsonPath("$.items[?(@.question.id == " + question + ")].question.timeMinutes").value(3))
                .andExpect(jsonPath("$.items[0].question.goodAnswerPoints").isArray());
    }

    @Test
    void shorterSetComesWithWarnings() throws Exception {
        db.question("java", "Czym jest JVM?").insert();

        draw("{\"totalCount\": 3, \"seed\": 1}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.actualCount").value(1))
                .andExpect(jsonPath("$.warnings[0]")
                        .value("Zestaw jest krótszy: 1 z 3 pytań, bo bank ma za mało pasujących pytań."));
    }

    @Test
    void languageDefaultsToTheRequestLanguageAndWarningsFollowIt() throws Exception {
        db.question("java", "Czym jest JVM?").insert();
        long english = db.question("java", "What is the JVM?").language("EN").insert();

        mockMvc.perform(json(post("/api/question-sets/draw")).cookie(new Cookie("lang", "en"))
                        .content("{\"totalCount\": 2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.language").value("EN"))
                .andExpect(jsonPath("$.items[0].question.id").value(english))
                .andExpect(jsonPath("$.warnings[0]").value(
                        "The set is shorter: 1 of 2 questions, because the bank has too few matching questions."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"totalCount\": 0}", "{\"totalCount\": 51}"})
    void totalCountIsRequiredBetween1And50(String body) throws Exception {
        draw(body)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[0].field").value("totalCount"));
    }

    @Test
    void distributionMustAddUpToTotalCount() throws Exception {
        draw("{\"totalCount\": 5, \"difficultyDistribution\": {\"EASY\": 2, \"HARD\": 2}}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("difficultyDistribution"))
                .andExpect(jsonPath("$.errors[0].message")
                        .value("Suma rozkładu trudności musi być równa liczbie pytań."));
    }

    @Test
    void distributionValuesCannotBeNegative() throws Exception {
        draw("{\"totalCount\": 1, \"difficultyDistribution\": {\"EASY\": 2, \"HARD\": -1}}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("difficultyDistribution"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"totalCount\": 1, \"categories\": [\"java\", null]}",
            "{\"totalCount\": 1, \"excludeQuestionIds\": [null]}"})
    void nullListElementsAreValidationErrors(String body) throws Exception {
        draw(body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors").isArray());
    }

    @Test
    void missingDistributionValueIsAFieldError() throws Exception {
        draw("{\"totalCount\": 1, \"difficultyDistribution\": {\"EASY\": null, \"HARD\": 1}}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("difficultyDistribution"))
                .andExpect(jsonPath("$.errors[0].message")
                        .value("Każda liczba w rozkładzie trudności musi być podana i nie może być ujemna."));
    }

    @Test
    void createdAtIsTheSameInTheDrawAndInALaterRead() throws Exception {
        db.question("java", "Czym jest JVM?").insert();
        String body = draw("{\"totalCount\": 1}").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String createdAt = JsonPath.read(body, "$.createdAt");
        Number id = JsonPath.read(body, "$.id");

        mockMvc.perform(get("/api/question-sets/{id}", id.longValue()))
                .andExpect(jsonPath("$.createdAt").value(createdAt));
    }

    @Test
    void emptyBankIsUnprocessable() throws Exception {
        draw("{\"totalCount\": 3}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.detail").value(
                        "Bank nie zawiera pytań spełniających warunki losowania. Dodaj lub wygeneruj pytania."));
    }

    @Test
    void unknownCategoryIsNotFound() throws Exception {
        db.question("java", "Czym jest JVM?").insert();

        draw("{\"totalCount\": 1, \"categories\": [\"cobol\"]}").andExpect(status().isNotFound());
    }

    @Test
    void getsASavedSetWithoutWarnings() throws Exception {
        long question = db.question("java", "Czym jest JVM?").insert();
        long setId = db.insertSet(question);

        mockMvc.perform(get("/api/question-sets/{id}", setId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(setId))
                .andExpect(jsonPath("$.items[0].question.text").value("Czym jest JVM?"))
                .andExpect(jsonPath("$.warnings").doesNotExist());
        mockMvc.perform(get("/api/question-sets/{id}", setId + 1000)).andExpect(status().isNotFound());
    }

    @Test
    void replacesAQuestion() throws Exception {
        long inSet = db.question("java", "Czym jest JVM?").insert();
        long replacement = db.question("java", "Czym jest JIT?").insert();
        long setId = db.insertSet(inSet);

        mockMvc.perform(post("/api/question-sets/{id}/items/{questionId}/replace", setId, inSet))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].position").value(1))
                .andExpect(jsonPath("$.items[0].question.id").value(replacement));
    }

    @Test
    void noReplacementIsUnprocessable() throws Exception {
        long inSet = db.question("java", "Czym jest JVM?").insert();
        long setId = db.insertSet(inSet);

        mockMvc.perform(post("/api/question-sets/{id}/items/{questionId}/replace", setId, inSet))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(
                        "Brak innego pytania z tej samej kategorii, o tej samej trudności i w tym samym języku."));
    }

    @Test
    void languageOfAQuestionInASetCannotChange() throws Exception {
        long inSet = db.question("java", "Czym jest JVM?").insert();
        long outside = db.question("java", "Czym jest JIT?").insert();
        db.insertSet(inSet);

        update(inSet, "Czym jest JVM?", "EN")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail")
                        .value("Nie można zmienić języka pytania, które należy do zapisanego zestawu."));
        update(inSet, "Czym jest maszyna wirtualna Javy?", "PL").andExpect(status().isOk());
        update(outside, "What is JIT?", "EN").andExpect(status().isOk()).andExpect(jsonPath("$.language").value("EN"));
    }

    @Test
    void drawWorksWhenTheAiIsUnavailable() throws Exception {
        db.question("java", "Czym jest JVM?").insert();
        claude.enqueue("generate", ClaudeUnavailableException.missingKey());

        draw("{\"totalCount\": 1}").andExpect(status().isCreated());
        assertThat(claude.requests()).isEmpty();
    }

    private ResultActions draw(String body) throws Exception {
        return mockMvc.perform(json(post("/api/question-sets/draw")).content(body));
    }

    private ResultActions update(long id, String text, String language) throws Exception {
        return mockMvc.perform(json(put("/api/questions/{id}", id)).content(UPDATE.formatted(text, language)));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request) {
        return request.contentType(MediaType.APPLICATION_JSON);
    }
}
