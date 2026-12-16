package com.interviewbank.draw.web;

import com.interviewbank.category.service.CategoryService;
import com.interviewbank.common.exception.NotFoundException;
import com.interviewbank.common.exception.UnprocessableException;
import com.interviewbank.common.i18n.ContentLanguageResolver;
import com.interviewbank.common.web.FlashMessages;
import com.interviewbank.common.web.FormValidator;
import com.interviewbank.draw.service.DrawService;
import com.interviewbank.draw.web.dto.DrawRequest;
import com.interviewbank.draw.web.dto.QuestionSetResponse;
import com.interviewbank.draw.web.form.DrawForm;
import com.interviewbank.question.Difficulty;
import com.interviewbank.question.Language;
import com.interviewbank.question.service.QuestionService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Draw form (mockup 03): draws a set and redirects to its page, with warnings as flash messages (PRG). */
@Controller
public class DrawPageController {

    private static final String FORM = "form";

    private final DrawService draws;
    private final CategoryService categories;
    private final QuestionService questions;
    private final ContentLanguageResolver languageResolver;
    private final FormValidator validator;
    private final FlashMessages flash;

    public DrawPageController(DrawService draws, CategoryService categories, QuestionService questions,
            ContentLanguageResolver languageResolver, FormValidator validator, FlashMessages flash) {
        this.draws = draws;
        this.categories = categories;
        this.questions = questions;
        this.languageResolver = languageResolver;
        this.validator = validator;
        this.flash = flash;
    }

    @GetMapping("/draw")
    public String form(Model model) {
        DrawForm form = new DrawForm();
        form.setLanguage(Language.valueOf(languageResolver.currentCode()));
        model.addAttribute(FORM, form);
        return view(model);
    }

    @PostMapping("/draw")
    public String draw(@ModelAttribute(FORM) DrawForm form, BindingResult result, Model model,
            RedirectAttributes redirect) {
        DrawRequest request = form.toRequest();
        if (!validator.validate(request, result)) {
            return view(model);
        }
        try {
            QuestionSetResponse set = draws.draw(request);
            set.warnings().forEach(warning -> flash.warningText(redirect, warning));
            return "redirect:/sets/" + set.id();
        } catch (UnprocessableException e) {
            result.reject("no-questions", flash.text(e.getMessageKey(), e.getArgs()));
        } catch (NotFoundException e) {
            result.rejectValue("categories", "not-found", flash.text(e.getMessageKey(), e.getArgs()));
        }
        return view(model);
    }

    private String view(Model model) {
        model.addAttribute("categories", categories.list());
        model.addAttribute("bankEmpty", questions.bankIsEmpty());
        model.addAttribute("difficulties", Difficulty.values());
        model.addAttribute("languages", Language.values());
        return "draw/form";
    }
}
