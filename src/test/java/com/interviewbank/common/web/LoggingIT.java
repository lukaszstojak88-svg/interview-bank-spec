package com.interviewbank.common.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewbank.AbstractPostgresIT;
import com.interviewbank.TestClients;
import com.interviewbank.TestDatabase;
import com.interviewbank.claude.StubClaudeGateway;
import com.interviewbank.practice.PointStatus;
import com.interviewbank.practice.service.evaluation.AnswerEvaluation;
import com.interviewbank.practice.service.evaluation.PointAssessment;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** JSON logs with a request id, handled errors logged, and no candidate answers or session addresses (FR-040). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(StubClaudeGateway.Config.class)
@ExtendWith(OutputCaptureExtension.class)
class LoggingIT extends AbstractPostgresIT {

    private static final String SECRET_ANSWER = "Moja-tajna-odpowiedz-7Q3Z";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    StubClaudeGateway claude;

    TestDatabase db;
    long question;
    long setId;

    @BeforeEach
    void setUp() {
        db = new TestDatabase(jdbc);
        db.reset();
        claude.reset();
        question = db.question("java", "Czym jest JVM?").lists("[\"kod bajtowy\"]", "[]", "[]").insert();
        setId = db.insertSet(question);
    }

    @AfterEach
    void tearDown() {
        claude.reset();
        db.reset();
    }

    @Test
    void everyRequestIsOneJsonLineWithRouteStatusAndRequestId(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/questions")).andExpect(status().isOk());

        String line = line(output, "\"route\":\"/questions\"");
        assertThat(line).startsWith("{").contains("\"status\":200", "\"method\":\"GET\"", "\"durationMs\":",
                "\"requestId\":", "\"level\":\"INFO\"");
    }

    @Test
    void practiceLogsKeepAnswersAndSessionAddressesOut(CapturedOutput output) throws Exception {
        String id = JsonPath.read(mockMvc.perform(post("/api/practice/sessions")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"questionSetId\": " + setId + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        claude.enqueue("evaluate-answer", new AnswerEvaluation(
                List.of(new PointAssessment("kod bajtowy", PointStatus.COVERED, null)), List.of(), "Ok.", "Ok."));
        String body = "{\"questionId\": " + question + ", \"answerText\": \"" + SECRET_ANSWER + "\"}";

        mockMvc.perform(post("/api/practice/sessions/{id}/answers", id).with(TestClients.newClient())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        mockMvc.perform(post("/api/practice/sessions/{id}/answers", id).with(TestClients.newClient())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict());

        assertThat(output.getAll()).doesNotContain(SECRET_ANSWER, id);
        assertThat(line(output, "\"reason\":\"error.practice.already-answered\""))
                .contains("\"level\":\"WARN\"", "\"status\":409",
                        "\"route\":\"/api/practice/sessions/{id}/answers\"");
        assertThat(line(output, "practice answer evaluated")).contains("score=100");
    }

    @Test
    void validationErrorsLogFieldNamesWithoutValues(CapturedOutput output) throws Exception {
        String tooLong = "Wartosc-pola-9K2".repeat(300);

        mockMvc.perform(post("/api/practice/sessions/{id}/answers", "00000000-0000-0000-0000-000000000000")
                        .with(TestClients.newClient()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"questionId\": 1, \"answerText\": \"" + tooLong + "\"}"))
                .andExpect(status().isBadRequest());

        assertThat(output.getAll()).doesNotContain("Wartosc-pola-9K2");
        assertThat(line(output, "\"reason\":\"validation [answerText]\"")).contains("\"status\":400");
    }

    private static String line(CapturedOutput output, String fragment) {
        return output.getAll().lines().filter(l -> l.contains(fragment)).findFirst()
                .orElseThrow(() -> new AssertionError("no log line with " + fragment + " in:\n" + output.getAll()));
    }
}
