package com.interviewbank.category.web;

import com.interviewbank.category.service.CategoryService;
import com.interviewbank.category.web.dto.CategoryResponse;
import com.interviewbank.category.web.form.CategoryForm;
import com.interviewbank.category.web.form.GenerateQuestionsForm;
import com.interviewbank.common.exception.ApplicationException;
import com.interviewbank.common.exception.ConflictException;
import com.interviewbank.common.exception.NotFoundException;
import com.interviewbank.common.i18n.ContentLanguageResolver;
import com.interviewbank.common.ratelimit.ClientIpResolver;
import com.interviewbank.common.web.FlashMessages;
import com.interviewbank.common.web.FormValidator;
import com.interviewbank.common.web.PageResponse;
import com.interviewbank.common.web.RequestLog;
import com.interviewbank.question.GenerationDifficulty;
import com.interviewbank.question.Language;
import com.interviewbank.question.Seniority;
import com.interviewbank.question.service.generation.QuestionGenerationService;
import com.interviewbank.question.web.dto.GenerationSummaryResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Category screens: list with counters and the AI generation form (mockup 01), add, edit and delete
 * (contracts/mvc-pages.md).
 */
@Controller
public class CategoryPageController {

    private static final String FORM = "form";
    private static final String GENERATE_FORM = "generateForm";
    private static final String CATEGORY = "category";
    private static final String REDIRECT_HOME = "redirect:/";
    private static final String REDIRECT_GENERATE = "redirect:/#generate";
    static final int PAGE_SIZE = 12;

    private final CategoryService categories;
    private final QuestionGenerationService generation;
    private final ClientIpResolver clientIp;
    private final ContentLanguageResolver languageResolver;
    private final FormValidator validator;
    private final FlashMessages flash;

    @SuppressWarnings("java:S107") // collaborators of the category screens
    public CategoryPageController(CategoryService categories, QuestionGenerationService generation,
            ClientIpResolver clientIp, ContentLanguageResolver languageResolver,
            FormValidator validator, FlashMessages flash) {
        this.categories = categories;
        this.generation = generation;
        this.clientIp = clientIp;
        this.languageResolver = languageResolver;
        this.validator = validator;
        this.flash = flash;
    }

    /**
     * Category cards, {@value #PAGE_SIZE} per page; the counters and the total cover active questions only. The
     * generation form keeps the values of a failed attempt (flash), otherwise its language is the UI language.
     */
    @GetMapping("/")
    public String index(@RequestParam(defaultValue = "0") int page, Model model) {
        if (!model.containsAttribute(GENERATE_FORM)) {
            GenerateQuestionsForm form = new GenerateQuestionsForm();
            form.setLanguage(Language.valueOf(languageResolver.currentCode()));
            model.addAttribute(GENERATE_FORM, form);
        }
        return indexView(page, model);
    }

    /**
     * Generates questions (FR-008–FR-012) and shows the summary next to the form (PRG). Field errors render the
     * screen again; AI errors and the "in progress" lock come back as form messages with the values kept. The
     * per-IP limit is applied by {@code RateLimitFilter} before this method.
     */
    @PostMapping("/categories/generate")
    public String generate(@ModelAttribute(GENERATE_FORM) GenerateQuestionsForm form, BindingResult result,
            Model model, RedirectAttributes redirect, HttpServletRequest request) {
        if (form.getCategory().isEmpty()) {
            result.rejectValue(CATEGORY, "required", flash.text("jakarta.validation.constraints.NotBlank.message"));
        }
        if (!validator.validate(form.toRequest(), result)) {
            return indexView(0, model);
        }
        String slug = form.getCategory();
        String ip = clientIp.resolve(request);
        long started = System.nanoTime();
        try {
            GenerationSummaryResponse summary = generation.generateFor(ip, slug, form.toRequest());
            long seconds = Math.round((System.nanoTime() - started) / (double) TimeUnit.SECONDS.toNanos(1));
            redirect.addFlashAttribute("generation", new GenerationOutcome(categories.get(slug).name(),
                    summary.requested(), summary.added(), summary.skippedDuplicates(), summary.rejected(), seconds));
        } catch (NotFoundException e) {
            RequestLog.handled(e);
            result.rejectValue(CATEGORY, "not-found", flash.text(e.getMessageKey(), e.getArgs()));
            return indexView(0, model);
        } catch (ApplicationException e) {
            RequestLog.handled(e);
            // AI unavailable or failed (503/502) and generation already in progress (409)
            flash.formError(redirect, e.getMessageKey(), e.getArgs());
            redirect.addFlashAttribute(GENERATE_FORM, form);
        }
        return REDIRECT_GENERATE;
    }

    private String indexView(int page, Model model) {
        PageResponse<CategoryResponse> categoryPage = categories.page(Math.max(page, 0), PAGE_SIZE);
        model.addAttribute("categories", categoryPage.content());
        model.addAttribute("page", categoryPage);
        model.addAttribute("totalQuestions", categories.countActiveQuestions());
        model.addAttribute("prevUrl", categoryPage.hasPrevious() ? indexUrl(categoryPage.page() - 1) : null);
        model.addAttribute("nextUrl", categoryPage.hasNext() ? indexUrl(categoryPage.page() + 1) : null);
        model.addAttribute("allCategories", categories.list());
        model.addAttribute("generationDifficulties", GenerationDifficulty.values());
        model.addAttribute("seniorities", Seniority.values());
        model.addAttribute("languages", Language.values());
        return "categories/index";
    }

    private static String indexUrl(int page) {
        return page == 0 ? "/" : "/?page=" + page;
    }

    @GetMapping("/categories/new")
    public String newForm(Model model) {
        model.addAttribute(FORM, new CategoryForm());
        return "categories/new";
    }

    @PostMapping("/categories")
    public String create(@ModelAttribute(FORM) CategoryForm form, BindingResult result, RedirectAttributes redirect) {
        if (!validator.validate(form.toCreateRequest(), result)) {
            return "categories/new";
        }
        try {
            CategoryResponse created = categories.create(form.toCreateRequest());
            flash.success(redirect, "category.created", created.name());
            return REDIRECT_HOME;
        } catch (ConflictException e) {
            RequestLog.handled(e);
            result.rejectValue("slug", "duplicate", flash.text(e.getMessageKey(), e.getArgs()));
            return "categories/new";
        }
    }

    @GetMapping("/categories/{slug}/edit")
    public String editForm(@PathVariable String slug, Model model) {
        model.addAttribute(FORM, CategoryForm.of(categories.get(slug)));
        return editView(slug, model);
    }

    @PostMapping("/categories/{slug}/edit")
    public String update(@PathVariable String slug, @ModelAttribute(FORM) CategoryForm form, BindingResult result,
            Model model, RedirectAttributes redirect) {
        form.setSlug(slug);
        if (!validator.validate(form.toUpdateRequest(), result)) {
            return editView(slug, model);
        }
        CategoryResponse updated = categories.update(slug, form.toUpdateRequest());
        flash.success(redirect, "category.updated", updated.name());
        return REDIRECT_HOME;
    }

    @PostMapping("/categories/{slug}/delete")
    public String delete(@PathVariable String slug, RedirectAttributes redirect) {
        try {
            CategoryResponse deleted = categories.delete(slug);
            flash.success(redirect, "category.deleted", deleted.name());
            return REDIRECT_HOME;
        } catch (ConflictException e) {
            RequestLog.handled(e);
            flash.error(redirect, e.getMessageKey(), e.getArgs());
            return "redirect:/categories/{slug}/edit";
        }
    }

    private String editView(String slug, Model model) {
        model.addAttribute("slug", slug);
        model.addAttribute("canDelete", categories.canDelete(slug));
        return "categories/edit";
    }
}
