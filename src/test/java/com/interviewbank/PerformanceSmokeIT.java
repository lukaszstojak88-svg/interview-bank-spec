package com.interviewbank;

import static org.assertj.core.api.Assertions.assertThat;

import com.interviewbank.draw.service.DrawService;
import com.interviewbank.draw.web.dto.DrawRequest;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import com.interviewbank.question.service.QuestionService;
import com.interviewbank.question.web.dto.QuestionFilter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Drawing and browsing without AI stay fast with a bank of 5000 questions: 95% of the service calls finish under
 * the limit (plan.md "Performance Goals", research.md D20). The goal is 500 ms; a slower CI machine can raise the
 * limit with {@code -Dperf.p95-limit-ms=...} without touching the test.
 */
@SpringBootTest
class PerformanceSmokeIT extends AbstractPostgresIT {

    private static final int QUESTIONS = 5000;
    private static final int RUNS = 20;
    private static final long P95_LIMIT_MS = Long.getLong("perf.p95-limit-ms", 500);
    private static final List<String> CATEGORIES = List.of("java", "spring", "sql", "jpa", "testing", "architecture");

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    DrawService draws;

    @Autowired
    QuestionService questions;

    TestDatabase db;
    final Random random = new Random(42);

    @BeforeEach
    void setUp() {
        db = new TestDatabase(jdbc);
        db.reset();
        // one statement: categories, difficulties and languages spread evenly, every tenth question withdrawn
        jdbc.update("""
                insert into question (category_id, language, text, difficulty, good_answer_points, red_flags,
                                      follow_ups, time_minutes, source, content_hash, active)
                select c.id,
                       case when n / 6 % 2 = 0 then 'PL' else 'EN' end,
                       'Pytanie wydajnosciowe numer ' || n || ' o ' || c.slug || '?',
                       (array['EASY', 'MEDIUM', 'HARD'])[n / 12 % 3 + 1],
                       '["point one", "point two"]'::jsonb, '["red flag"]'::jsonb, '[]'::jsonb,
                       5, 'MANUAL', encode(sha256(convert_to('perf-' || n, 'UTF8')), 'hex'), n % 10 <> 0
                from generate_series(1, ?) as n
                join category c on c.slug = (array['java', 'spring', 'sql', 'jpa', 'testing', 'architecture'])[n % 6 + 1]
                """, QUESTIONS);
        assertThat(db.countQuestions()).isEqualTo(QUESTIONS);
    }

    @AfterEach
    void tearDown() {
        db.reset();
    }

    @Test
    void drawsAndBankPagesStayUnderTheLimit() throws Exception {
        // warm-up: the first calls load classes and fill caches, which a running server has done long before
        for (int i = 0; i < 3; i++) {
            draws.draw(drawRequest(i));
            questions.search(filter(i));
        }

        List<Long> times = new ArrayList<>();
        for (int i = 0; i < RUNS; i++) {
            int run = i;
            times.add(measure(() -> draws.draw(drawRequest(run))));
            times.add(measure(() -> questions.search(filter(run))));
        }

        long p95 = percentile95(times);
        System.out.printf("PerformanceSmokeIT: %d calls on %d questions, p95=%d ms, max=%d ms, limit=%d ms%n",
                times.size(), QUESTIONS, p95, Collections.max(times), P95_LIMIT_MS);
        assertThat(p95).as("p95 of %d calls in ms", times.size()).isLessThan(P95_LIMIT_MS);
    }

    /** 20 questions in one language, from 1–3 categories, half of the runs with a difficulty mix and exclusions. */
    private DrawRequest drawRequest(int run) {
        List<String> categories = new ArrayList<>(CATEGORIES);
        Collections.shuffle(categories, random);
        boolean detailed = run % 2 == 0;
        Map<Difficulty, Integer> mix = detailed
                ? Map.of(Difficulty.EASY, 6, Difficulty.MEDIUM, 8, Difficulty.HARD, 6) : null;
        Language language = run % 3 == 0 ? Language.EN : Language.PL;
        return new DrawRequest(20, categories.subList(0, 1 + run % 3), mix, null, detailed, null, language);
    }

    /** A bank page with a different mix of filters on each run, also pages further back. */
    private QuestionFilter filter(int run) {
        String category = run % 2 == 0 ? CATEGORIES.get(run % CATEGORIES.size()) : null;
        Difficulty difficulty = run % 2 == 1 ? Difficulty.values()[run % Difficulty.values().length] : null;
        String q = run % 4 == 0 ? "numer 1" : null;
        Language language = run % 5 == 0 ? Language.EN : null;
        return new QuestionFilter(category, difficulty, q, language, run % 2 == 1, run % 4, 20);
    }

    private static long measure(Callable<?> call) throws Exception {
        long start = System.nanoTime();
        call.call();
        return (System.nanoTime() - start) / 1_000_000;
    }

    private static long percentile95(List<Long> times) {
        List<Long> sorted = times.stream().sorted().toList();
        return sorted.get((int) Math.ceil(sorted.size() * 0.95) - 1);
    }
}
