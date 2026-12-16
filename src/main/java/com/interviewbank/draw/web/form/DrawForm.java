package com.interviewbank.draw.web.form;

import com.interviewbank.draw.web.dto.DrawRequest;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Fields of the draw form (mockup 03). No checked category means all categories; the difficulty distribution
 * is used when at least one level has a number (empty levels then count as 0). Validation rules live in
 * {@link DrawRequest}.
 */
public class DrawForm {

    private List<String> categories = new ArrayList<>();
    private @Nullable Integer totalCount = 8;
    private @Nullable Integer easy;
    private @Nullable Integer medium;
    private @Nullable Integer hard;
    private @Nullable Long seed;
    private boolean excludePreviouslyUsed;
    private @Nullable Language language;

    public DrawRequest toRequest() {
        return new DrawRequest(totalCount, List.copyOf(categories), getDifficultyDistribution(), null,
                excludePreviouslyUsed, seed, language);
    }

    /** The distribution built from the three level fields; validation errors of the sum are shown here. */
    public @Nullable Map<Difficulty, Integer> getDifficultyDistribution() {
        if (easy == null && medium == null && hard == null) {
            return null;
        }
        Map<Difficulty, Integer> distribution = new EnumMap<>(Difficulty.class);
        distribution.put(Difficulty.EASY, easy == null ? 0 : easy);
        distribution.put(Difficulty.MEDIUM, medium == null ? 0 : medium);
        distribution.put(Difficulty.HARD, hard == null ? 0 : hard);
        return distribution;
    }

    public List<String> getCategories() {
        return categories;
    }

    public void setCategories(@Nullable List<String> categories) {
        this.categories = categories == null ? new ArrayList<>() : new ArrayList<>(categories);
    }

    public @Nullable Integer getTotalCount() {
        return totalCount;
    }

    public void setTotalCount(@Nullable Integer totalCount) {
        this.totalCount = totalCount;
    }

    public @Nullable Integer getEasy() {
        return easy;
    }

    public void setEasy(@Nullable Integer easy) {
        this.easy = easy;
    }

    public @Nullable Integer getMedium() {
        return medium;
    }

    public void setMedium(@Nullable Integer medium) {
        this.medium = medium;
    }

    public @Nullable Integer getHard() {
        return hard;
    }

    public void setHard(@Nullable Integer hard) {
        this.hard = hard;
    }

    public @Nullable Long getSeed() {
        return seed;
    }

    public void setSeed(@Nullable Long seed) {
        this.seed = seed;
    }

    public boolean isExcludePreviouslyUsed() {
        return excludePreviouslyUsed;
    }

    public void setExcludePreviouslyUsed(boolean excludePreviouslyUsed) {
        this.excludePreviouslyUsed = excludePreviouslyUsed;
    }

    public @Nullable Language getLanguage() {
        return language;
    }

    public void setLanguage(@Nullable Language language) {
        this.language = language;
    }
}
