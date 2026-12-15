package com.interviewbank.category.web;

import com.interviewbank.category.service.CategoryService;
import com.interviewbank.category.web.dto.CategoryResponse;
import com.interviewbank.category.web.form.CategoryForm;
import com.interviewbank.common.exception.ConflictException;
import com.interviewbank.common.web.FlashMessages;
import com.interviewbank.common.web.FormValidator;
import com.interviewbank.common.web.PageResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Category screens: list with counters (mockup 01), add, edit and delete (contracts/mvc-pages.md). */
@Controller
public class CategoryPageController {

    private static final String FORM = "form";
    private static final String REDIRECT_HOME = "redirect:/";
    static final int PAGE_SIZE = 12;

    private final CategoryService categories;
    private final FormValidator validator;
    private final FlashMessages flash;

    public CategoryPageController(CategoryService categories, FormValidator validator, FlashMessages flash) {
        this.categories = categories;
        this.validator = validator;
        this.flash = flash;
    }

    /** Category cards, {@value #PAGE_SIZE} per page; the counters and the total cover active questions only. */
    @GetMapping("/")
    public String index(@RequestParam(defaultValue = "0") int page, Model model) {
        PageResponse<CategoryResponse> categoryPage = categories.page(Math.max(page, 0), PAGE_SIZE);
        model.addAttribute("categories", categoryPage.content());
        model.addAttribute("page", categoryPage);
        model.addAttribute("totalQuestions", categories.countActiveQuestions());
        model.addAttribute("prevUrl", categoryPage.hasPrevious() ? indexUrl(categoryPage.page() - 1) : null);
        model.addAttribute("nextUrl", categoryPage.hasNext() ? indexUrl(categoryPage.page() + 1) : null);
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
