package com.interviewbank.category.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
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
import jakarta.servlet.http.Cookie;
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

/** REST API of categories (contracts/rest-api.md, FR-002, FR-004). */
@SpringBootTest
@AutoConfigureMockMvc
class CategoryApiIT extends AbstractPostgresIT {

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
    void listsSeededCategoriesWithZeroCounts() throws Exception {
        mockMvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(6)))
                .andExpect(jsonPath("$[0].slug").value("java"))
                .andExpect(jsonPath("$[0].name").value("Java"))
                .andExpect(jsonPath("$[0].description").doesNotExist())
                .andExpect(jsonPath("$[0].questionCount").value(0))
                .andExpect(jsonPath("$[0].byDifficulty.EASY").value(0))
                .andExpect(jsonPath("$[0].byDifficulty.MEDIUM").value(0))
                .andExpect(jsonPath("$[0].byDifficulty.HARD").value(0));
    }

    @Test
    void countsOnlyActiveQuestionsByDifficulty() throws Exception {
        db.question("java", "Pytanie łatwe").difficulty("EASY").insert();
        db.question("java", "Pytanie średnie").difficulty("MEDIUM").insert();
        db.question("java", "Pytanie trudne").difficulty("HARD").insert();
        db.question("java", "Pytanie trudne wycofane").difficulty("HARD").inactive().insert();

        mockMvc.perform(get("/api/categories"))
                .andExpect(jsonPath("$[0].slug").value("java"))
                .andExpect(jsonPath("$[0].questionCount").value(3))
                .andExpect(jsonPath("$[0].byDifficulty.EASY").value(1))
                .andExpect(jsonPath("$[0].byDifficulty.MEDIUM").value(1))
                .andExpect(jsonPath("$[0].byDifficulty.HARD").value(1))
                .andExpect(jsonPath("$[1].questionCount").value(0));
    }

    @Test
    void createsACategory() throws Exception {
        mockMvc.perform(post("/api/categories").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"slug": "kafka", "name": "Kafka", "description": "Kolejki"}"""))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/categories/kafka"))
                .andExpect(jsonPath("$.slug").value("kafka"))
                .andExpect(jsonPath("$.name").value("Kafka"))
                .andExpect(jsonPath("$.description").value("Kolejki"))
                .andExpect(jsonPath("$.questionCount").value(0));

        mockMvc.perform(get("/api/categories"))
                .andExpect(jsonPath("$[*].slug", hasItem("kafka")));
    }

    @Test
    void rejectsADuplicateSlug() throws Exception {
        mockMvc.perform(post("/api/categories").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"slug": "java", "name": "Java 2"}"""))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value("Kategoria o identyfikatorze „java” już istnieje."));
    }

    @ParameterizedTest
    @ValueSource(strings = {"K", "Kafka", "kafka streams", "kafka_streams", "ż-kategoria",
            "a-very-long-slug-that-has-more-than-forty-chars"})
    void rejectsAnInvalidSlug(String slug) throws Exception {
        mockMvc.perform(post("/api/categories").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"slug\": \"" + slug + "\", \"name\": \"Nazwa\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("slug"));
    }

    @Test
    void requiresAName() throws Exception {
        mockMvc.perform(post("/api/categories").contentType(MediaType.APPLICATION_JSON)
                        .cookie(new Cookie("lang", "en"))
                        .content("""
                                {"slug": "kafka", "name": "  "}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].message").value("This field is required"));
    }

    @Test
    void renamesACategoryButKeepsItsSlug() throws Exception {
        mockMvc.perform(put("/api/categories/testing").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"slug": "qa", "name": "Testing", "description": "Unit and integration"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("testing"))
                .andExpect(jsonPath("$.name").value("Testing"))
                .andExpect(jsonPath("$.description").value("Unit and integration"));

        assertThat(jdbc.queryForObject("select name from category where slug = 'testing'", String.class))
                .isEqualTo("Testing");
        assertThat(jdbc.queryForObject("select count(*) from category where slug = 'qa'", Long.class)).isZero();
        jdbc.update("update category set name = 'Testowanie', description = null where slug = 'testing'");
    }

    @Test
    void renamingAMissingCategoryIs404() throws Exception {
        mockMvc.perform(put("/api/categories/nope").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Nope"}"""))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Nie znaleziono kategorii „nope”."));
    }

    @Test
    void deletesAnEmptyCategory() throws Exception {
        db.insertCategory("kafka", "Kafka");

        mockMvc.perform(delete("/api/categories/kafka"))
                .andExpect(status().isNoContent());

        assertThat(jdbc.queryForObject("select count(*) from category where slug = 'kafka'", Long.class)).isZero();
    }

    @Test
    void refusesToDeleteACategoryWithQuestionsEvenWithdrawn() throws Exception {
        db.insertCategory("kafka", "Kafka");
        db.question("kafka", "Czym jest partycja?").inactive().insert();

        mockMvc.perform(delete("/api/categories/kafka").cookie(new Cookie("lang", "en")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail").value(
                        "Category “kafka” still has questions (including withdrawn ones) and cannot be deleted."));
    }

    @Test
    void deletingAMissingCategoryIs404() throws Exception {
        mockMvc.perform(delete("/api/categories/nope"))
                .andExpect(status().isNotFound());
    }
}
