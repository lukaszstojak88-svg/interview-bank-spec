package com.interviewbank;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** All changesets apply on a clean database and Hibernate validates the schema (ddl-auto=validate). */
@SpringBootTest
class MigrationsIT extends AbstractPostgresIT {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void appliesAllChangesetsAndSeedsSixCategoriesWithoutQuestions() {
        assertThat(jdbc.queryForList("select slug from category order by slug", String.class))
                .containsExactly("architecture", "java", "jpa", "spring", "sql", "testing");
        assertThat(jdbc.queryForObject("select count(*) from question", Long.class)).isZero();
    }

    @Test
    void idsComeFromSequencesAboveTheSeededRows() {
        assertThat(jdbc.queryForObject(
                "select count(*) from information_schema.columns where is_identity = 'YES' and table_name in ('category', 'question')",
                Long.class)).isZero();
        assertThat(jdbc.queryForObject("select increment from information_schema.sequences where sequence_name = 'category_seq'",
                String.class)).isEqualTo("50");
        assertThat(jdbc.queryForObject("select increment from information_schema.sequences where sequence_name = 'question_seq'",
                String.class)).isEqualTo("50");
        assertThat(jdbc.queryForObject("select last_value from category_seq", Long.class))
                .isGreaterThan(jdbc.queryForObject("select max(id) from category where slug in "
                        + "('java', 'spring', 'sql', 'jpa', 'testing', 'architecture')", Long.class));
    }

    @Test
    void recordsChangesetsInLiquibaseLog() {
        assertThat(jdbc.queryForList("select id from databasechangelog", String.class))
                .contains("001-create-category", "001-create-question", "002-seed-categories", "003-id-sequences",
                        "004-create-question-set");
    }
}
