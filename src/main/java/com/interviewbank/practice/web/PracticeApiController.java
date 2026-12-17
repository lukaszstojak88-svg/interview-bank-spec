package com.interviewbank.practice.web;

import com.interviewbank.common.ratelimit.ClientIpResolver;
import com.interviewbank.practice.service.PracticeService;
import com.interviewbank.practice.web.dto.AnswerResultResponse;
import com.interviewbank.practice.web.dto.SessionStateResponse;
import com.interviewbank.practice.web.dto.SessionSummaryResponse;
import com.interviewbank.practice.web.dto.SkipRequest;
import com.interviewbank.practice.web.dto.StartSessionRequest;
import com.interviewbank.practice.web.dto.SubmitAnswerRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Practice sessions over REST (api.md §7, contracts/rest-api.md). {@code {id}} is the session's UUID; an unknown,
 * expired or malformed id is the same 404 (FR-024b). There is deliberately no endpoint that lists sessions
 * (FR-024a). Answers are limited per IP by {@code RateLimitFilter}; skipping is not limited.
 */
@RestController
@RequestMapping("/api/practice/sessions")
@Tag(name = "Practice", description = "Practice sessions with AI evaluation and a score computed in code")
public class PracticeApiController {

    private final PracticeService practice;
    private final ClientIpResolver clientIp;

    public PracticeApiController(PracticeService practice, ClientIpResolver clientIp) {
        this.practice = practice;
        this.clientIp = clientIp;
    }

    @PostMapping
    @Operation(summary = "Start a new session on a saved set (questionSetId) or on a set drawn now (draw)")
    @ApiResponse(responseCode = "201", description = "A new session; its id is a UUID")
    @ApiResponse(responseCode = "400", description = "Neither or both of questionSetId and draw, or invalid draw")
    @ApiResponse(responseCode = "404", description = "No such set or category")
    @ApiResponse(responseCode = "422", description = "The draw found no question")
    public ResponseEntity<SessionStateResponse> start(@Valid @RequestBody StartSessionRequest request) {
        SessionStateResponse session = practice.start(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(session.id()).toUri();
        return ResponseEntity.created(location).body(session);
    }

    @GetMapping("/{id}")
    @Operation(summary = "State of a session; questions without an answer carry no criteria or red flags")
    @ApiResponse(responseCode = "404", description = "The session does not exist or has expired")
    public SessionStateResponse get(@PathVariable String id) {
        return practice.state(id);
    }

    @PostMapping("/{id}/answers")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Answer a question once: the AI assesses each point, the application computes the score")
    @ApiResponse(responseCode = "400", description = "Empty or too long answer, or a question outside the session")
    @ApiResponse(responseCode = "404", description = "The session does not exist or has expired")
    @ApiResponse(responseCode = "409", description = "Already answered or skipped, or an evaluation is in progress")
    @ApiResponse(responseCode = "429", description = "Too many evaluations from this address")
    @ApiResponse(responseCode = "502", description = "The AI service failed")
    @ApiResponse(responseCode = "503", description = "The AI service is unavailable")
    public AnswerResultResponse answer(@PathVariable String id, @Valid @RequestBody SubmitAnswerRequest request,
            HttpServletRequest httpRequest) {
        return practice.answerFor(clientIp.resolve(httpRequest), id, request.questionId(), request.answerText());
    }

    @PostMapping("/{id}/skip")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Skip a question: score 0, no AI call")
    @ApiResponse(responseCode = "400", description = "A question outside the session")
    @ApiResponse(responseCode = "404", description = "The session does not exist or has expired")
    @ApiResponse(responseCode = "409", description = "Already answered or skipped")
    public AnswerResultResponse skip(@PathVariable String id, @Valid @RequestBody SkipRequest request) {
        return practice.skip(id, request.questionId());
    }

    @GetMapping("/{id}/summary")
    @Operation(summary = "Average (skipped = 0), scores per category, red flags hit and topics to review")
    @ApiResponse(responseCode = "404", description = "The session does not exist or has expired")
    public SessionSummaryResponse summary(@PathVariable String id) {
        return practice.summary(id);
    }
}
