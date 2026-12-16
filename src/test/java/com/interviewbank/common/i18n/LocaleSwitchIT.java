package com.interviewbank.common.i18n;

import static com.interviewbank.HtmlAssertions.assertNoMissingMessages;
import static com.interviewbank.HtmlAssertions.attr;
import static com.interviewbank.HtmlAssertions.firstText;
import static com.interviewbank.HtmlAssertions.htmlLang;
import static com.interviewbank.HtmlAssertions.tags;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewbank.AbstractPostgresIT;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;

/** UI language switching via ?lang= and the lang cookie, without JavaScript (FR-043). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(LocaleSwitchIT.ProbeController.class)
class LocaleSwitchIT extends AbstractPostgresIT {

    @Autowired
    MockMvc mockMvc;

    @Test
    void firstVisitIsPolishEvenWithEnglishAcceptLanguage() throws Exception {
        String html = render(get("/test/lang-probe").header(HttpHeaders.ACCEPT_LANGUAGE, "en-US,en;q=0.9"));

        assertThat(htmlLang(html)).isEqualTo("pl");
        assertThat(firstText(html, "h1")).isEqualTo("Nie znaleziono strony");
    }

    @Test
    void langParameterSetsCookieAndRendersEnglish() throws Exception {
        String html = mockMvc.perform(get("/test/lang-probe").param("lang", "en"))
                .andExpect(status().isOk())
                .andExpect(cookie().value("lang", "en"))
                .andExpect(cookie().maxAge("lang", 365 * 24 * 60 * 60))
                .andReturn().getResponse().getContentAsString();

        assertThat(htmlLang(html)).isEqualTo("en");
        assertThat(firstText(html, "h1")).isEqualTo("Page not found");
        assertNoMissingMessages(html);
    }

    @Test
    void cookieKeepsTheChosenLanguage() throws Exception {
        String html = render(get("/test/lang-probe").cookie(new Cookie("lang", "en")));

        assertThat(htmlLang(html)).isEqualTo("en");
        assertThat(tags(html, "a", "hreflang=\"en\"", "aria-current=\"true\"")).hasSize(1);
        assertThat(tags(html, "a", "hreflang=\"pl\"", "aria-current")).isEmpty();
    }

    @Test
    void unsupportedLanguageFallsBackToPolish() throws Exception {
        String html = render(get("/test/lang-probe").param("lang", "de"));

        assertThat(htmlLang(html)).isEqualTo("pl");
    }

    @Test
    void switcherLinksKeepPathAndQueryParameters() throws Exception {
        String html = render(get("/test/lang-probe?category=java&page=2"));

        assertThat(attr(tags(html, "a", "hreflang=\"en\"").getFirst(), "href"))
                .isEqualTo("/test/lang-probe?category=java&page=2&lang=en");
        assertThat(attr(tags(html, "a", "hreflang=\"pl\"").getFirst(), "href"))
                .isEqualTo("/test/lang-probe?category=java&page=2&lang=pl");
        assertThat(tags(html, "a", "hreflang=\"pl\"", "aria-current=\"true\"")).hasSize(1);
        int start = html.indexOf("<nav class=\"lang-switcher\"");
        String switcher = html.substring(start, html.indexOf("</nav>", start));
        assertThat(switcher).as("switcher works without JavaScript")
                .doesNotContain("<script").doesNotContainPattern("\\son[a-z]+=");
        // the layout loads only optional extras (submit-button lock of AI forms, FR-012; print button, FR-023;
        // answer length counter, FR-026),
        // none of them for the switcher
        assertThat(tags(html, "script")).extracting(tag -> attr(tag, "src"))
                .containsExactlyInAnyOrder("/js/submit-lock.js", "/js/print.js", "/js/char-counter.js");
    }

    @Test
    void switcherReplacesAnExistingLangParameter() throws Exception {
        String html = render(get("/test/lang-probe?lang=en&q=proxy"));

        assertThat(attr(tags(html, "a", "hreflang=\"pl\"").getFirst(), "href"))
                .isEqualTo("/test/lang-probe?q=proxy&lang=pl");
    }

    private String render(RequestBuilder request) throws Exception {
        String html = mockMvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertNoMissingMessages(html);
        return html;
    }

    /** Renders a page with the shared layout; real pages arrive with the user stories. */
    @Controller
    static class ProbeController {

        @GetMapping("/test/lang-probe")
        String probe() {
            return "error/404";
        }
    }
}
