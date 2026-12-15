package com.interviewbank.question.web.form;

import static com.interviewbank.common.text.Texts.EMPTY;
import static com.interviewbank.common.text.Texts.nullToEmpty;

import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import com.interviewbank.question.web.dto.CreateQuestionRequest;
import com.interviewbank.question.web.dto.QuestionResponse;
import com.interviewbank.question.web.dto.UpdateQuestionRequest;
import java.util.Arrays;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Fields of the add and edit question forms. Lists are edited as text, one item per line; blank lines are
 * ignored. Validation rules live in the request DTOs.
 */
public class QuestionForm {

    private String category = EMPTY;
    private String text = EMPTY;
    private @Nullable Difficulty difficulty = Difficulty.MEDIUM;
    private String goodAnswerPoints = EMPTY;
    private String redFlags = EMPTY;
    private String followUps = EMPTY;
    private @Nullable Integer timeMinutes = 5;
    private @Nullable Language language;

    public static QuestionForm of(QuestionResponse question) {
        QuestionForm form = new QuestionForm();
        form.category = question.category();
        form.text = question.text();
        form.difficulty = question.difficulty();
        form.goodAnswerPoints = String.join("\n", question.goodAnswerPoints());
        form.redFlags = String.join("\n", question.redFlags());
        form.followUps = String.join("\n", question.followUps());
        form.timeMinutes = question.timeMinutes();
        form.language = question.language();
        return form;
    }

    public CreateQuestionRequest toCreateRequest() {
        return new CreateQuestionRequest(category, text, difficulty, lines(goodAnswerPoints), lines(redFlags),
                lines(followUps), timeMinutes, language);
    }

    public UpdateQuestionRequest toUpdateRequest() {
        return new UpdateQuestionRequest(text, difficulty, lines(goodAnswerPoints), lines(redFlags),
                lines(followUps), timeMinutes, language);
    }

    static List<String> lines(String value) {
        return Arrays.stream(value.split("\\R")).map(String::strip).filter(line -> !line.isEmpty()).toList();
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = nullToEmpty(category);
    }

    public String getText() {
        return text;
    }

    public void setText(String text) {
        this.text = nullToEmpty(text);
    }

    public @Nullable Difficulty getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(@Nullable Difficulty difficulty) {
        this.difficulty = difficulty;
    }

    public String getGoodAnswerPoints() {
        return goodAnswerPoints;
    }

    public void setGoodAnswerPoints(String goodAnswerPoints) {
        this.goodAnswerPoints = nullToEmpty(goodAnswerPoints);
    }

    public String getRedFlags() {
        return redFlags;
    }

    public void setRedFlags(String redFlags) {
        this.redFlags = nullToEmpty(redFlags);
    }

    public String getFollowUps() {
        return followUps;
    }

    public void setFollowUps(String followUps) {
        this.followUps = nullToEmpty(followUps);
    }

    public @Nullable Integer getTimeMinutes() {
        return timeMinutes;
    }

    public void setTimeMinutes(@Nullable Integer timeMinutes) {
        this.timeMinutes = timeMinutes;
    }

    public @Nullable Language getLanguage() {
        return language;
    }

    public void setLanguage(@Nullable Language language) {
        this.language = language;
    }
}
