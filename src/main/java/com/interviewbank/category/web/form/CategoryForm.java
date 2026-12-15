package com.interviewbank.category.web.form;

import static com.interviewbank.common.text.Texts.EMPTY;
import static com.interviewbank.common.text.Texts.nullToEmpty;

import com.interviewbank.category.web.dto.CategoryResponse;
import com.interviewbank.category.web.dto.CreateCategoryRequest;
import com.interviewbank.category.web.dto.UpdateCategoryRequest;

/** Fields of the add and edit category forms; validation rules live in the request DTOs. */
public class CategoryForm {

    private String slug = EMPTY;
    private String name = EMPTY;
    private String description = EMPTY;

    public static CategoryForm of(CategoryResponse category) {
        CategoryForm form = new CategoryForm();
        form.slug = category.slug();
        form.name = category.name();
        form.description = nullToEmpty(category.description());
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
        this.slug = nullToEmpty(slug);
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = nullToEmpty(name);
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = nullToEmpty(description);
    }
}
