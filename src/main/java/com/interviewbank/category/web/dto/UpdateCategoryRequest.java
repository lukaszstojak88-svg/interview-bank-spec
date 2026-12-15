package com.interviewbank.category.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** New name and description of a category; the slug is not part of the request (FR-002). */
public record UpdateCategoryRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) @Nullable String description) {
}
