package com.interviewbank.category.web.form;

import static com.interviewbank.common.text.Texts.EMPTY;
import static com.interviewbank.common.text.Texts.nullToEmpty;

import com.interviewbank.question.GenerationDifficulty;
import com.interviewbank.question.Language;
import com.interviewbank.question.Seniority;
import com.interviewbank.question.web.dto.GenerateQuestionsRequest;
import org.jspecify.annotations.Nullable;

/**
 * Fields of the generation form on the category screen (mockup 01). Defaults: 10 questions, mixed difficulty,
 * mid level; the language is set to the UI language by the controller (FR-041). Rules live in the request DTO;
 * the category is chosen in the form because a page without JavaScript cannot put it into the form address.
 */
public class GenerateQuestionsForm {

    private String category = EMPTY;
    private @Nullable Integer count = 10;
    private @Nullable GenerationDifficulty difficulty = GenerationDifficulty.MIXED;
    private @Nullable Seniority seniority = Seniority.MID;
    private @Nullable Language language;

    public GenerateQuestionsRequest toRequest() {
        return new GenerateQuestionsRequest(count, difficulty, seniority, language);
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = nullToEmpty(category).strip();
    }

    public @Nullable Integer getCount() {
        return count;
    }

    public void setCount(@Nullable Integer count) {
        this.count = count;
    }

    public @Nullable GenerationDifficulty getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(@Nullable GenerationDifficulty difficulty) {
        this.difficulty = difficulty;
    }

    public @Nullable Seniority getSeniority() {
        return seniority;
    }

    public void setSeniority(@Nullable Seniority seniority) {
        this.seniority = seniority;
    }

    public @Nullable Language getLanguage() {
        return language;
    }

    public void setLanguage(@Nullable Language language) {
        this.language = language;
    }
}
