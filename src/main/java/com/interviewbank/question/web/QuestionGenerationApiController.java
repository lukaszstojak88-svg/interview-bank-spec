package com.interviewbank.question.web;

import com.interviewbank.common.ratelimit.ClientIpResolver;
import com.interviewbank.question.service.generation.QuestionGenerationService;
import com.interviewbank.question.web.dto.GenerateQuestionsRequest;
import com.interviewbank.question.web.dto.GenerationSummaryResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI question generation (contracts/rest-api.md "Generowanie"). The per-IP limit is applied by
 * {@code RateLimitFilter} (operation {@code GENERATE}); a second request for the same category from the same
 * client while one is running answers 409.
 */
@RestController
public class QuestionGenerationApiController {

    private final QuestionGenerationService generation;
    private final ClientIpResolver clientIp;

    public QuestionGenerationApiController(QuestionGenerationService generation, ClientIpResolver clientIp) {
        this.generation = generation;
        this.clientIp = clientIp;
    }

    @PostMapping("/api/categories/{slug}/questions/generate")
    @ResponseStatus(HttpStatus.CREATED)
    public GenerationSummaryResponse generate(@PathVariable String slug,
            @Valid @RequestBody GenerateQuestionsRequest request, HttpServletRequest httpRequest) {
        return generation.generateFor(clientIp.resolve(httpRequest), slug, request);
    }
}
