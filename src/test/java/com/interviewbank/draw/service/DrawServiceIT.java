package com.interviewbank.draw.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.interviewbank.AbstractPostgresIT;
import com.interviewbank.TestDatabase;
import com.interviewbank.common.exception.NotFoundException;
import com.interviewbank.common.exception.UnprocessableException;
import com.interviewbank.draw.web.dto.DrawRequest;
import com.interviewbank.draw.web.dto.QuestionSetResponse;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import com.interviewbank.question.service.QuestionService;
import com.interviewbank.question.web.dto.UpdateQuestionRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.jdbc.core.JdbcTemplate;

/** Drawing, saving, reading and changing question sets (FR-014–FR-021, FR-006a, SC-002). */
@SpringBootTest
class DrawServiceIT extends AbstractPostgresIT {

    @Autowired
    DrawService draws;

    @Autowired
    QuestionService questions;

    @Autowired
    JdbcTemplate jdbc;

    TestDatabase db;

    @BeforeEach
    void setUp() {
        db = new TestDatabase(jdbc);
        db.reset();
        LocaleContextHolder.setLocale(Locale.forLanguageTag("pl"));
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
        db.reset();
    }

    @Test
    void savesTheSetWithItsParametersLanguageAndGivenSeed() {
        List<Long> ids = insert("java", "PL", "MEDIUM", 5);

        QuestionSetResponse set = draws.draw(new DrawRequest(3, List.of("java"), null, null, true, 42L, Language.PL));

        assertThat(set.id()).isNotNull();
        assertThat(set.seed()).isEqualTo(42L);
        assertThat(set.language()).isEqualTo(Language.PL);
        assertThat(set.requestedCount()).isEqualTo(3);
        assertThat(set.actualCount()).isEqualTo(3);
        assertThat(set.warnings()).isEmpty();
        assertThat(set.items()).extracting(QuestionSetResponse.Item::position).containsExactly(1, 2, 3);
        assertThat(ids).containsAll(db.setQuestionIds(set.id()));

        Map<String, Object> row = jdbc.queryForMap(
                "select params::text as params, seed, requested_count from question_set where id = ?", set.id());
        assertThat(row).containsEntry("seed", 42L).containsEntry("requested_count", 3);
        assertThat((String) row.get("params"))
                .contains("\"language\": \"PL\"", "\"categories\": [\"java\"]", "\"excludePreviouslyUsed\": true");
    }

    @Test
    void choosesAndSavesASeedWhenNoneIsGiven() {
        insert("java", "PL", "MEDIUM", 20);

        QuestionSetResponse first = draws.draw(request(5, null, null));
        QuestionSetResponse again = draws.draw(request(5, first.seed(), null));

        assertThat(jdbc.queryForObject("select seed from question_set where id = ?", Long.class, first.id()))
                .isEqualTo(first.seed());
        assertThat(questionIds(again)).isEqualTo(questionIds(first));
    }

    @Test
    void sameSeedOnAnUnchangedBankGivesTheSameSet() {
        insert("java", "PL", "EASY", 6);
        insert("spring", "PL", "MEDIUM", 6);
        insert("sql", "PL", "HARD", 6);

        DrawRequest request = new DrawRequest(9, List.of(), Map.of(Difficulty.EASY, 3, Difficulty.MEDIUM, 3,
                Difficulty.HARD, 3), null, false, 42L, Language.PL);

        assertThat(questionIds(draws.draw(request))).isEqualTo(questionIds(draws.draw(request)));
    }

    @Test
    void takesOnlyActiveQuestionsInTheChosenLanguageAlsoWhenFillingGaps() {
        List<Long> english = new ArrayList<>(insert("java", "EN", "MEDIUM", 2));
        english.addAll(insert("spring", "EN", "HARD", 1));
        insert("java", "PL", "MEDIUM", 10);
        insert("spring", "PL", "MEDIUM", 10);
        db.question("java", "Inactive english question").language("EN").inactive().insert();

        QuestionSetResponse set = draws.draw(new DrawRequest(6, List.of("java", "spring"), null, null, false, 7L,
                Language.EN));

        assertThat(questionIds(set)).containsExactlyInAnyOrderElementsOf(english);
        assertThat(set.items()).allMatch(item -> item.question().language() == Language.EN);
        assertThat(set.language()).isEqualTo(Language.EN);
        assertThat(set.actualCount()).isEqualTo(3);
        assertThat(set.warnings()).contains("Zestaw jest krótszy: 3 z 6 pytań, bo bank ma za mało pasujących pytań.");
    }

    @Test
    void languageDefaultsToTheRequestLanguage() {
        insert("java", "PL", "MEDIUM", 3);
        List<Long> english = insert("java", "EN", "MEDIUM", 3);
        LocaleContextHolder.setLocale(Locale.ENGLISH);

        QuestionSetResponse set = draws.draw(request(3, 1L, null));

        assertThat(set.language()).isEqualTo(Language.EN);
        assertThat(questionIds(set)).containsExactlyInAnyOrderElementsOf(english);
    }

    @Test
    void warningsAreInTheRequestLanguage() {
        insert("java", "PL", "MEDIUM", 1);
        LocaleContextHolder.setLocale(Locale.ENGLISH);

        assertThat(draws.draw(new DrawRequest(2, null, null, null, null, 1L, Language.PL)).warnings())
                .contains("The set is shorter: 1 of 2 questions, because the bank has too few matching questions.");
    }

    @Test
    void allCategoriesAreUsedWhenNoneIsChosen() {
        insert("java", "PL", "MEDIUM", 2);
        insert("testing", "PL", "MEDIUM", 2);

        QuestionSetResponse set = draws.draw(request(4, 3L, null));

        assertThat(set.items()).extracting(item -> item.question().category())
                .containsExactlyInAnyOrder("java", "java", "testing", "testing");
        assertThat(set.warnings()).isEmpty();
    }

    @Test
    void excludesTheGivenQuestions() {
        List<Long> ids = insert("java", "PL", "MEDIUM", 4);

        QuestionSetResponse set = draws.draw(new DrawRequest(4, null, null, List.of(ids.get(0), ids.get(1)), false,
                1L, Language.PL));

        assertThat(questionIds(set)).containsExactlyInAnyOrder(ids.get(2), ids.get(3));
    }

    @Test
    void canSkipQuestionsOfEarlierSets() {
        List<Long> ids = insert("java", "PL", "MEDIUM", 4);
        db.insertSet(ids.get(0), ids.get(1), ids.get(2));

        QuestionSetResponse set = draws.draw(new DrawRequest(2, null, null, null, true, 1L, Language.PL));

        assertThat(questionIds(set)).containsExactly(ids.get(3));
        assertThat(draws.draw(new DrawRequest(4, null, null, null, false, 1L, Language.PL)).actualCount()).isEqualTo(4);
    }

    @Test
    void noMatchingQuestionIsUnprocessable() {
        insert("java", "PL", "MEDIUM", 3);

        assertThatThrownBy(() -> draws.draw(new DrawRequest(3, null, null, null, false, 1L, Language.EN)))
                .isInstanceOf(UnprocessableException.class)
                .extracting("messageKey").isEqualTo("error.draw.no-questions");
        assertThat(jdbc.queryForObject("select count(*) from question_set", Long.class)).isZero();
    }

    @Test
    void unknownCategoryIsNotFound() {
        insert("java", "PL", "MEDIUM", 3);

        assertThatThrownBy(() -> draws.draw(new DrawRequest(3, List.of("cobol"), null, null, false, 1L, Language.PL)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void replacesAQuestionWithOneOfTheSameCategoryDifficultyAndLanguage() {
        long inSet = db.question("java", "Pytanie w zestawie").difficulty("HARD").insert();
        long other = db.question("java", "Drugie pytanie w zestawie").difficulty("HARD").insert();
        long replacement = db.question("java", "Zamiennik").difficulty("HARD").insert();
        db.question("java", "Inna trudność").difficulty("EASY").insert();
        db.question("spring", "Inna kategoria").difficulty("HARD").insert();
        db.question("java", "Other language").difficulty("HARD").language("EN").insert();
        db.question("java", "Wycofane").difficulty("HARD").inactive().insert();
        long setId = db.insertSet(inSet, other);

        QuestionSetResponse set = draws.replace(setId, inSet);

        assertThat(questionIds(set)).containsExactly(replacement, other);
        assertThat(db.setQuestionIds(setId)).containsExactly(replacement, other);
    }

    @Test
    void replacementUsesTheLanguageOfTheSet() {
        long inSet = db.question("java", "Which GC fits low latency?").difficulty("HARD").language("EN").insert();
        long replacement = db.question("java", "What is escape analysis?").difficulty("HARD").language("EN").insert();
        db.question("java", "Polskie pytanie").difficulty("HARD").insert();
        long setId = jdbc.queryForObject("""
                insert into question_set (params, seed, requested_count)
                values ('{"language": "EN"}'::jsonb, 1, 1) returning id""", Long.class);
        jdbc.update("insert into question_set_item values (?, ?, 1)", setId, inSet);

        assertThat(questionIds(draws.replace(setId, inSet))).containsExactly(replacement);
    }

    @Test
    void noReplacementIsUnprocessable() {
        long inSet = db.question("java", "Jedyne trudne pytanie").difficulty("HARD").insert();
        long setId = db.insertSet(inSet);

        assertThatThrownBy(() -> draws.replace(setId, inSet))
                .isInstanceOf(UnprocessableException.class)
                .extracting("messageKey").isEqualTo("error.set.no-replacement");
        assertThat(db.setQuestionIds(setId)).containsExactly(inSet);
    }

    @Test
    void replacingAQuestionOutsideTheSetOrOfAnUnknownSetIsNotFound() {
        long inSet = db.question("java", "Pytanie w zestawie").insert();
        long outside = db.question("java", "Pytanie spoza zestawu").insert();
        long setId = db.insertSet(inSet);

        assertThatThrownBy(() -> draws.replace(setId, outside)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> draws.replace(setId + 1000, inSet)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> draws.get(setId + 1000)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void editingAQuestionKeepsTheSetAndShowsTheCurrentText() {
        long first = db.question("java", "Stara treść").insert();
        long second = db.question("java", "Druga").insert();
        long setId = db.insertSet(first, second);

        questions.update(first, new UpdateQuestionRequest("Nowa treść", Difficulty.HARD, List.of("punkt"), List.of(),
                List.of(), 3, null));

        QuestionSetResponse set = draws.get(setId);
        assertThat(questionIds(set)).containsExactly(first, second);
        assertThat(set.items().get(0).question().text()).isEqualTo("Nowa treść");
        assertThat(set.warnings()).isNull();
    }

    @Test
    void withdrawnQuestionsStayInSavedSets() {
        long first = db.question("java", "Pierwsze").insert();
        long setId = db.insertSet(first);

        questions.withdraw(first);

        assertThat(questionIds(draws.get(setId))).containsExactly(first);
    }

    private List<Long> insert(String category, String language, String difficulty, int count) {
        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            ids.add(db.question(category, category + " " + language + " " + difficulty + " pytanie " + i)
                    .language(language).difficulty(difficulty).insert());
        }
        return ids;
    }

    private static DrawRequest request(int totalCount, @Nullable Long seed, @Nullable List<String> categories) {
        return new DrawRequest(totalCount, categories, null, null, false, seed, null);
    }

    private static List<Long> questionIds(QuestionSetResponse set) {
        return set.items().stream().map(item -> item.question().id()).toList();
    }
}
