package com.interviewbank.common.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextsTest {

    @Test
    void nullToEmptyKeepsValuesAndReplacesNull() {
        assertThat(Texts.nullToEmpty(null)).isEqualTo(Texts.EMPTY).isEmpty();
        assertThat(Texts.nullToEmpty(" a ")).isEqualTo(" a ");
    }

    @Test
    void blankToNullStripsOrReturnsNull() {
        assertThat(Texts.blankToNull(null)).isNull();
        assertThat(Texts.blankToNull(" \t ")).isNull();
        assertThat(Texts.blankToNull("  Kafka ")).isEqualTo("Kafka");
    }
}
