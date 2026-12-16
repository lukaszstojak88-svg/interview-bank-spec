package com.interviewbank.draw.web;

import com.interviewbank.common.constant.AppConsts.Paths;
import com.interviewbank.draw.service.DrawService;
import com.interviewbank.draw.web.dto.DrawRequest;
import com.interviewbank.draw.web.dto.QuestionSetResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Drawing and reading question sets (api.md §6, contracts/rest-api.md "Losowanie"); no AI involved. */
@RestController
@RequestMapping(Paths.API_SETS)
@Tag(name = "Question sets", description = "Drawing sets of questions from the bank")
public class QuestionSetApiController {

    private final DrawService draws;

    public QuestionSetApiController(DrawService draws) {
        this.draws = draws;
    }

    @PostMapping(Paths.API_DRAW)
    @Operation(summary = "Draw a set in one language and save it; language defaults to the request language")
    @ApiResponse(responseCode = "201", description = "Saved; warnings explain a set that differs from the request")
    @ApiResponse(responseCode = "404", description = "A chosen category does not exist")
    @ApiResponse(responseCode = "422", description = "No question matches the parameters")
    public ResponseEntity<QuestionSetResponse> draw(@Valid @RequestBody DrawRequest request) {
        QuestionSetResponse set = draws.draw(request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path(Paths.API_SET_BY_ID).buildAndExpand(set.id()).toUri();
        return ResponseEntity.created(location).body(set);
    }

    @GetMapping(Paths.API_ID)
    @Operation(summary = "Get a saved set with the current content of its questions")
    @ApiResponse(responseCode = "404", description = "No such set")
    public QuestionSetResponse get(@PathVariable long id) {
        return draws.get(id);
    }

    @PostMapping(Paths.API_REPLACE)
    @Operation(summary = "Replace a question with another of the same category, difficulty and language")
    @ApiResponse(responseCode = "404", description = "No such set, or the question is not in it")
    @ApiResponse(responseCode = "422", description = "No other matching question")
    public QuestionSetResponse replace(@PathVariable long id, @PathVariable long questionId) {
        return draws.replace(id, questionId);
    }
}
