package com.interviewbank.draw.web;

import static com.interviewbank.HtmlAssertions.assertNoMissingMessages;
import static com.interviewbank.HtmlAssertions.attr;
import static com.interviewbank.HtmlAssertions.firstText;
import static com.interviewbank.HtmlAssertions.tags;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.interviewbank.AbstractPostgresIT;
import com.interviewbank.TestDatabase;
import jakarta.servlet.http.Cookie;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Draw form and set screens (mockup 03, contracts/mvc-pages.md, FR-006a, FR-014–FR-020, FR-042). */
@SpringBootTest
@AutoConfigureMockMvc
class DrawPagesIT extends AbstractPostgresIT {

    private static final Cookie ENGLISH = new Cookie("lang", "en");

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    TestDatabase db;

    @BeforeEach
    void setUp() {
        db = new TestDatabase(jdbc);
        db.reset();
    }

    @AfterEach
    void tearDown() {
        db.reset();
    }

    @Test
    void emptyBankExplainsHowToAddQuestions() throws Exception {
        String html = render(get("/draw"));

        assertThat(firstText(html, "h1")).isEqualTo("Losowanie zestawu");
        assertThat(html).contains("Bank pytań jest pusty");
        assertThat(tags(html, "a", "href=\"/questions/new\"")).isNotEmpty();
        assertThat(tags(html, "a", "href=\"/#generate\"")).isNotEmpty();
        assertThat(tags(html, "form", "action=\"/draw\"")).isEmpty();
    }

    @Test
    void formHasAllParametersAndDefaultsToTheInterfaceLanguage() throws Exception {
        db.question("java", "Czym jest JVM?").insert();

        String html = render(get("/draw"));

        assertThat(tags(html, "form", "action=\"/draw\"", "method=\"post\"")).hasSize(1);
        assertThat(html).contains("<fieldset", "Kategorie (domyślnie wszystkie)", "Rozkład trudności");
        assertThat(tags(html, "input", "type=\"checkbox\"", "name=\"categories\"")).hasSize(6);
        assertThat(tags(html, "input", "type=\"checkbox\"", "name=\"categories\"", "value=\"java\"")).hasSize(1);
        assertThat(tags(html, "input", "name=\"totalCount\"")).hasSize(1);
        assertThat(tags(html, "input", "name=\"easy\"")).hasSize(1);
        assertThat(tags(html, "input", "name=\"medium\"")).hasSize(1);
        assertThat(tags(html, "input", "name=\"hard\"")).hasSize(1);
        assertThat(tags(html, "input", "name=\"seed\"")).hasSize(1);
        assertThat(tags(html, "input", "type=\"checkbox\"", "name=\"excludePreviouslyUsed\"")).hasSize(1);
        assertThat(tags(html, "option", "value=\"PL\"", "selected")).hasSize(1);
        assertThat(tags(html, "label", "for=\"totalCount\"")).hasSize(1);
    }

    @Test
    void englishInterfaceDefaultsTheSetLanguageToEnglish() throws Exception {
        db.question("java", "Czym jest JVM?").insert();

        String html = render(get("/draw").cookie(ENGLISH));

        assertThat(firstText(html, "h1")).isEqualTo("Draw a question set");
        assertThat(tags(html, "option", "value=\"EN\"", "selected")).hasSize(1);
    }

    @Test
    void drawRedirectsToTheSavedSet() throws Exception {
        db.question("java", "Czym jest JVM?").insert();
        db.question("java", "Czym jest JIT?").insert();

        MvcResult result = mockMvc.perform(drawForm().param("totalCount", "2").param("seed", "42"))
                .andExpect(status().isFound()).andReturn();

        String location = result.getResponse().getRedirectedUrl();
        assertThat(location).matches("/sets/\\d+");
        long setId = Long.parseLong(location.substring("/sets/".length()));
        assertThat(db.setQuestionIds(setId)).hasSize(2);
        assertThat(jdbc.queryForObject("select seed from question_set where id = ?", Long.class, setId)).isEqualTo(42L);
    }

    @Test
    void warningsOfAShorterSetAreShownOnTheSetPage() throws Exception {
        db.question("java", "Czym jest JVM?").insert();

        MvcResult result = mockMvc.perform(drawForm().param("totalCount", "3"))
                .andExpect(status().isFound()).andReturn();
        String html = render(get(result.getResponse().getRedirectedUrl()).flashAttrs(result.getFlashMap()));

        assertThat(html).contains("Zestaw jest krótszy: 1 z 3 pytań, bo bank ma za mało pasujących pytań.");
    }

    @Test
    void chosenCategoriesDistributionAndLanguageAreUsed() throws Exception {
        db.question("java", "Czym jest JVM?").difficulty("HARD").insert();
        long english = db.question("spring", "What is a bean?").difficulty("HARD").language("EN").insert();
        db.question("spring", "Czym jest bean?").difficulty("HARD").insert();
        db.question("spring", "What is DI?").difficulty("EASY").language("EN").insert();

        MvcResult result = mockMvc.perform(drawForm().param("totalCount", "1").param("categories", "spring")
                        .param("hard", "1").param("language", "EN"))
                .andExpect(status().isFound()).andReturn();

        long setId = Long.parseLong(result.getResponse().getRedirectedUrl().substring("/sets/".length()));
        assertThat(db.setQuestionIds(setId)).containsExactly(english);
    }

    @Test
    void invalidValuesAreShownAtTheFieldsAndKept() throws Exception {
        db.question("java", "Czym jest JVM?").insert();

        String html = render(drawForm().param("totalCount", "51").param("seed", "abc").param("categories", "java"));

        assertThat(html).contains("Popraw zaznaczone pola");
        assertThat(tags(html, "p", "id=\"totalCount-error\"")).hasSize(1);
        assertThat(tags(html, "p", "id=\"seed-error\"")).hasSize(1);
        assertThat(attr(tags(html, "input", "name=\"totalCount\"").getFirst(), "value")).isEqualTo("51");
        assertThat(tags(html, "input", "name=\"categories\"", "value=\"java\"", "checked")).hasSize(1);
        assertThat(jdbc.queryForObject("select count(*) from question_set", Long.class)).isZero();
    }

    @Test
    void distributionThatDoesNotAddUpIsAFieldError() throws Exception {
        db.question("java", "Czym jest JVM?").insert();

        String html = render(drawForm().param("totalCount", "4").param("easy", "1").param("hard", "1"));

        assertThat(tags(html, "p", "id=\"difficultyDistribution-error\"")).hasSize(1);
        assertThat(html).contains("Suma rozkładu trudności musi być równa liczbie pytań.");
    }

    @Test
    void eachCategoryCheckboxIsDirectlyFollowedByItsLabel() throws Exception {
        db.question("java", "Czym jest JVM?").insert();

        String html = render(get("/draw"));

        // the chip is highlighted with input:checked + label, so nothing may stand between them
        Matcher chips = Pattern
                .compile("<input type=\"checkbox\" class=\"choice-input\"[^>]*id=\"(categories\\d+)\"[^>]*>\\s*<label class=\"choice\" for=\"\\1\"")
                .matcher(html);
        int count = 0;
        while (chips.find()) {
            count++;
        }
        assertThat(count).isEqualTo(6);
    }

    @Test
    void noMatchingQuestionIsShownAtTheForm() throws Exception {
        db.question("java", "Czym jest JVM?").insert();

        String html = render(drawForm().param("totalCount", "3").param("language", "EN"));

        assertThat(html).contains(
                "Bank nie zawiera pytań spełniających warunki losowania. Dodaj lub wygeneruj pytania.");
        assertThat(html).as("no field is marked, so no 'correct the marked fields' title")
                .doesNotContain("Popraw zaznaczone pola");
        assertThat(tags(html, "option", "value=\"EN\"", "selected")).hasSize(1);
    }

    @Test
    void setPageShowsQuestionsWithCriteriaCurrentTextAndCategoryName() throws Exception {
        long first = db.question("java", "Czym jest JVM?").difficulty("EASY").timeMinutes(4)
                .lists("[\"kod bajtowy\"]", "[\"myli JVM z JDK\"]", "[\"Czym jest JIT?\"]").insert();
        long second = db.question("testing", "What is a mock?").language("EN").difficulty("HARD").insert();
        long setId = db.insertSet(first, second);
        jdbc.update("update question set text = 'Czym jest maszyna wirtualna Javy?' where id = ?", first);
        jdbc.update("update category set name = 'Java SE' where slug = 'java'");

        String html = render(get("/sets/{id}", setId));

        assertThat(firstText(html, "h1")).isEqualTo("Zestaw #" + setId);
        assertThat(html).contains("Czym jest maszyna wirtualna Javy?", "What is a mock?", "Java SE", "Testowanie");
        assertThat(html).contains("kod bajtowy", "myli JVM z JDK", "Czym jest JIT?", "Dobra odpowiedź zawiera");
        assertThat(html).contains(">Łatwe<", ">Trudne<", "4 min");
        assertThat(tags(html, "li", "data-position=\"1\"")).hasSize(1);
        assertThat(tags(html, "h2", "lang=\"en\"")).hasSize(1);
        assertThat(tags(html, "form", "method=\"post\"",
                "action=\"/sets/" + setId + "/items/" + second + "/replace\"")).hasSize(1);
    }

    @Test
    void setPageIsTranslated() throws Exception {
        long question = db.question("java", "Czym jest JVM?").insert();
        long setId = db.insertSet(question);

        String html = render(get("/sets/{id}", setId).cookie(ENGLISH));

        assertThat(firstText(html, "h1")).isEqualTo("Set #" + setId);
        assertThat(html).contains("Czym jest JVM?", "Replace");
    }

    @Test
    void unknownSetIsNotFound() throws Exception {
        mockMvc.perform(get("/sets/{id}", 999_999)).andExpect(status().isNotFound());
    }

    @Test
    void replaceRedirectsBackWithAMessage() throws Exception {
        long inSet = db.question("java", "Czym jest JVM?").insert();
        long replacement = db.question("java", "Czym jest JIT?").insert();
        long setId = db.insertSet(inSet);

        MvcResult result = mockMvc.perform(post("/sets/{id}/items/{questionId}/replace", setId, inSet))
                .andExpect(redirectedUrl("/sets/" + setId)).andReturn();

        assertThat(db.setQuestionIds(setId)).containsExactly(replacement);
        assertThat(render(get("/sets/{id}", setId).flashAttrs(result.getFlashMap())))
                .contains("Pytanie zostało podmienione.");
    }

    @Test
    void missingReplacementIsShownAsAnError() throws Exception {
        long inSet = db.question("java", "Czym jest JVM?").insert();
        long setId = db.insertSet(inSet);

        MvcResult result = mockMvc.perform(post("/sets/{id}/items/{questionId}/replace", setId, inSet))
                .andExpect(redirectedUrl("/sets/" + setId)).andReturn();

        assertThat(render(get("/sets/{id}", setId).flashAttrs(result.getFlashMap()))).contains(
                "Brak innego pytania z tej samej kategorii, o tej samej trudności i w tym samym języku.");
    }

    @Test
    void replacingAnAlreadyReplacedQuestionComesBackWithAMessage() throws Exception {
        long inSet = db.question("java", "Czym jest JVM?").insert();
        db.question("java", "Czym jest JIT?").insert();
        long setId = db.insertSet(inSet);
        mockMvc.perform(post("/sets/{id}/items/{questionId}/replace", setId, inSet)).andExpect(status().isFound());

        // a second click on the old page (no JavaScript lock) points to a question that is no longer in the set
        MvcResult result = mockMvc.perform(post("/sets/{id}/items/{questionId}/replace", setId, inSet))
                .andExpect(redirectedUrl("/sets/" + setId)).andReturn();

        assertThat(render(get("/sets/{id}", setId).flashAttrs(result.getFlashMap())))
                .contains("Pytanie " + inSet + " nie należy do zestawu " + setId + ".");
    }

    @Test
    void languageOfAQuestionInASetIsReadOnlyOnTheEditPage() throws Exception {
        long inSet = db.question("java", "Czym jest JVM?").insert();
        long outside = db.question("java", "Czym jest JIT?").insert();
        db.insertSet(inSet);

        String locked = render(get("/questions/{id}/edit", inSet));
        assertThat(tags(locked, "select", "name=\"language\"", "disabled")).hasSize(1);
        assertThat(locked).contains("Języka nie można zmienić, bo pytanie należy do zapisanego zestawu.");
        assertThat(tags(render(get("/questions/{id}/edit", outside)), "select", "name=\"language\"", "disabled"))
                .isEmpty();

        String english = render(get("/questions/{id}/edit", inSet).cookie(ENGLISH));
        assertThat(english).contains("the question is in a saved set");
    }

    private static MockHttpServletRequestBuilder drawForm() {
        return post("/draw");
    }

    private String render(RequestBuilder request) throws Exception {
        String html = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertNoMissingMessages(html);
        return html;
    }
}
