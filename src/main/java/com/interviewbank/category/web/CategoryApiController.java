package com.interviewbank.category.web;

import com.interviewbank.category.service.CategoryService;
import com.interviewbank.category.web.dto.CategoryResponse;
import com.interviewbank.category.web.dto.CreateCategoryRequest;
import com.interviewbank.category.web.dto.UpdateCategoryRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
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
@RequestMapping("/api/categories")
@Tag(name = "Categories", description = "Question categories with counters of active questions")
public class CategoryApiController {

    private final CategoryService categories;

    public CategoryApiController(CategoryService categories) {
        this.categories = categories;
    }

    @GetMapping
    @Operation(summary = "List categories with questionCount and byDifficulty (active questions only)")
    public List<CategoryResponse> list() {
        return categories.list();
    }

    @PostMapping
    @Operation(summary = "Create a category")
    @ApiResponse(responseCode = "201", description = "Created; Location points to the category")
    @ApiResponse(responseCode = "409", description = "A category with this slug already exists")
    public ResponseEntity<CategoryResponse> create(@Valid @RequestBody CreateCategoryRequest request) {
        CategoryResponse created = categories.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequestUri()
                .path("/{slug}").buildAndExpand(created.slug()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{slug}")
    @Operation(summary = "Change name and description; the slug never changes")
    @ApiResponse(responseCode = "404", description = "No such category")
    public CategoryResponse update(@PathVariable String slug, @Valid @RequestBody UpdateCategoryRequest request) {
        return categories.update(slug, request);
    }

    @DeleteMapping("/{slug}")
    @Operation(summary = "Delete a category without any questions (withdrawn ones included)")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "409", description = "The category has questions")
    @ApiResponse(responseCode = "404", description = "No such category")
    public ResponseEntity<Void> delete(@PathVariable String slug) {
        categories.delete(slug);
        return ResponseEntity.noContent().build();
    }
}
