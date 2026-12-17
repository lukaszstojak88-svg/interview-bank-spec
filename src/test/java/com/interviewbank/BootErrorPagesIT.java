package com.interviewbank;

import static com.interviewbank.HtmlAssertions.assertNoMissingMessages;
import static com.interviewbank.HtmlAssertions.attr;
import static com.interviewbank.HtmlAssertions.firstText;
import static com.interviewbank.HtmlAssertions.tags;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Error pages rendered by Spring Boot's error dispatch ({@code templates/error/{status}.html}) for an unknown
 * address and an unhandled exception, in both UI languages, with the language switcher pointing back to the
 * requested address (SC-009, FR-043). MockMvc does not run the error dispatch, so this test uses a real server.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(BootErrorPagesIT.CrashingController.class)
class BootErrorPagesIT extends AbstractPostgresIT {

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    int port;

    @ParameterizedTest
    @CsvSource({
            "/no-such-page, 404, pl, Nie znaleziono strony",
            "/no-such-page, 404, en, Page not found",
            "/test/crash, 500, pl, ",
            "/test/crash, 500, en, "})
    void errorPageIsTranslatedAndKeepsTheSwitcher(String path, int status, String lang, String heading)
            throws Exception {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Cookie", "lang=" + lang).header("Accept", "text/html").GET().build(),
                HttpResponse.BodyHandlers.ofString());
        String html = response.body();

        assertThat(response.statusCode()).isEqualTo(status);
        assertNoMissingMessages(html);
        assertThat(tags(html, "html", "lang=\"" + lang + "\"")).hasSize(1);
        if (heading != null) {
            assertThat(firstText(html, "h1")).isEqualTo(heading);
        }
        assertThat(html).doesNotContain("Whitelabel", "IllegalStateException", "boom-7Kx");
        assertThat(attr(tags(html, "a", "hreflang=\"en\"").getFirst(), "href")).isEqualTo(path + "?lang=en");
        assertThat(attr(tags(html, "a", "hreflang=\"pl\"").getFirst(), "href")).isEqualTo(path + "?lang=pl");
        assertThat(tags(html, "a", "hreflang=\"" + lang + "\"", "aria-current=\"true\"")).hasSize(1);
    }

    /** Fails with an exception no handler maps, so Spring Boot renders {@code error/500}. */
    @Controller
    @TestComponent
    static class CrashingController {

        @GetMapping("/test/crash")
        String crash() {
            throw new IllegalStateException("boom-7Kx");
        }
    }
}
