package com.interviewbank.question.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewbank.AbstractPostgresIT;
import com.interviewbank.TestDatabase;
import com.interviewbank.question.service.ContentHasher;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** REST API of the question bank (contracts/rest-api.md, FR-003, FR-005–FR-007, FR-041). */
@SpringBootTest
@AutoConfigureMockMvc
class QuestionApiIT extends AbstractPostgresIT {

    private static final String VALID = """
            {"category": "java", "text": "Czym różni się HashMap od ConcurrentHashMap?", "difficulty": "MEDIUM",
             "goodAnswerPoints": ["bezpieczeństwo wątkowe", "brak null w kluczach"],
             "redFlags": ["uważa HashMap za bezpieczną wątkowo"], "followUps": ["Jak działa computeIfAbsent?"],
             "timeMinutes": 4%s}""";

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
    void createsAManualQuestion() throws Exception {
        create(VALID.formatted(", \"language\": \"EN\""))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("http://localhost/api/questions/")))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.category").value("java"))
                .andExpect(jsonPath("$.language").value("EN"))
                .andExpect(jsonPath("$.difficulty").value("MEDIUM"))
                .andExpect(jsonPath("$.text").value("Czym różni się HashMap od ConcurrentHashMap?"))
                .andExpect(jsonPath("$.goodAnswerPoints", hasSize(2)))
                .andExpect(jsonPath("$.redFlags[0]").value("uważa HashMap za bezpieczną wątkowo"))
                .andExpect(jsonPath("$.followUps[0]").value("Jak działa computeIfAbsent?"))
                .andExpect(jsonPath("$.timeMinutes").value(4))
                .andExpect(jsonPath("$.source").value("MANUAL"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.createdAt").isString());

        assertThat(jdbc.queryForObject("select source from question", String.class)).isEqualTo("MANUAL");
    }

    @Test
    void languageDefaultsToPolishWithoutCookie() throws Exception {
        create(VALID.formatted("")).andExpect(status().isCreated()).andExpect(jsonPath("$.language").value("PL"));
    }

    @Test
    void languageDefaultsToTheLangCookie() throws Exception {
        mockMvc.perform(post("/api/questions").contentType(MediaType.APPLICATION_JSON)
                        .cookie(new Cookie("lang", "en")).content(VALID.formatted("")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.language").value("EN"));
    }

    @Test
    void redFlagsAndFollowUpsAreOptional() throws Exception {
        create("""
                {"category": "java", "text": "Czym jest JIT w JVM?", "difficulty": "EASY",
                 "goodAnswerPoints": ["kompilacja w locie"], "timeMinutes": 3}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.redFlags", hasSize(0)))
                .andExpect(jsonPath("$.followUps", hasSize(0)));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "\"timeMinutes\": null", "\"timeMinutes\": 0", "\"timeMinutes\": 61"})
    void timeMinutesIsRequiredBetween1And60(String timeMinutes) throws Exception {
        create("""
                {"category": "java", "text": "Czym jest JIT w JVM?", "difficulty": "EASY",
                 "goodAnswerPoints": ["kompilacja w locie"], %s}""".formatted(timeMinutes))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("timeMinutes"));
    }

    @Test
    void validatesRequiredFields() throws Exception {
        create("""
                {"category": "", "text": "Krótkie", "goodAnswerPoints": [], "timeMinutes": 5}""")
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[*].field",
                        containsInAnyOrder("category", "text", "difficulty", "goodAnswerPoints")));
    }

    @Test
    void rejectsBlankListItems() throws Exception {
        create("""
                {"category": "java", "text": "Czym jest JIT w JVM?", "difficulty": "EASY",
                 "goodAnswerPoints": ["  "], "timeMinutes": 3}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value(startsWith("goodAnswerPoints")));
    }

    @Test
    void textLengthIsCheckedAfterTrimming() throws Exception {
        create("""
                {"category": "java", "text": "          ab          ", "difficulty": "EASY",
                 "goodAnswerPoints": ["punkt"], "timeMinutes": 3}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("text"));
        assertThat(db.countQuestions()).isZero();
    }

    @Test
    void unknownCategoryIs404() throws Exception {
        create(VALID.formatted("").replace("\"java\"", "\"nope\""))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsADuplicateAfterNormalization() throws Exception {
        db.question("java", "czym różni się hashmap od   concurrenthashmap").insert();

        mockMvc.perform(post("/api/questions").contentType(MediaType.APPLICATION_JSON)
                        .cookie(new Cookie("lang", "en")).content(VALID.formatted("")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value("The same question already exists in this category."));
    }

    @Test
    void listsActiveQuestionsWithFiltersAndPaging() throws Exception {
        db.question("java", "Jak działa Garbage Collector?").difficulty("HARD").insert();
        db.question("java", "How does the garbage collector work?").difficulty("HARD").language("EN").insert();
        db.question("java", "Czym jest klasa?").difficulty("EASY").insert();
        db.question("spring", "Jak działa proxy w Springu?").difficulty("HARD").insert();
        db.question("spring", "Pytanie wycofane o Springa").inactive().insert();

        mockMvc.perform(get("/api/questions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(4)))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(1));

        mockMvc.perform(get("/api/questions").param("category", "java").param("difficulty", "HARD")
                        .param("q", "garbage").param("language", "EN"))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].text").value("How does the garbage collector work?"));

        mockMvc.perform(get("/api/questions").param("includeInactive", "true").param("category", "spring"))
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[*].active", hasItem(false)));

        mockMvc.perform(get("/api/questions").param("size", "3").param("page", "1"))
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(3))
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @ParameterizedTest
    @ValueSource(strings = {"size=101", "size=0", "page=-1", "difficulty=VERY_HARD", "language=DE"})
    void rejectsInvalidListParameters(String parameter) throws Exception {
        mockMvc.perform(get("/api/questions?" + parameter))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getsOneQuestion() throws Exception {
        long id = db.question("java", "Czym jest JVM?").source("AI").inactive().insert();

        mockMvc.perform(get("/api/questions/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.source").value("AI"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.language").value("PL"))
                .andExpect(jsonPath("$.goodAnswerPoints[0]").value("point one"));
    }

    @Test
    void missingQuestionIs404InTheRequestLanguage() throws Exception {
        mockMvc.perform(get("/api/questions/{id}", 999_999).cookie(new Cookie("lang", "en")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Not found"))
                .andExpect(jsonPath("$.detail").value("Question 999999 does not exist."));
    }

    @Test
    void updatesEditableFieldsAndKeepsCategory() throws Exception {
        long id = db.question("java", "Czym jest JVM?").insert();

        update(id, """
                {"category": "spring", "text": "Czym jest JVM i co robi?", "difficulty": "HARD",
                 "goodAnswerPoints": ["wykonuje bajtkod"], "redFlags": [], "followUps": ["A JIT?"],
                 "timeMinutes": 7, "language": "EN"}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.category").value("java"))
                .andExpect(jsonPath("$.text").value("Czym jest JVM i co robi?"))
                .andExpect(jsonPath("$.difficulty").value("HARD"))
                .andExpect(jsonPath("$.timeMinutes").value(7))
                .andExpect(jsonPath("$.language").value("EN"))
                .andExpect(jsonPath("$.updatedAt").isString());

        Map<String, Object> row = jdbc.queryForMap("select content_hash, updated_at from question where id = ?", id);
        assertThat(row.get("updated_at")).isNotNull();
        assertThat(row.get("content_hash")).isEqualTo(new ContentHasher()
                .hash("Czym jest JVM i co robi?"));
    }

    @Test
    void updateWithoutLanguageKeepsTheCurrentOne() throws Exception {
        long id = db.question("java", "How does the JIT work?").language("EN").insert();

        update(id, """
                {"text": "How does the JIT compiler work?", "difficulty": "HARD",
                 "goodAnswerPoints": ["hot spots"], "timeMinutes": 5}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("EN"));
    }

    @Test
    void updateKeepingTheSameTextIsNotADuplicate() throws Exception {
        long id = db.question("java", "Czym jest JVM?").insert();

        update(id, """
                {"text": "Czym jest JVM?", "difficulty": "EASY", "goodAnswerPoints": ["bajtkod"], "timeMinutes": 2}""")
                .andExpect(status().isOk());
    }

    @Test
    void updateIsValidatedLikeCreate() throws Exception {
        long id = db.question("java", "Czym jest JVM?").insert();

        update(id, """
                {"text": "Krótkie", "difficulty": "EASY", "goodAnswerPoints": []}""")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder("text", "goodAnswerPoints", "timeMinutes")));
    }

    @Test
    void updateToADuplicateIs409() throws Exception {
        db.question("java", "Czym jest JDK?").insert();
        long id = db.question("java", "Czym jest JVM?").insert();

        update(id, """
                {"text": "czym jest jdk", "difficulty": "EASY", "goodAnswerPoints": ["narzędzia"], "timeMinutes": 2}""")
                .andExpect(status().isConflict());
    }

    @Test
    void updatingAMissingQuestionIs404() throws Exception {
        update(999_999, """
                {"text": "Czym jest JVM?", "difficulty": "EASY", "goodAnswerPoints": ["bajtkod"], "timeMinutes": 2}""")
                .andExpect(status().isNotFound());
    }

    @Test
    void withdrawsAndRestoresAQuestion() throws Exception {
        long id = db.question("java", "Czym jest JVM?").insert();

        mockMvc.perform(delete("/api/questions/{id}", id)).andExpect(status().isNoContent());
        assertThat(active(id)).isFalse();
        mockMvc.perform(get("/api/questions")).andExpect(jsonPath("$.content", hasSize(0)));

        mockMvc.perform(post("/api/questions/{id}/restore", id)).andExpect(status().isNoContent());
        assertThat(active(id)).isTrue();
    }

    @Test
    void withdrawingOrRestoringAMissingQuestionIs404() throws Exception {
        mockMvc.perform(delete("/api/questions/{id}", 999_999)).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/questions/{id}/restore", 999_999)).andExpect(status().isNotFound());
    }

    private ResultActions create(String json) throws Exception {
        return mockMvc.perform(post("/api/questions").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions update(long id, String json) throws Exception {
        return mockMvc.perform(put("/api/questions/{id}", id).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private boolean active(long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("select active from question where id = ?", Boolean.class, id));
    }
}
