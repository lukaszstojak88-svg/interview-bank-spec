package com.interviewbank.question.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.interviewbank.AbstractPostgresIT;
import com.interviewbank.TestDatabase;
import com.interviewbank.category.persistence.CategoryEntity;
import com.interviewbank.category.persistence.CategoryRepository;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import com.interviewbank.question.QuestionSource;
import com.interviewbank.question.service.ContentHasher;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;

/** Question and category persistence on real PostgreSQL (data-model.md: question, category). */
@DataJpaTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class QuestionRepositoryIT extends AbstractPostgresIT {

    @Autowired
    QuestionRepository questions;

    @Autowired
    CategoryRepository categories;

    @Autowired
    EntityManager entityManager;

    @Autowired
    JdbcTemplate jdbc;

    TestDatabase db;

    final ContentHasher hasher = new ContentHasher();

    @BeforeEach
    void setUp() {
        db = new TestDatabase(jdbc);
        db.reset();
    }

    @Test
    void savesAndReadsListsAsJsonb() {
        CategoryEntity java = categories.findBySlug("java").orElseThrow();
        QuestionEntity saved = questions.saveAndFlush(new QuestionEntity(java, Language.EN, "What is the JVM?",
                Difficulty.EASY, List.of("runs bytecode", "manages memory"), List.of("confuses JVM with JDK"),
                List.of(), 4, QuestionSource.MANUAL, hasher.hash("What is the JVM?")));
        entityManager.clear();

        QuestionEntity read = questions.findById(saved.getId()).orElseThrow();

        assertThat(read.getGoodAnswerPoints()).containsExactly("runs bytecode", "manages memory");
        assertThat(read.getRedFlags()).containsExactly("confuses JVM with JDK");
        assertThat(read.getFollowUps()).isEmpty();
        assertThat(read.getLanguage()).isEqualTo(Language.EN);
        assertThat(read.getTimeMinutes()).isEqualTo(4);
        assertThat(read.isActive()).isTrue();
        assertThat(read.getCreatedAt()).isNotNull();
        assertThat(read.getUpdatedAt()).isNull();
        assertThat(jdbc.queryForObject("select jsonb_typeof(good_answer_points) from question where id = ?",
                String.class, saved.getId())).isEqualTo("array");
    }

    @Test
    void rejectsTheSameContentHashInOneCategory() {
        CategoryEntity java = categories.findBySlug("java").orElseThrow();
        questions.saveAndFlush(question(java, "Czym jest JVM?"));

        assertThatThrownBy(() -> questions.saveAndFlush(question(java, "czym  jest JVM")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void allowsTheSameTextInAnotherCategory() {
        questions.saveAndFlush(question(categories.findBySlug("java").orElseThrow(), "Czym jest proxy?"));
        questions.saveAndFlush(question(categories.findBySlug("spring").orElseThrow(), "Czym jest proxy?"));

        assertThat(questions.count()).isEqualTo(2);
    }

    @Test
    void findsDuplicatesByHashExcludingTheEditedQuestion() {
        long javaId = db.categoryId("java");
        long id = db.question("java", "Czym jest JVM?").insert();
        String hash = hasher.hash("czym jest jvm");

        assertThat(questions.existsByCategoryIdAndContentHash(javaId, hash)).isTrue();
        assertThat(questions.existsByCategoryIdAndContentHash(db.categoryId("spring"), hash)).isFalse();
        assertThat(questions.existsByCategoryIdAndContentHashAndIdNot(javaId, hash, id)).isFalse();
    }

    @Test
    void countsActiveQuestionsPerCategoryAndDifficultyInOneQuery() {
        db.question("java", "Pytanie łatwe pierwsze").difficulty("EASY").insert();
        db.question("java", "Pytanie łatwe drugie").difficulty("EASY").insert();
        db.question("java", "Pytanie trudne").difficulty("HARD").insert();
        db.question("java", "Pytanie wycofane").difficulty("HARD").inactive().insert();
        db.question("sql", "Pytanie o indeksy").difficulty("MEDIUM").insert();
        Statistics statistics = statistics();

        List<CategoryDifficultyCount> counts = questions.countActiveByCategoryAndDifficulty();

        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
        assertThat(counts).containsExactlyInAnyOrder(
                new CategoryDifficultyCount(db.categoryId("java"), Difficulty.EASY, 2),
                new CategoryDifficultyCount(db.categoryId("java"), Difficulty.HARD, 1),
                new CategoryDifficultyCount(db.categoryId("sql"), Difficulty.MEDIUM, 1));
    }

    @Test
    void countsOnlyTheGivenCategories() {
        db.question("java", "Pytanie łatwe").difficulty("EASY").insert();
        db.question("sql", "Pytanie o indeksy").difficulty("MEDIUM").insert();
        db.question("sql", "Pytanie wycofane").inactive().insert();

        assertThat(questions.countActiveByCategoryAndDifficulty(List.of(db.categoryId("sql"))))
                .containsExactly(new CategoryDifficultyCount(db.categoryId("sql"), Difficulty.MEDIUM, 1));
        assertThat(questions.countByActiveTrue()).isEqualTo(2);
    }

    @Test
    void newRowsGetIdsFromTheSequence() {
        CategoryEntity first = categories.saveAndFlush(new CategoryEntity("kafka", "Kafka", null));
        CategoryEntity second = categories.saveAndFlush(new CategoryEntity("redis", "Redis", null));

        assertThat(second.getId()).isEqualTo(first.getId() + 1);
        assertThat(first.getId()).isGreaterThan(6);
    }

    @Test
    void countsAllQuestionsOfACategoryIncludingWithdrawn() {
        db.question("java", "Pytanie wycofane").inactive().insert();

        assertThat(questions.countByCategoryId(db.categoryId("java"))).isEqualTo(1);
        assertThat(questions.countByCategoryId(db.categoryId("spring"))).isZero();
    }

    @Test
    void timeMinutesIsRequiredByTheDatabase() {
        assertThatThrownBy(() -> jdbc.update("""
                insert into question (category_id, text, difficulty, source, content_hash, time_minutes)
                values (?, 'Pytanie bez czasu', 'EASY', 'MANUAL', ?, null)""",
                db.categoryId("java"), hasher.hash("Pytanie bez czasu")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void foreignKeyBlocksDeletingACategoryWithQuestions() {
        db.question("java", "Pytanie wycofane").inactive().insert();

        assertThatThrownBy(() -> jdbc.update("delete from category where slug = 'java'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void filtersActiveQuestionsByDefault() {
        db.question("java", "Pytanie aktywne").insert();
        db.question("java", "Pytanie wycofane").inactive().insert();

        assertThat(texts(questions.findAll(QuestionSpecifications.matching(
                new QuestionCriteria(null, null, null, null, false)), firstPage())))
                .containsExactly("Pytanie aktywne");
        assertThat(texts(questions.findAll(QuestionSpecifications.matching(
                new QuestionCriteria(null, null, null, null, true)), firstPage())))
                .containsExactlyInAnyOrder("Pytanie aktywne", "Pytanie wycofane");
    }

    @Test
    void filtersByCategoryDifficultyPhraseAndLanguage() {
        db.question("java", "Jak działa Garbage Collector?").difficulty("HARD").insert();
        db.question("java", "How does the garbage collector work?").difficulty("HARD").language("EN").insert();
        db.question("java", "Czym jest klasa?").difficulty("EASY").insert();
        db.question("spring", "Jak działa proxy w Springu?").difficulty("HARD").insert();

        assertThat(texts(find(new QuestionCriteria("java", null, null, null, false)))).hasSize(3);
        assertThat(texts(find(new QuestionCriteria(null, Difficulty.HARD, null, null, false)))).hasSize(3);
        assertThat(texts(find(new QuestionCriteria(null, null, "GARBAGE", null, false))))
                .containsExactlyInAnyOrder("Jak działa Garbage Collector?", "How does the garbage collector work?");
        assertThat(texts(find(new QuestionCriteria(null, null, "garbage", Language.EN, false))))
                .containsExactly("How does the garbage collector work?");
        assertThat(texts(find(new QuestionCriteria("spring", Difficulty.HARD, "proxy", Language.PL, false))))
                .containsExactly("Jak działa proxy w Springu?");
    }

    @Test
    void phraseWildcardsAreMatchedLiterally() {
        db.question("java", "Co oznacza 100% pokrycia testami?").insert();
        db.question("java", "Czym jest pole static_final?").insert();
        db.question("java", "Inne pytanie o testy").insert();

        assertThat(texts(find(new QuestionCriteria(null, null, "%", null, false))))
                .containsExactly("Co oznacza 100% pokrycia testami?");
        assertThat(texts(find(new QuestionCriteria(null, null, "pole_static", null, false)))).isEmpty();
        assertThat(texts(find(new QuestionCriteria(null, null, "c_final", null, false))))
                .containsExactly("Czym jest pole static_final?");
    }

    @Test
    void pagesResults() {
        for (int i = 1; i <= 5; i++) {
            db.question("java", "Pytanie numer " + i).insert();
        }

        Page<QuestionEntity> page = questions.findAll(
                QuestionSpecifications.matching(new QuestionCriteria(null, null, null, null, false)),
                PageRequest.of(1, 2, Sort.by("id")));

        assertThat(page.getTotalElements()).isEqualTo(5);
        assertThat(page.getTotalPages()).isEqualTo(3);
        assertThat(texts(page)).containsExactly("Pytanie numer 3", "Pytanie numer 4");
    }

    @Test
    void loadsCategoriesOfAListWithoutNPlusOne() {
        db.question("java", "Pytanie o Javę").insert();
        db.question("spring", "Pytanie o Springa").insert();
        db.question("sql", "Pytanie o SQL").insert();
        entityManager.clear();
        Statistics statistics = statistics();

        // page size 2 of 3 rows: Spring Data also runs the count query, so 2 statements in total
        Page<QuestionEntity> page = questions.findAll(
                QuestionSpecifications.matching(new QuestionCriteria(null, null, null, null, false)),
                PageRequest.of(0, 2, Sort.by("id")));
        List<String> names = page.getContent().stream().map(q -> q.getCategory().getName()).toList();

        assertThat(names).containsExactly("Java", "Spring");
        assertThat(statistics.getEntityFetchCount()).as("categories loaded one by one").isZero();
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
    }

    @Test
    void loadsQuestionsOfASetWithTheirCategoriesInOneQuery() {
        long java = db.question("java", "Pytanie o Javę").insert();
        long spring = db.question("spring", "Pytanie o Springa").insert();
        long sql = db.question("sql", "Pytanie o SQL").insert();
        entityManager.clear();
        Statistics statistics = statistics();

        List<String> names = questions.findByIdIn(List.of(sql, java, spring)).stream()
                .map(q -> q.getCategory().getName()).toList();

        assertThat(names).containsExactlyInAnyOrder("Java", "Spring", "SQL / PostgreSQL");
        assertThat(statistics.getEntityFetchCount()).as("categories loaded one by one").isZero();
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    }

    @Test
    void categorySlugIsReadOnlyAndNameIsEditable() {
        CategoryEntity kafka = categories.saveAndFlush(new CategoryEntity("kafka", "Kafka", null));
        kafka.rename("Apache Kafka", "Kolejki i strumienie");
        categories.flush();
        entityManager.clear();

        CategoryEntity read = categories.findBySlug("kafka").orElseThrow();
        assertThat(read.getName()).isEqualTo("Apache Kafka");
        assertThat(read.getDescription()).isEqualTo("Kolejki i strumienie");
        assertThat(read.getCreatedAt()).isNotNull();
        assertThat(categories.existsBySlug("kafka")).isTrue();
        assertThat(categories.findAllByOrderByIdAsc()).extracting(CategoryEntity::getSlug)
                .startsWith("java", "spring", "sql", "jpa", "testing", "architecture")
                .endsWith("kafka");
    }

    private QuestionEntity question(CategoryEntity category, String text) {
        return new QuestionEntity(category, Language.PL, text, Difficulty.MEDIUM, List.of("punkt"), List.of(),
                List.of(), 5, QuestionSource.MANUAL, hasher.hash(text));
    }

    private Page<QuestionEntity> find(QuestionCriteria criteria) {
        return questions.findAll(QuestionSpecifications.matching(criteria), firstPage());
    }

    private static PageRequest firstPage() {
        return PageRequest.of(0, 20, Sort.by("id"));
    }

    private static List<String> texts(Page<QuestionEntity> page) {
        return page.getContent().stream().map(QuestionEntity::getText).toList();
    }

    private Statistics statistics() {
        Statistics statistics = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        return statistics;
    }
}
