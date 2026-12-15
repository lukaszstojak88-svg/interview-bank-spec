package com.interviewbank.question.service.generation;

import jakarta.validation.constraints.NotNull;
import java.util.List;

/**
 * Response of the model to {@code generate-questions} (claude_integration.md §4). The list itself must be present;
 * its questions are deliberately not validated here ({@code @Valid} is absent): the service checks them one by one
 * and rejects only the invalid ones instead of failing the whole response (FR-010).
 */
public record GeneratedQuestions(@NotNull List<GeneratedQuestion> questions) {
}
