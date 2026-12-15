package com.interviewbank.question.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Normalization and hashing of question text for duplicate detection (FR-007, database.md §3). */
class ContentHasherTest {

    private final ContentHasher hasher = new ContentHasher();

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Czym jest JVM?                       | czym jest jvm
            '  Czym   jest\tJVM  '               | czym jest jvm
            CZYM JEST JVM                        | czym jest jvm
            Czym jest JVM?!...                   | czym jest jvm
            'Czym jest JVM ? '                   | czym jest jvm
            Co to jest „proxy” w Springu?        | co to jest „proxy” w springu
            Czym jest ﬁnal?                      | czym jest final
            Ｊａｖａ to język?                   | java to język
            ZAŻÓŁĆ GĘŚLĄ JAŹŃ.                   | zażółć gęślą jaźń
            Jak działa @Transactional?           | jak działa @transactional
            """)
    void normalizesCaseWhitespaceTrailingPunctuationAndCompatibilityForms(String input, String expected) {
        assertThat(ContentHasher.normalize(input)).isEqualTo(expected);
    }

    @Test
    void keepsPunctuationInsideTheText() {
        assertThat(ContentHasher.normalize("A, b; c? d."))
                .isEqualTo("a, b; c? d");
    }

    @Test
    void usesRootLocaleForLowerCase() {
        assertThat(ContentHasher.normalize("TITLE IS I")).isEqualTo("title is i");
    }

    @Test
    void hashIsLowerCaseHexOf64Characters() {
        assertThat(hasher.hash("Czym jest JVM?")).matches("[0-9a-f]{64}");
    }

    @Test
    void textsDifferingOnlyInCaseSpacesAndTrailingPunctuationHaveTheSameHash() {
        assertThat(hasher.hash("Czym jest JVM?"))
                .isEqualTo(hasher.hash("  czym   JEST jvm "))
                .isEqualTo(hasher.hash("Czym jest JVM!!!"));
    }

    @Test
    void differentTextsHaveDifferentHashes() {
        assertThat(hasher.hash("Czym jest JVM?")).isNotEqualTo(hasher.hash("Czym jest JDK?"));
    }

    @Test
    void hashIsSha256OfTheNormalizedText() {
        // sha256("abc")
        assertThat(hasher.hash("ABC.")).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
