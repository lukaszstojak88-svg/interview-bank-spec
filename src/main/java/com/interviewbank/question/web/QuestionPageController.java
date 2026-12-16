package com.interviewbank.question.web;

import com.interviewbank.category.service.CategoryService;
import com.interviewbank.category.web.dto.CategoryResponse;
import com.interviewbank.common.exception.ConflictException;
import com.interviewbank.common.exception.NotFoundException;
import com.interviewbank.common.i18n.ContentLanguageResolver;
import com.interviewbank.common.web.FlashMessages;
import com.interviewbank.common.web.FormValidator;
import com.interviewbank.common.web.PageResponse;
import com.interviewbank.common.web.RequestLog;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import com.interviewbank.question.service.QuestionService;
import com.interviewbank.question.web.dto.QuestionFilter;
import com.interviewbank.question.web.dto.QuestionResponse;
import com.interviewbank.question.web.form.QuestionForm;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

/** Question bank screens: list (mockup 02), add, edit, withdraw and restore (contracts/mvc-pages.md). */
@Controller
public class QuestionPageController {

    private static final String LIST_PATH = "/questions";
    private static final String FORM = "form";

    private final QuestionService questions;
    private final CategoryService categories;
    private final ContentLanguageResolver languageResolver;
    private final FormValidator validator;
    private final FlashMessages flash;

    public QuestionPageController(QuestionService questions, CategoryService categories,
            ContentLanguageResolver languageResolver, FormValidator validator, FlashMessages flash) {
        this.questions = questions;
        this.categories = categories;
        this.languageResolver = languageResolver;
        this.validator = validator;
        this.flash = flash;
    }

    /** Invalid filter or paging values (e.g. an unknown difficulty, page -1) are ignored, not shown as errors. */
    @GetMapping(LIST_PATH)
    public String list(@ModelAttribute("filter") QuestionFilter filter, BindingResult ignored, Model model) {
        QuestionFilter safe = withoutInvalid(filter);
        PageResponse<QuestionResponse> page = questions.search(safe);
        model.addAttribute("filter", safe);
        model.addAttribute("page", page);
        model.addAttribute("bankEmpty", page.content().isEmpty() && questions.bankIsEmpty());
        model.addAttribute("currentUrl", listUrl(safe, safe.pageOrDefault()));
        model.addAttribute("prevUrl", page.hasPrevious() ? listUrl(safe, page.page() - 1) : null);
        model.addAttribute("nextUrl", page.hasNext() ? listUrl(safe, page.page() + 1) : null);
        addCategories(model);
        return "questions/list";
    }

    @GetMapping("/questions/new")
    public String newForm(@RequestParam(required = false) @Nullable String category, Model model) {
        QuestionForm form = new QuestionForm();
        form.setCategory(category);
        form.setLanguage(Language.valueOf(languageResolver.currentCode()));
        model.addAttribute(FORM, form);
        return newView(model);
    }

    @PostMapping(LIST_PATH)
    public String create(@ModelAttribute(FORM) QuestionForm form, BindingResult result, Model model,
            RedirectAttributes redirect) {
        if (!validator.validate(form.toCreateRequest(), result)) {
            return newView(model);
        }
        try {
            QuestionResponse created = questions.create(form.toCreateRequest());
            flash.success(redirect, "question.created");
            return redirectToCategory(created);
        } catch (ConflictException e) {
            RequestLog.handled(e);
            result.rejectValue("text", "duplicate", flash.text(e.getMessageKey(), e.getArgs()));
        } catch (NotFoundException e) {
            RequestLog.handled(e);
            result.rejectValue("category", "not-found", flash.text(e.getMessageKey(), e.getArgs()));
        }
        return newView(model);
    }

    @GetMapping("/questions/{id}/edit")
    public String editForm(@PathVariable long id, Model model) {
        QuestionResponse question = questions.get(id);
        model.addAttribute(FORM, QuestionForm.of(question));
        return editView(question, model);
    }

    @PostMapping("/questions/{id}/edit")
    public String update(@PathVariable long id, @ModelAttribute(FORM) QuestionForm form, BindingResult result,
            Model model, RedirectAttributes redirect) {
        QuestionResponse current = questions.get(id);
        form.setCategory(current.category());
        if (questions.isLanguageLocked(id)) {
            form.setLanguage(current.language());
        }
        if (!validator.validate(form.toUpdateRequest(), result)) {
            return editView(current, model);
        }
        try {
            QuestionResponse updated = questions.update(id, form.toUpdateRequest());
            flash.success(redirect, "question.updated");
            return redirectToCategory(updated);
        } catch (ConflictException e) {
            RequestLog.handled(e);
            result.rejectValue("text", "duplicate", flash.text(e.getMessageKey(), e.getArgs()));
            return editView(current, model);
        }
    }

    @PostMapping("/questions/{id}/withdraw")
    public String withdraw(@PathVariable long id, @RequestParam(required = false) @Nullable String returnTo,
            RedirectAttributes redirect) {
        questions.withdraw(id);
        flash.success(redirect, "question.withdrawn");
        return "redirect:" + safeReturnTo(returnTo);
    }

    @PostMapping("/questions/{id}/restore")
    public String restore(@PathVariable long id, @RequestParam(required = false) @Nullable String returnTo,
            RedirectAttributes redirect) {
        questions.restore(id);
        flash.success(redirect, "question.restored");
        return "redirect:" + safeReturnTo(returnTo);
    }

    private String newView(Model model) {
        addCategories(model);
        return "questions/new";
    }

    private String editView(QuestionResponse question, Model model) {
        addCategories(model);
        model.addAttribute("question", question);
        model.addAttribute("languageLocked", questions.isLanguageLocked(question.id()));
        return "questions/edit";
    }

    /** Categories, their names by slug and the enum values used by filters and forms. */
    private void addCategories(Model model) {
        List<CategoryResponse> list = categories.list();
        Map<String, String> names = new LinkedHashMap<>();
        list.forEach(category -> names.put(category.slug(), category.name()));
        model.addAttribute("categories", list);
        model.addAttribute("categoryNames", names);
        model.addAttribute("difficulties", Difficulty.values());
        model.addAttribute("languages", Language.values());
    }

    private static String redirectToCategory(QuestionResponse question) {
        return "redirect:" + UriComponentsBuilder.fromPath(LIST_PATH)
                .queryParam("category", question.category()).build().encode().toUriString();
    }

    /**
     * Address of the list with the same filters and page size; used for paging and to come back after
     * withdraw/restore. Values go in as URI variables, so they are fully encoded ({@code C++} becomes
     * {@code C%2B%2B}, not a space).
     */
    static String listUrl(QuestionFilter filter, int page) {
        UriComponentsBuilder url = UriComponentsBuilder.fromPath(LIST_PATH);
        Map<String, Object> values = new LinkedHashMap<>();
        addParam(url, values, "category", filter.categoryOrNull());
        addParam(url, values, "difficulty", filter.difficulty());
        addParam(url, values, "q", filter.phraseOrNull());
        addParam(url, values, "language", filter.language());
        addParam(url, values, "includeInactive", filter.showInactive() ? true : null);
        addParam(url, values, "size", filter.sizeOrDefault() == QuestionFilter.DEFAULT_SIZE ? null : filter.size());
        addParam(url, values, "page", page > 0 ? page : null);
        return url.encode().buildAndExpand(values).toUriString();
    }

    private static void addParam(UriComponentsBuilder url, Map<String, Object> values, String name,
            @Nullable Object value) {
        if (value != null) {
            url.queryParam(name, "{" + name + "}");
            values.put(name, value);
        }
    }

    /**
     * Only local addresses of the bank list are accepted, so the parameter cannot redirect elsewhere. Braces
     * are refused too: the redirect would read them as URI template variables.
     */
    static String safeReturnTo(@Nullable String returnTo) {
        if (returnTo == null || !returnTo.startsWith(LIST_PATH)) {
            return LIST_PATH;
        }
        String rest = returnTo.substring(LIST_PATH.length());
        boolean local = rest.isEmpty() || rest.startsWith("?");
        boolean plain = returnTo.chars().noneMatch(c -> c == '\\' || c == '\r' || c == '\n' || c == '{' || c == '}');
        return local && plain ? returnTo : LIST_PATH;
    }

    private static QuestionFilter withoutInvalid(QuestionFilter filter) {
        int size = filter.sizeOrDefault();
        return new QuestionFilter(filter.category(), filter.difficulty(), filter.q(), filter.language(),
                filter.includeInactive(), filter.page() == null || filter.page() < 0 ? null : filter.page(),
                size < 1 || size > 100 ? null : filter.size());
    }
}
