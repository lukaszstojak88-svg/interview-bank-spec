package com.interviewbank.question.web;

import com.interviewbank.common.web.PageResponse;
import com.interviewbank.question.service.QuestionService;
import com.interviewbank.question.web.dto.CreateQuestionRequest;
import com.interviewbank.question.web.dto.QuestionFilter;
import com.interviewbank.question.web.dto.QuestionResponse;
import com.interviewbank.question.web.dto.UpdateQuestionRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/questions")
@Tag(name = "Questions", description = "The question bank")
public class QuestionApiController {

    private final QuestionService questions;

    public QuestionApiController(QuestionService questions) {
        this.questions = questions;
    }

    @GetMapping
    @Operation(summary = "List questions (active only unless includeInactive=true), filtered and paged")
    public PageResponse<QuestionResponse> list(@Valid @ParameterObject QuestionFilter filter) {
        return questions.search(filter);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one question, withdrawn ones included")
    @ApiResponse(responseCode = "404", description = "No such question")
    public QuestionResponse get(@PathVariable long id) {
        return questions.get(id);
    }

    @PostMapping
    @Operation(summary = "Add a question by hand (source=MANUAL); language defaults to the request language")
    @ApiResponse(responseCode = "201", description = "Created; Location points to the question")
    @ApiResponse(responseCode = "409", description = "The same question already exists in the category")
    public ResponseEntity<QuestionResponse> create(@Valid @RequestBody CreateQuestionRequest request) {
        QuestionResponse created = questions.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Edit a question; the category never changes, the language only outside saved sets")
    @ApiResponse(responseCode = "409", description = "Duplicate, or language change of a question in a saved set")
    public QuestionResponse update(@PathVariable long id, @Valid @RequestBody UpdateQuestionRequest request) {
        return questions.update(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Withdraw a question (active=false); it stays in existing sets")
    @ApiResponse(responseCode = "204", description = "Withdrawn")
    public ResponseEntity<Void> withdraw(@PathVariable long id) {
        questions.withdraw(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/restore")
    @Operation(summary = "Restore a withdrawn question (active=true)")
    @ApiResponse(responseCode = "204", description = "Restored")
    public ResponseEntity<Void> restore(@PathVariable long id) {
        questions.restore(id);
        return ResponseEntity.noContent().build();
    }
}
