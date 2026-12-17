package com.interviewbank;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.interviewbank.claude.StubClaudeGateway;
import com.interviewbank.claude.exception.ClaudeUnavailableException;
import com.interviewbank.practice.PointStatus;
import com.interviewbank.practice.service.evaluation.AnswerEvaluation;
import com.interviewbank.practice.service.evaluation.PointAssessment;
import jakarta.servlet.http.Cookie;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Every HTML screen of the application, with the data it needs: mockups 01–06, screens without a mockup, forms
 * with validation errors and error pages. For tests that check all pages at once; the test class imports
 * {@link StubClaudeGateway.Config} and {@link FailingController}.
 */
public final class AllScreens {

    private final MockMvc mockMvc;
    private final TestDatabase db;
    private final StubClaudeGateway claude;
    private long questionId;
    private long setId;
    private String session;

    public AllScreens(MockMvc mockMvc, JdbcTemplate jdbc, StubClaudeGateway claude) {
        this.mockMvc = mockMvc;
        this.db = new TestDatabase(jdbc);
        this.claude = claude;
    }

    /** Fresh data: two questions, a set of them and a practice session with one evaluated answer. */
    public void prepare() throws Exception {
        db.reset();
        claude.reset();
        questionId = db.question("java", "Czym jest JVM?").lists("[\"kod bajtowy\"]", "[\"myli JVM z JDK\"]", "[]")
                .insert();
        long second = db.question("sql", "Czym jest indeks?").insert();
        setId = db.insertSet(questionId, second);

        String location = mockMvc.perform(post("/practice").param("questionSetId", String.valueOf(setId)))
                .andReturn().getResponse().getRedirectedUrl();
        session = location.substring("/practice/".length(), location.indexOf("/q/"));
        claude.enqueue("evaluate-answer", new AnswerEvaluation(
                List.of(new PointAssessment("kod bajtowy", PointStatus.COVERED, "OK")),
                List.of("myli JVM z JDK"), "Dobrze.", "Dalej."));
        mockMvc.perform(post("/practice/{id}/q/1", session).with(TestClients.newClient())
                .param("answerText", "JVM uruchamia kod bajtowy."));
    }

    public void cleanUp() {
        claude.reset();
        db.reset();
    }

    /** Requests for every screen, by a readable name. */
    public Map<String, MockHttpServletRequestBuilder> pages() {
        Map<String, MockHttpServletRequestBuilder> pages = new LinkedHashMap<>();
        // 01 categories and AI generation panel
        pages.put("categories", get("/"));
        pages.put("category new", get("/categories/new"));
        pages.put("category new with errors", post("/categories").param("name", "").param("slug", ""));
        pages.put("category edit", get("/categories/{slug}/edit", "java"));
        // 02 question bank
        pages.put("questions", get("/questions"));
        pages.put("questions filtered empty", get("/questions").param("language", "EN").param("q", "nothing"));
        pages.put("question new", get("/questions/new"));
        pages.put("question new with errors", post("/questions").param("text", ""));
        pages.put("question edit", get("/questions/{id}/edit", questionId));
        // 03 draw, sets and print view
        pages.put("draw", get("/draw"));
        pages.put("draw with errors", post("/draw").param("totalCount", "0"));
        pages.put("sets", get("/sets"));
        pages.put("set detail", get("/sets/{id}", setId));
        // 04–06 practice
        pages.put("practice start", get("/practice"));
        pages.put("practice question", get("/practice/{id}/q/2", session));
        pages.put("practice feedback", get("/practice/{id}/q/1/feedback", session));
        pages.put("practice summary", get("/practice/{id}/summary", session));
        // error pages
        pages.put("404 unknown question", get("/questions/{id}/edit", Long.MAX_VALUE));
        pages.put("session expired", get("/practice/{id}/q/1", UUID.randomUUID()));
        pages.put("500 AI unavailable", get(FailingController.PATH));
        return pages;
    }

    /** The page in the given UI language; fails when the request ends without an HTML page (e.g. a redirect). */
    public String render(String name, MockHttpServletRequestBuilder request, String lang) throws Exception {
        MockHttpServletResponse response = mockMvc.perform(request.cookie(new Cookie("lang", lang)))
                .andReturn().getResponse();
        String html = response.getContentAsString(StandardCharsets.UTF_8);
        if (!html.contains("<html")) {
            throw new AssertionError("%s rendered no page: status %d, redirect %s"
                    .formatted(name, response.getStatus(), response.getRedirectedUrl()));
        }
        return html;
    }

    /** Ends a page request with an AI outage, rendered by the MVC error handler as {@code error/500}. */
    @Controller
    @TestComponent
    public static class FailingController {

        static final String PATH = "/test/ai-unavailable";

        @GetMapping(PATH)
        String fail() {
            throw new ClaudeUnavailableException("error.ai.unavailable", new IOException("timeout"));
        }
    }
}
