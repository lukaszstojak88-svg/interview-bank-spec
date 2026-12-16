package com.interviewbank.draw.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewbank.AbstractPostgresIT;
import com.interviewbank.TestDatabase;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Export of a set as Markdown and JSON over REST and MVC (FR-022, FR-006a, contracts/rest-api.md). */
@SpringBootTest
@AutoConfigureMockMvc
class ExportIT extends AbstractPostgresIT {

    private static final Cookie ENGLISH = new Cookie("lang", "en");
    private static final String MARKDOWN = "text/markdown;charset=UTF-8";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    TestDatabase db;

    long first;
    long second;
    long setId;

    @BeforeEach
    void setUp() {
        db = new TestDatabase(jdbc);
        db.reset();
        first = db.question("java", "Czym jest JVM?").difficulty("EASY").timeMinutes(4)
                .lists("[\"kod bajtowy\"]", "[\"myli JVM z JDK\"]", "[\"Czym jest JIT?\"]").insert();
        second = db.question("testing", "Czym jest mock?").difficulty("HARD").timeMinutes(5)
                .lists("[\"zastępuje zależność\"]", "[]", "[]").insert();
        setId = db.insertSet(first, second);
    }

    @AfterEach
    void tearDown() {
        db.reset();
    }

    @Test
    void restExportsMarkdownAsAnAttachment() throws Exception {
        String markdown = download(get("/api/question-sets/{id}/export", setId).param("format", "md"),
                MARKDOWN, "question-set-" + setId + ".md");

        assertThat(markdown).startsWith("# Zestaw #" + setId + "\n");
        assertThat(markdown).contains("## 1. Czym jest JVM?", "- Kategoria: Java", "- Trudność: Łatwe",
                "- Czas: 4 min", "### Dobra odpowiedź zawiera", "- kod bajtowy", "### Red flagi", "- myli JVM z JDK",
                "### Pytania pogłębiające", "- Czym jest JIT?", "## 2. Czym jest mock?", "- Kategoria: Testowanie",
                "- Trudność: Trudne");
    }

    @Test
    void markdownHeadingsFollowTheRequestLanguage() throws Exception {
        String markdown = download(get("/api/question-sets/{id}/export", setId).param("format", "md")
                .cookie(ENGLISH), MARKDOWN, "question-set-" + setId + ".md");

        assertThat(markdown).startsWith("# Set #" + setId + "\n");
        assertThat(markdown).contains("## 1. Czym jest JVM?", "- Category: Java", "- Difficulty: Easy",
                "### A good answer includes", "### Red flags", "### Follow-up questions", "- none");
    }

    @Test
    void restExportsJsonWithKeysThatDoNotDependOnTheLanguage() throws Exception {
        for (Cookie language : new Cookie[] {new Cookie("lang", "pl"), ENGLISH}) {
            exportJson(get("/api/question-sets/{id}/export", setId).param("format", "json").cookie(language));
        }
    }

    @Test
    void pagesExportBothFormats() throws Exception {
        String markdown = download(get("/sets/{id}/export.md", setId), MARKDOWN, "question-set-" + setId + ".md");
        assertThat(markdown).contains("## 2. Czym jest mock?", "- zastępuje zależność");

        exportJson(get("/sets/{id}/export.json", setId).cookie(ENGLISH));
    }

    @Test
    void exportShowsTheCurrentContentOfAnEditedQuestion() throws Exception {
        jdbc.update("update question set text = 'Czym jest maszyna wirtualna Javy?' where id = ?", first);
        jdbc.update("update category set name = 'Java SE' where slug = 'java'");

        String markdown = download(get("/sets/{id}/export.md", setId), MARKDOWN, "question-set-" + setId + ".md");

        assertThat(markdown).contains("## 1. Czym jest maszyna wirtualna Javy?", "- Kategoria: Java SE")
                .doesNotContain("Czym jest JVM?");
        mockMvc.perform(get("/api/question-sets/{id}/export", setId).param("format", "json"))
                .andExpect(jsonPath("$.questions[0].text").value("Czym jest maszyna wirtualna Javy?"))
                .andExpect(jsonPath("$.questions[0].categoryName").value("Java SE"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"pdf", "MARKDOWN", ""})
    void unknownFormatIsABadRequest(String format) throws Exception {
        mockMvc.perform(get("/api/question-sets/{id}/export", setId).param("format", format))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void missingFormatIsABadRequest() throws Exception {
        mockMvc.perform(get("/api/question-sets/{id}/export", setId))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void formatIsCaseInsensitive() throws Exception {
        mockMvc.perform(get("/api/question-sets/{id}/export", setId).param("format", "JSON"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }

    @Test
    void unknownSetIsNotFound() throws Exception {
        long missing = setId + 1000;
        mockMvc.perform(get("/api/question-sets/{id}/export", missing).param("format", "md"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mockMvc.perform(get("/sets/{id}/export.md", missing)).andExpect(status().isNotFound());
        mockMvc.perform(get("/sets/{id}/export.json", missing)).andExpect(status().isNotFound());
    }

    private void exportJson(MockHttpServletRequestBuilder request) throws Exception {
        download(request, MediaType.APPLICATION_JSON_VALUE, "question-set-" + setId + ".json");
        mockMvc.perform(request)
                .andExpect(jsonPath("$.id").value(setId))
                .andExpect(jsonPath("$.language").value("PL"))
                .andExpect(jsonPath("$.seed").value(1))
                .andExpect(jsonPath("$.createdAt").isString())
                .andExpect(jsonPath("$.totalMinutes").value(9))
                .andExpect(jsonPath("$.questions.length()").value(2))
                .andExpect(jsonPath("$.questions[0].position").value(1))
                .andExpect(jsonPath("$.questions[0].id").value(first))
                .andExpect(jsonPath("$.questions[0].category").value("java"))
                .andExpect(jsonPath("$.questions[0].categoryName").value("Java"))
                .andExpect(jsonPath("$.questions[0].difficulty").value("EASY"))
                .andExpect(jsonPath("$.questions[0].timeMinutes").value(4))
                .andExpect(jsonPath("$.questions[0].text").value("Czym jest JVM?"))
                .andExpect(jsonPath("$.questions[0].goodAnswerPoints[0]").value("kod bajtowy"))
                .andExpect(jsonPath("$.questions[0].redFlags[0]").value("myli JVM z JDK"))
                .andExpect(jsonPath("$.questions[0].followUps[0]").value("Czym jest JIT?"))
                .andExpect(jsonPath("$.questions[1].id").value(second))
                .andExpect(jsonPath("$.questions[1].difficulty").value("HARD"))
                .andExpect(jsonPath("$.questions[1].redFlags.length()").value(0))
                .andExpect(jsonPath("$.questions[1].followUps.length()").value(0));
    }

    private String download(MockHttpServletRequestBuilder request, String contentType, String filename)
            throws Exception {
        ResultActions result = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(content().contentType(contentType))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"" + filename + "\""));
        return result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}
