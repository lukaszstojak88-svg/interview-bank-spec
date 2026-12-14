package com.interviewbank.common.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/** Both UI languages define the same, non-empty keys (SC-009). */
class MessagesCompletenessTest {

    @Test
    void polishAndEnglishHaveTheSameKeys() throws IOException {
        Map<String, String> pl = load("messages.properties");
        Map<String, String> en = load("messages_en.properties");

        assertThat(en.keySet()).as("keys missing in EN or extra in EN").isEqualTo(pl.keySet());
    }

    @Test
    void noValueIsEmpty() throws IOException {
        assertThat(load("messages.properties")).allSatisfy((key, value) -> assertThat(value).as(key).isNotBlank());
        assertThat(load("messages_en.properties")).allSatisfy((key, value) -> assertThat(value).as(key).isNotBlank());
    }

    private static Map<String, String> load(String resource) throws IOException {
        Properties properties = new Properties();
        try (InputStream in = MessagesCompletenessTest.class.getClassLoader().getResourceAsStream(resource)) {
            assertThat(in).as(resource).isNotNull();
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        Map<String, String> map = new TreeMap<>();
        properties.forEach((key, value) -> map.put((String) key, (String) value));
        return map;
    }
}
