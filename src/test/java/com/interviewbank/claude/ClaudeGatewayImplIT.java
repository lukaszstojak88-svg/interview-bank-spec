package com.interviewbank.claude;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.interviewbank.claude.exception.ClaudeApiException;
import com.interviewbank.claude.exception.ClaudeResponseInvalidException;
import com.interviewbank.claude.exception.ClaudeUnavailableException;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.service.generation.GeneratedQuestion;
import com.interviewbank.question.service.generation.GeneratedQuestions;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/** {@link ClaudeGatewayImpl} against a WireMock stand-in for the Messages API. */
@ExtendWith(OutputCaptureExtension.class)
class ClaudeGatewayImplIT {

    static final String PROMPT_SECRET = "PROMPT-CONTENT-7f3a";
    static final String RESPONSE_SECRET = "RESPONSE-CONTENT-9c1e";

    static WireMockServer server;
    static ValidatorFactory validatorFactory;
    static Validator validator;

    public record Sample(@NotBlank String name, @Min(1) int count) {
    }

    @BeforeAll
    static void start() {
        server = new WireMockServer(wireMockConfig().dynamicPort());
        server.start();
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void stop() {
        server.stop();
        validatorFactory.close();
    }

    @BeforeEach
    void reset() {
        server.resetAll();
    }

    @Test
    void sendsPromptAndReturnsValidatedRecord() {
        stubText("{\"name\":\"" + RESPONSE_SECRET + "\",\"count\":2}");

        Sample result = gateway().completeJson(request(), Sample.class);

        assertThat(result).isEqualTo(new Sample(RESPONSE_SECRET, 2));
        assertThat(server.getAllServeEvents().getFirst().getRequest().getHeaders().all())
                .as("API key sent in a request header")
                .anySatisfy(header -> assertThat(header.values()).anySatisfy(v -> assertThat(v).contains("test-key")));
        server.verify(1, postRequestedFor(urlEqualTo("/v1/messages"))
                .withRequestBody(matchingJsonPath("$.model", equalTo("claude-test")))
                .withRequestBody(matchingJsonPath("$.max_tokens", equalTo("512")))
                .withRequestBody(matchingJsonPath("$.output_config.effort", equalTo("low")))
                .withRequestBody(matchingJsonPath("$.output_config.format.type", equalTo("json_schema")))
                .withRequestBody(matchingJsonPath("$.output_config.format.schema"))
                .withRequestBody(containing("system rules"))
                .withRequestBody(containing(PROMPT_SECRET)));
    }

    @Test
    void generatedQuestionsUseTheirSchemaAndParseMissingListsAsNull() {
        stubText("{\"questions\":[{\"text\":\"Jak działa Garbage Collector?\",\"difficulty\":\"HARD\","
                + "\"goodAnswerPoints\":[\"generacje\",\"pauzy\"],\"timeMinutes\":5}]}");

        GeneratedQuestions result = gateway().completeJson(request(), GeneratedQuestions.class);

        assertThat(result.questions()).containsExactly(new GeneratedQuestion("Jak działa Garbage Collector?",
                Difficulty.HARD, List.of("generacje", "pauzy"), null, null, 5));
        server.verify(1, postRequestedFor(urlEqualTo("/v1/messages"))
                .withRequestBody(containing("goodAnswerPoints"))
                .withRequestBody(containing("timeMinutes"))
                .withRequestBody(containing("MEDIUM")));
    }

    @Test
    void retriesOnceWithErrorDescriptionThenSucceeds() {
        server.stubFor(post("/v1/messages").inScenario("retry").whenScenarioStateIs(Scenario.STARTED)
                .willReturn(okText("{\"name\":\"\",\"count\":0}")).willSetStateTo("second"));
        server.stubFor(post("/v1/messages").inScenario("retry").whenScenarioStateIs("second")
                .willReturn(okText("{\"name\":\"ok\",\"count\":1}")));

        Sample result = gateway().completeJson(request(), Sample.class);

        assertThat(result).isEqualTo(new Sample("ok", 1));
        server.verify(2, postRequestedFor(urlEqualTo("/v1/messages")));
        server.verify(1, postRequestedFor(urlEqualTo("/v1/messages"))
                .withRequestBody(containing("previous response was rejected")));
    }

    @Test
    void invalidResponseAfterRetryIsResponseInvalid() {
        stubText("{\"name\":\"\",\"count\":0}");

        assertThatThrownBy(() -> gateway().completeJson(request(), Sample.class))
                .isInstanceOf(ClaudeResponseInvalidException.class);
        server.verify(2, postRequestedFor(urlEqualTo("/v1/messages")));
    }

    @Test
    void textThatIsNotJsonIsResponseInvalid() {
        stubText("Sorry, I cannot help with that.");

        assertThatThrownBy(() -> gateway().completeJson(request(), Sample.class))
                .isInstanceOf(ClaudeResponseInvalidException.class);
    }

    @Test
    void serverErrorAndRateLimitAndOverloadAreUnavailable() {
        for (int status : new int[] {500, 429, 529, 503}) {
            server.resetAll();
            server.stubFor(post("/v1/messages").willReturn(aResponse().withStatus(status)
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"type\":\"error\",\"error\":{\"type\":\"api_error\",\"message\":\"x\"}}")));

            assertThatThrownBy(() -> gateway().completeJson(request(), Sample.class))
                    .as("status %d", status)
                    .isInstanceOf(ClaudeUnavailableException.class);
        }
    }

    @Test
    void clientErrorIsApiException() {
        server.stubFor(post("/v1/messages").willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\",\"message\":\"bad\"}}")));

        assertThatThrownBy(() -> gateway().completeJson(request(), Sample.class))
                .isInstanceOf(ClaudeApiException.class);
    }

    @Test
    void timeoutIsUnavailable() {
        server.stubFor(post("/v1/messages").willReturn(okText("{\"name\":\"a\",\"count\":1}").withFixedDelay(3000)));

        assertThatThrownBy(() -> gateway(Duration.ofMillis(500)).completeJson(request(), Sample.class))
                .isInstanceOf(ClaudeUnavailableException.class);
    }

    @Test
    void missingKeyIsUnavailableWithoutCallingTheApi() {
        ClaudeGatewayImpl gateway = new ClaudeGatewayImpl(properties(Duration.ofSeconds(5)), validator, "");

        assertThatThrownBy(() -> gateway.completeJson(request(), Sample.class))
                .isInstanceOf(ClaudeUnavailableException.class)
                .hasMessage("error.ai.missing-key");
        server.verify(0, postRequestedFor(urlEqualTo("/v1/messages")));
    }

    @Test
    void logsNeitherPromptNorResponse(CapturedOutput output) {
        stubText("{\"name\":\"" + RESPONSE_SECRET + "\",\"count\":3}");

        gateway().completeJson(request(), Sample.class);

        assertThat(output.getAll())
                .contains("claude operation=test-op")
                .contains("inputTokens=11")
                .doesNotContain(PROMPT_SECRET)
                .doesNotContain(RESPONSE_SECRET)
                .doesNotContain("test-key");
    }

    private ClaudeGatewayImpl gateway() {
        return gateway(Duration.ofSeconds(5));
    }

    private ClaudeGatewayImpl gateway(Duration timeout) {
        return new ClaudeGatewayImpl(properties(timeout), validator, "test-key");
    }

    private static ClaudeProperties properties(Duration timeout) {
        return new ClaudeProperties("claude-test", 4096, 8192, ClaudeEffort.MEDIUM, ClaudeEffort.LOW, timeout, 0, 1, server.baseUrl());
    }

    private static ClaudeRequest request() {
        return new ClaudeRequest("test-op", "system rules", "user " + PROMPT_SECRET, ClaudeEffort.LOW, 512);
    }

    private void stubText(String text) {
        server.stubFor(post("/v1/messages").willReturn(okText(text)));
    }

    private static com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder okText(String text) {
        String escaped = text.replace("\\", "\\\\").replace("\"", "\\\"");
        String body = """
                {"id":"msg_1","type":"message","role":"assistant","model":"claude-test",
                 "content":[{"type":"text","text":"%s"}],
                 "stop_reason":"end_turn","stop_sequence":null,
                 "usage":{"input_tokens":11,"output_tokens":22}}
                """.formatted(escaped);
        return aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody(body);
    }
}
