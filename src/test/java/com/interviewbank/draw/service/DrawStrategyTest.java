package com.interviewbank.draw.service;

import static com.interviewbank.question.Difficulty.EASY;
import static com.interviewbank.question.Difficulty.HARD;
import static com.interviewbank.question.Difficulty.MEDIUM;
import static org.assertj.core.api.Assertions.assertThat;

import com.interviewbank.draw.service.DrawStrategy.Candidate;
import com.interviewbank.draw.service.DrawStrategy.Result;
import com.interviewbank.draw.service.DrawStrategy.Spec;
import com.interviewbank.draw.service.DrawWarning.Type;
import com.interviewbank.question.Difficulty;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The draw algorithm of api.md §6 and research.md §4 (FR-016–FR-019). */
class DrawStrategyTest {

    private static final long JAVA = 1;
    private static final long SPRING = 2;
    private static final long SQL = 3;

    private final DrawStrategy strategy = new DrawStrategy();
    private long nextId = 100;

    @ParameterizedTest
    @ValueSource(longs = {0, 1, 7, 42, 1234567})
    void splitsTheSetEquallyBetweenCategories(long seed) {
        List<Candidate> candidates = concat(questions(JAVA, MEDIUM, 10), questions(SPRING, MEDIUM, 10),
                questions(SQL, MEDIUM, 10));

        Result result = strategy.draw(candidates, spec(List.of(JAVA, SPRING, SQL), 7, null, seed));

        assertThat(result.questionIds()).hasSize(7).doesNotHaveDuplicates();
        assertThat(countBy(result, candidates, Candidate::categoryId).values()).allMatch(n -> n == 2 || n == 3);
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void remainderGoesToCategoriesChosenByTheSeed() {
        List<Candidate> candidates = concat(questions(JAVA, MEDIUM, 10), questions(SPRING, MEDIUM, 10),
                questions(SQL, MEDIUM, 10));
        Set<Long> categoriesWithMore = new HashSet<>();

        for (long seed = 0; seed < 30; seed++) {
            Map<Long, Long> counts = countBy(strategy.draw(candidates, spec(List.of(JAVA, SPRING, SQL), 4, null, seed)),
                    candidates, Candidate::categoryId);
            counts.forEach((category, n) -> {
                if (n == 2) {
                    categoriesWithMore.add(category);
                }
            });
        }

        assertThat(categoriesWithMore).containsExactlyInAnyOrder(JAVA, SPRING, SQL);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 3, 42})
    void difficultyDistributionHoldsForTheWholeSet(long seed) {
        List<Candidate> candidates = concat(
                questions(JAVA, EASY, 5), questions(JAVA, MEDIUM, 5), questions(JAVA, HARD, 5),
                questions(SPRING, EASY, 5), questions(SPRING, MEDIUM, 5), questions(SPRING, HARD, 5));

        Result result = strategy.draw(candidates,
                spec(List.of(JAVA, SPRING), 6, distribution(1, 2, 3), seed));

        assertThat(countBy(result, candidates, Candidate::difficulty))
                .containsEntry(EASY, 1L).containsEntry(MEDIUM, 2L).containsEntry(HARD, 3L);
        assertThat(countBy(result, candidates, Candidate::categoryId))
                .containsEntry(JAVA, 3L).containsEntry(SPRING, 3L);
        assertThat(result.warnings()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 1, 2, 3, 4, 5})
    void difficultiesAndCategoriesAreMatchedTogether(long seed) {
        // java has only EASY questions, so the one HARD place must go to spring
        List<Candidate> candidates = concat(questions(JAVA, EASY, 5), questions(SPRING, EASY, 5),
                questions(SPRING, HARD, 5));

        Result result = strategy.draw(candidates, spec(List.of(JAVA, SPRING), 2, distribution(1, 0, 1), seed));

        assertThat(countBy(result, candidates, Candidate::categoryId)).containsEntry(JAVA, 1L).containsEntry(SPRING, 1L);
        assertThat(countBy(result, candidates, Candidate::difficulty)).containsEntry(EASY, 1L).containsEntry(HARD, 1L);
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void missingPlacesOfACategoryGoToTheOthers() {
        List<Candidate> candidates = concat(questions(JAVA, MEDIUM, 1), questions(SPRING, MEDIUM, 10));

        Result result = strategy.draw(candidates, spec(List.of(JAVA, SPRING), 6, null, 42));

        assertThat(result.questionIds()).hasSize(6);
        assertThat(countBy(result, candidates, Candidate::categoryId)).containsEntry(JAVA, 1L).containsEntry(SPRING, 5L);
        assertThat(result.warnings()).containsExactly(new DrawWarning(Type.CATEGORY_SHORT, JAVA, null, 1, 3));
    }

    @Test
    void categoriesWithoutCandidatesGetNoShare() {
        List<Candidate> candidates = concat(questions(JAVA, MEDIUM, 0), questions(SPRING, MEDIUM, 10),
                questions(SQL, MEDIUM, 10));

        Result result = strategy.draw(candidates, spec(List.of(JAVA, SPRING, SQL), 6, null, 42, true));

        assertThat(countBy(result, candidates, Candidate::categoryId)).containsEntry(SPRING, 3L).containsEntry(SQL, 3L);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 1, 2, 3, 42})
    void missingPlacesOfAShortCategoryAreSplitEquallyBetweenTheOthers(long seed) {
        // equal shares 3/3/3; java has only 1 question, so its 2 missing places go one to spring and one to sql
        List<Candidate> candidates = concat(questions(JAVA, MEDIUM, 1), questions(SPRING, MEDIUM, 10),
                questions(SQL, MEDIUM, 10));

        Result result = strategy.draw(candidates, spec(List.of(JAVA, SPRING, SQL), 9, null, seed));

        assertThat(countBy(result, candidates, Candidate::categoryId))
                .containsEntry(JAVA, 1L).containsEntry(SPRING, 4L).containsEntry(SQL, 4L);
        assertThat(result.warnings()).containsExactly(new DrawWarning(Type.CATEGORY_SHORT, JAVA, null, 1, 3));
    }

    @Test
    void missingPlacesOfADifficultyGoToTheOtherLevels() {
        List<Candidate> candidates = concat(questions(JAVA, EASY, 10), questions(JAVA, HARD, 1));

        Result result = strategy.draw(candidates, spec(List.of(JAVA), 4, distribution(1, 0, 3), 42));

        assertThat(result.questionIds()).hasSize(4);
        assertThat(countBy(result, candidates, Candidate::difficulty)).containsEntry(EASY, 3L).containsEntry(HARD, 1L);
        assertThat(result.warnings()).containsExactly(new DrawWarning(Type.DIFFICULTY_SHORT, null, HARD, 1, 3));
    }

    @Test
    void returnsAShorterSetWithWarningsWhenTheBankIsTooSmall() {
        List<Candidate> candidates = concat(questions(JAVA, MEDIUM, 3), questions(SPRING, MEDIUM, 1));

        Result result = strategy.draw(candidates, spec(List.of(JAVA, SPRING), 10, null, 42));

        assertThat(result.questionIds()).hasSize(4)
                .containsExactlyInAnyOrderElementsOf(candidates.stream().map(Candidate::id).toList());
        assertThat(result.warnings()).containsExactly(
                new DrawWarning(Type.SET_SHORT, null, null, 4, 10),
                new DrawWarning(Type.CATEGORY_SHORT, JAVA, null, 3, 5),
                new DrawWarning(Type.CATEGORY_SHORT, SPRING, null, 1, 5));
    }

    @Test
    void explicitlyChosenCategoryWithoutQuestionsIsReported() {
        List<Candidate> candidates = questions(SPRING, MEDIUM, 10);

        assertThat(strategy.draw(candidates, spec(List.of(JAVA, SPRING), 4, null, 42, true)).warnings())
                .containsExactly(new DrawWarning(Type.CATEGORY_EMPTY, JAVA, null, 0, 0));
        assertThat(strategy.draw(candidates, spec(List.of(JAVA, SPRING), 4, null, 42, false)).warnings())
                .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 42, -9})
    void sameSeedAndCandidatesGiveTheSameSetInTheSameOrder(long seed) {
        List<Candidate> candidates = concat(
                questions(JAVA, EASY, 7), questions(JAVA, HARD, 4), questions(SPRING, MEDIUM, 9),
                questions(SQL, EASY, 3), questions(SQL, MEDIUM, 6));
        List<Candidate> shuffled = new ArrayList<>(candidates);
        Collections.shuffle(shuffled, new Random(seed + 1));
        Spec spec = spec(List.of(JAVA, SPRING, SQL), 9, distribution(3, 3, 3), seed);

        Result first = strategy.draw(candidates, spec);
        Result second = strategy.draw(shuffled, spec);

        assertThat(second.questionIds()).isEqualTo(first.questionIds());
        assertThat(second.warnings()).isEqualTo(first.warnings());
    }

    @Test
    void differentSeedsGiveDifferentSets() {
        List<Candidate> candidates = questions(JAVA, MEDIUM, 40);
        Set<List<Long>> sets = new HashSet<>();

        for (long seed = 0; seed < 5; seed++) {
            sets.add(strategy.draw(candidates, spec(List.of(JAVA), 5, null, seed)).questionIds());
        }

        assertThat(sets).hasSize(5);
    }

    @Test
    void orderOfTheSetIsShuffled() {
        List<Candidate> candidates = concat(questions(JAVA, MEDIUM, 10), questions(SPRING, MEDIUM, 10));
        boolean anyUnsorted = LongStream.range(0, 10)
                .mapToObj(seed -> strategy.draw(candidates, spec(List.of(JAVA, SPRING), 10, null, seed)).questionIds())
                .anyMatch(ids -> !ids.equals(ids.stream().sorted().toList()));

        assertThat(anyUnsorted).isTrue();
    }

    @Test
    void takesAllCandidatesWhenTheSetIsAsLargeAsTheBank() {
        List<Candidate> candidates = concat(questions(JAVA, EASY, 2), questions(SPRING, HARD, 3));

        Result result = strategy.draw(candidates, spec(List.of(JAVA, SPRING), 5, distribution(2, 0, 3), 1));

        assertThat(result.questionIds()).hasSize(5).doesNotHaveDuplicates();
        assertThat(result.warnings()).extracting(DrawWarning::type)
                .doesNotContain(Type.DIFFICULTY_SHORT, Type.SET_SHORT);
    }

    private List<Candidate> questions(long categoryId, Difficulty difficulty, int count) {
        List<Candidate> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(new Candidate(nextId++, categoryId, difficulty));
        }
        return list;
    }

    @SafeVarargs
    private static List<Candidate> concat(List<Candidate>... lists) {
        List<Candidate> all = new ArrayList<>();
        for (List<Candidate> list : lists) {
            all.addAll(list);
        }
        return all;
    }

    private static Map<Difficulty, Integer> distribution(int easy, int medium, int hard) {
        Map<Difficulty, Integer> map = new EnumMap<>(Difficulty.class);
        map.put(EASY, easy);
        map.put(MEDIUM, medium);
        map.put(HARD, hard);
        return map;
    }

    private static Spec spec(List<Long> categoryIds, int totalCount, @Nullable Map<Difficulty, Integer> distribution,
            long seed) {
        return spec(categoryIds, totalCount, distribution, seed, false);
    }

    private static Spec spec(List<Long> categoryIds, int totalCount, @Nullable Map<Difficulty, Integer> distribution,
            long seed, boolean reportEmptyCategories) {
        return new Spec(categoryIds, reportEmptyCategories, totalCount, distribution, seed);
    }

    private static <K> Map<K, Long> countBy(Result result, List<Candidate> candidates, Function<Candidate, K> key) {
        Map<Long, Candidate> byId = candidates.stream().collect(Collectors.toMap(Candidate::id, c -> c));
        return result.questionIds().stream().map(byId::get).collect(Collectors.groupingBy(key, Collectors.counting()));
    }
}
