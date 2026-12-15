package com.interviewbank.category.web.form;

import com.interviewbank.category.web.dto.CategoryResponse;
import com.interviewbank.category.web.dto.CreateCategoryRequest;
import com.interviewbank.category.web.dto.UpdateCategoryRequest;

/** Fields of the add and edit category forms; validation rules live in the request DTOs. */
public class CategoryForm {

    private String slug = "";
    private String name = "";
    private String description = "";

    public static CategoryForm of(CategoryResponse category) {
        CategoryForm form = new CategoryForm();
        form.slug = category.slug();
        form.name = category.name();
        form.description = category.description() == null ? "" : category.description();
        return form;
    }

    public CreateCategoryRequest toCreateRequest() {
        return new CreateCategoryRequest(slug.strip(), name, description);
    }

    public UpdateCategoryRequest toUpdateRequest() {
        return new UpdateCategoryRequest(name, description);
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug == null ? "" : slug;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name == null ? "" : name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description == null ? "" : description;
    }
}
