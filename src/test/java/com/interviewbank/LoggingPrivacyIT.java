package com.interviewbank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewbank.claude.StubClaudeGateway;
import com.interviewbank.practice.PointStatus;
import com.interviewbank.practice.service.evaluation.AnswerEvaluation;
import com.interviewbank.practice.service.evaluation.PointAssessment;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.service.generation.GeneratedQuestion;
import com.interviewbank.question.service.generation.GeneratedQuestions;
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

/**
 * A full generation and evaluation flow on the stubbed AI, with debug logs on, writes no candidate answer, no AI
 * response content and no API key to the logs (FR-036, FR-040).
 */
@SpringBootTest(properties = {
        "ANTHROPIC_API_KEY=" + LoggingPrivacyIT.API_KEY,
        "logging.level.com.interviewbank=DEBUG"})
@AutoConfigureMockMvc
@Import(StubClaudeGateway.Config.class)
@ExtendWith(OutputCaptureExtension.class)
class LoggingPrivacyIT extends AbstractPostgresIT {

    static final String API_KEY = "sk-ant-test-Klucz-5Rm8";
    private static final String CANDIDATE_ANSWER = "Odpowiedz-kandydata-4Hq1";
    private static final String AI_QUESTION = "Czym rozni sie AI-pytanie-8Vx2 od zwyklego pytania?";
    private static final String AI_POINT = "AI-punkt-3Lk9";
    private static final String AI_COMMENT = "AI-komentarz-6Tb4";
    private static final String AI_SUMMARY = "AI-podsumowanie-2Wc7";
    private static final String AI_TIP = "AI-wskazowka-9Pd5";
    private static final String AI_RED_FLAG = "AI-czerwona-flaga-1Ns3";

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
    void generationAndEvaluationLeaveNoAnswersAiContentOrKeyInTheLogs(CapturedOutput output) throws Exception {
        claude.enqueue("generate-questions", new GeneratedQuestions(List.of(new GeneratedQuestion(AI_QUESTION,
                Difficulty.MEDIUM, List.of(AI_POINT, "drugi punkt"), List.of(AI_RED_FLAG), List.of(), 5))));
        mockMvc.perform(post("/api/categories/{slug}/questions/generate", "java").with(TestClients.newClient())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"count\": 1, \"difficulty\": \"MIXED\", \"seniority\": \"MID\"}"))
                .andExpect(status().is2xxSuccessful());
        long question = jdbc.queryForObject("select id from question where text = ?", Long.class, AI_QUESTION);
        String session = startSession(db.insertSet(question, db.question("sql", "Czym jest indeks?").insert()));

        // an evaluation the validator rejects (wrong number of points), then the same answer evaluated
        AnswerEvaluation rejected = new AnswerEvaluation(List.of(), List.of(AI_RED_FLAG), AI_SUMMARY, AI_TIP);
        claude.enqueue("evaluate-answer", rejected);
        mockMvc.perform(post("/practice/{id}/q/1", session).with(TestClients.newClient())
                .param("answerText", CANDIDATE_ANSWER));
        claude.enqueue("evaluate-answer", new AnswerEvaluation(List.of(
                        new PointAssessment(AI_POINT, PointStatus.COVERED, AI_COMMENT),
                        new PointAssessment("drugi punkt", PointStatus.MISSING, AI_COMMENT)),
                List.of(AI_RED_FLAG), AI_SUMMARY, AI_TIP));
        mockMvc.perform(post("/practice/{id}/q/1", session).with(TestClients.newClient())
                .param("answerText", CANDIDATE_ANSWER));
        String feedback = mockMvc.perform(get("/practice/{id}/q/1/feedback", session)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        mockMvc.perform(post("/practice/{id}/q/2/skip", session));
        mockMvc.perform(get("/practice/{id}/summary", session)).andExpect(status().isOk());

        assertThat(feedback).as("the flow really evaluated the answer").contains(AI_SUMMARY);
        assertThat(output.getAll())
                .as("the flow was logged").contains("generated questions", "answer evaluation rejected",
                        "practice answer evaluated")
                .doesNotContain(CANDIDATE_ANSWER, API_KEY, "AI-pytanie-8Vx2", AI_POINT, AI_COMMENT, AI_SUMMARY,
                        AI_TIP, AI_RED_FLAG);
    }

    private String startSession(long setId) throws Exception {
        String location = mockMvc.perform(post("/practice").param("questionSetId", String.valueOf(setId)))
                .andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        return location.substring("/practice/".length(), location.indexOf("/q/"));
    }
}
