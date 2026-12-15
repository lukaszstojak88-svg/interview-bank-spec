package com.interviewbank.category.web;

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

/** Category screens: list (mockup 01), add, edit, delete (contracts/mvc-pages.md, FR-002, FR-004, FR-042). */
@SpringBootTest
@AutoConfigureMockMvc
class CategoryPagesIT extends AbstractPostgresIT {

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
    void emptyBankShowsSeededCategoriesAndExplainsWhatToDo() throws Exception {
        String html = render(get("/"));

        assertThat(firstText(html, "h1")).isEqualTo("Kategorie");
        assertThat(html).contains("Java", "Spring", "SQL / PostgreSQL", "JPA / Hibernate", "Testowanie", "Architektura");
        assertThat(html).contains("Bank pytań jest pusty");
        assertThat(tags(html, "a", "href=\"/questions/new\"")).isNotEmpty();
        assertThat(tags(html, "a", "href=\"/#generate\"")).isNotEmpty();
        assertThat(tags(html, "a", "href=\"/categories/new\"")).hasSize(1);
        assertThat(tags(html, "a", "href=\"/categories/java/edit\"")).hasSize(1);
        assertThat(tags(html, "a", "aria-current=\"page\"").getFirst()).contains("href=\"/\"");
    }

    @Test
    void showsActiveQuestionCountsAndDifficultyAsText() throws Exception {
        db.question("java", "Pytanie łatwe").difficulty("EASY").insert();
        db.question("java", "Pytanie trudne pierwsze").difficulty("HARD").insert();
        db.question("java", "Pytanie trudne drugie").difficulty("HARD").insert();
        db.question("java", "Pytanie wycofane").difficulty("MEDIUM").inactive().insert();

        String html = render(get("/"));
        String javaCard = card(html, "java");

        assertThat(javaCard).contains("Pytania: 3", "Łatwe 1", "Średnie 0", "Trudne 2");
        assertThat(tags(javaCard, "a", "href=\"/questions?category=java\"")).hasSize(1);
        assertThat(card(html, "spring")).contains("Pytania: 0");
        assertThat(html).doesNotContain("Bank pytań jest pusty");
        assertThat(html).contains("Pytania w banku: 3");
    }

    @Test
    void pagesCategoriesTwelvePerPage() throws Exception {
        for (int i = 1; i <= 10; i++) {
            db.insertCategory("extra-%02d".formatted(i), "Dodatkowa %02d".formatted(i));
        }
        db.question("extra-10", "Pytanie w ostatniej kategorii").difficulty("HARD").insert();

        String first = render(get("/"));
        assertThat(tags(first, "li", "data-category=")).hasSize(12);
        assertThat(first).contains("Strona 1 z 2", "Pytania w banku: 1");
        assertThat(attr(tags(first, "a", "rel=\"next\"").getFirst(), "href")).isEqualTo("/?page=1");

        String second = render(get("/").param("page", "1"));
        assertThat(tags(second, "li", "data-category=")).hasSize(4);
        assertThat(card(second, "extra-10")).contains("Pytania: 1", "Trudne 1");
        assertThat(attr(tags(second, "a", "rel=\"prev\"").getFirst(), "href")).isEqualTo("/");
        assertThat(tags(render(get("/").param("page", "-3")), "li", "data-category=")).hasSize(12);
    }

    @Test
    void rendersInEnglish() throws Exception {
        String html = render(get("/").cookie(new Cookie("lang", "en")));

        assertThat(firstText(html, "h1")).isEqualTo("Categories");
        assertThat(html).contains("Add category", "The question bank is empty", "Testowanie");
    }

    @Test
    void newCategoryFormRendersInBothLanguages() throws Exception {
        String pl = render(get("/categories/new"));
        assertThat(firstText(pl, "h1")).isEqualTo("Nowa kategoria");
        assertThat(tags(pl, "input", "name=\"slug\"")).hasSize(1);
        assertThat(tags(pl, "label", "for=\"slug\"")).hasSize(1);
        assertThat(tags(pl, "form", "method=\"post\"", "action=\"/categories\"")).hasSize(1);

        String en = render(get("/categories/new").cookie(new Cookie("lang", "en")));
        assertThat(firstText(en, "h1")).isEqualTo("New category");
    }

    @Test
    void createsACategoryAndRedirects() throws Exception {
        MvcResult result = mockMvc.perform(post("/categories")
                        .param("slug", "kafka").param("name", "Kafka").param("description", "Kolejki"))
                .andExpect(status().isFound())
                .andExpect(redirectedUrl("/"))
                .andReturn();

        assertThat(flash(result)).contains("Dodano kategorię „Kafka”.");
        assertThat(jdbc.queryForObject("select name from category where slug = 'kafka'", String.class))
                .isEqualTo("Kafka");
        assertThat(render(get("/"))).contains("Kafka");
    }

    @Test
    void invalidFormKeepsValuesAndShowsFieldErrors() throws Exception {
        String html = render(post("/categories").param("slug", "Kafka Streams").param("name", ""));

        assertThat(html).contains("Popraw zaznaczone pola");
        assertThat(attr(tags(html, "input", "name=\"slug\"").getFirst(), "value")).isEqualTo("Kafka Streams");
        assertThat(tags(html, "p", "id=\"slug-error\"")).hasSize(1);
        assertThat(tags(html, "p", "id=\"name-error\"")).hasSize(1);
        assertThat(tags(html, "input", "name=\"slug\"", "aria-invalid=\"true\"")).hasSize(1);
        assertThat(tags(html, "input", "name=\"slug\"", "aria-describedby=\"slug-hint slug-error\"")).hasSize(1);
        assertThat(tags(html, "input", "name=\"name\"", "aria-describedby=\"name-error\"")).hasSize(1);
    }

    @Test
    void duplicateSlugIsAFieldError() throws Exception {
        String html = render(post("/categories").param("slug", "java").param("name", "Java 2"));

        assertThat(html).contains("Kategoria o identyfikatorze „java” już istnieje.");
        assertThat(jdbc.queryForObject("select count(*) from category where slug = 'java'", Long.class)).isEqualTo(1);
    }

    @Test
    void editFormHasReadOnlySlugAndDeleteButtonForAnEmptyCategory() throws Exception {
        db.insertCategory("kafka", "Kafka");

        String html = render(get("/categories/kafka/edit"));

        assertThat(firstText(html, "h1")).isEqualTo("Edycja kategorii");
        assertThat(tags(html, "input", "name=\"slug\"", "readonly")).hasSize(1);
        assertThat(attr(tags(html, "input", "name=\"name\"").getFirst(), "value")).isEqualTo("Kafka");
        assertThat(tags(html, "form", "action=\"/categories/kafka/delete\"")).hasSize(1);
    }

    @Test
    void categoryWithOnlyWithdrawnQuestionsCountsZeroAndCannotBeDeleted() throws Exception {
        db.insertCategory("kafka", "Kafka");
        db.question("kafka", "Czym jest partycja?").inactive().insert();

        assertThat(card(render(get("/")), "kafka")).contains("Pytania: 0");
        String edit = render(get("/categories/kafka/edit"));
        assertThat(tags(edit, "form", "action=\"/categories/kafka/delete\"")).isEmpty();
        assertThat(edit).contains("Kategorii nie można usunąć, bo zawiera pytania (także wycofane).");
    }

    @Test
    void savesANewNameAndKeepsTheSlug() throws Exception {
        db.insertCategory("kafka", "Kafka");

        MvcResult result = mockMvc.perform(post("/categories/kafka/edit")
                        .param("slug", "other").param("name", "Apache Kafka").param("description", ""))
                .andExpect(redirectedUrl("/"))
                .andReturn();

        assertThat(flash(result)).contains("Zapisano kategorię „Apache Kafka”.");
        assertThat(jdbc.queryForObject("select name from category where slug = 'kafka'", String.class))
                .isEqualTo("Apache Kafka");
        assertThat(jdbc.queryForObject("select description from category where slug = 'kafka'", String.class))
                .isNull();
    }

    @Test
    void editWithAnEmptyNameShowsAFieldError() throws Exception {
        db.insertCategory("kafka", "Kafka");

        String html = render(post("/categories/kafka/edit").param("name", " "));

        assertThat(tags(html, "p", "id=\"name-error\"")).hasSize(1);
        assertThat(attr(tags(html, "input", "name=\"slug\"").getFirst(), "value")).isEqualTo("kafka");
    }

    @Test
    void deletesAnEmptyCategory() throws Exception {
        db.insertCategory("kafka", "Kafka");

        MvcResult result = mockMvc.perform(post("/categories/kafka/delete"))
                .andExpect(redirectedUrl("/"))
                .andReturn();

        assertThat(flash(result)).contains("Usunięto kategorię „Kafka”.");
        assertThat(jdbc.queryForObject("select count(*) from category where slug = 'kafka'", Long.class)).isZero();
    }

    @Test
    void deletingACategoryWithQuestionsShowsAMessage() throws Exception {
        db.insertCategory("kafka", "Kafka");
        db.question("kafka", "Czym jest partycja?").insert();

        MvcResult result = mockMvc.perform(post("/categories/kafka/delete").cookie(new Cookie("lang", "en")))
                .andExpect(redirectedUrl("/categories/kafka/edit"))
                .andReturn();

        assertThat(flash(result)).contains(
                "Category “kafka” still has questions (including withdrawn ones) and cannot be deleted.");
        assertThat(jdbc.queryForObject("select count(*) from category where slug = 'kafka'", Long.class)).isEqualTo(1);
    }

    @Test
    void editingAMissingCategoryShowsTheNotFoundPage() throws Exception {
        String html = mockMvc.perform(get("/categories/nope/edit"))
                .andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString();

        assertThat(html).contains("Nie znaleziono kategorii „nope”.");
    }

    @Test
    void editFormRendersInEnglish() throws Exception {
        db.insertCategory("kafka", "Kafka");

        String html = render(get("/categories/kafka/edit").cookie(new Cookie("lang", "en")));

        assertThat(firstText(html, "h1")).isEqualTo("Edit category");
        assertThat(html).contains("Delete category");
    }

    private String render(RequestBuilder request) throws Exception {
        String html = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertNoMissingMessages(html);
        return html;
    }

    /** HTML of the category card marked with {@code data-category="slug"}. */
    private static String card(String html, String slug) {
        int start = html.indexOf("data-category=\"" + slug + "\"");
        assertThat(start).as("card %s", slug).isPositive();
        int end = html.indexOf("data-category=", start + 1);
        return html.substring(start, end < 0 ? html.length() : end);
    }

    private static String flash(MvcResult result) {
        return String.valueOf(result.getFlashMap().get("flashMessages"));
    }
}
