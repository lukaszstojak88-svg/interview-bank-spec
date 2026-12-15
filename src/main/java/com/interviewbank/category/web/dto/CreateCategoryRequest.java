package com.interviewbank.category.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jspecify.annotations.Nullable;

/** New category; the slug cannot change later (data-model.md: category.slug, category.name, category.description). */
public record CreateCategoryRequest(
        @NotBlank @Pattern(regexp = "[a-z0-9-]{2,40}", message = "{validation.category.slug}") String slug,
        @NotBlank @Size(max = 100) String name,
        @Size(max = 500) @Nullable String description) {
}
