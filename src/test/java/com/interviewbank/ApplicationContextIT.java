package com.interviewbank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Verifies the stack risks from research.md section 1: Boot 4 context with Jackson 3 next to the
 * Jackson 2 used by anthropic-java, Testcontainers 2.x and springdoc 3.x.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApplicationContextIT extends AbstractPostgresIT {

    @Autowired
    MockMvc mockMvc;

    @Test
    void contextStartsAndServesOpenApiDocs() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists());
    }

    @Test
    void anthropicClientBuildsNextToBootJackson() {
        AnthropicClient client = AnthropicOkHttpClient.builder().apiKey("test-key").build();
        try {
            assertThat(client.messages()).isNotNull();
        } finally {
            client.close();
        }
    }
}
