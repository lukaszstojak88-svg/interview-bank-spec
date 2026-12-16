package com.interviewbank.draw.web;

import com.interviewbank.category.service.CategoryService;
import com.interviewbank.common.constant.AppConsts.Attributes;
import com.interviewbank.common.constant.AppConsts.Messages;
import com.interviewbank.common.constant.AppConsts.Paths;
import com.interviewbank.common.constant.AppConsts.Views;
import com.interviewbank.common.exception.ApplicationException;
import com.interviewbank.common.exception.ConflictException;
import com.interviewbank.common.exception.NotFoundException;
import com.interviewbank.common.exception.UnprocessableException;
import com.interviewbank.common.web.FlashMessages;
import com.interviewbank.draw.service.DrawService;
import com.interviewbank.draw.service.export.ExportFormat;
import com.interviewbank.draw.service.export.SetExportService;
import java.util.Locale;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** A saved set (mockup 03): questions with criteria and current content, replacing a question (PRG). */
@Controller
public class SetPageController {

    private final DrawService draws;
    private final CategoryService categories;
    private final FlashMessages flash;
    private final SetExportService exports;

    public SetPageController(DrawService draws, CategoryService categories, FlashMessages flash,
            SetExportService exports) {
        this.draws = draws;
        this.categories = categories;
        this.flash = flash;
        this.exports = exports;
    }

    @GetMapping(Paths.SET)
    public String detail(@PathVariable long id, Model model) {
        model.addAttribute(Attributes.SET, draws.get(id));
        model.addAttribute(Attributes.CATEGORY_NAMES, categories.namesBySlug());
        return Views.SET_DETAIL;
    }

    /** Markdown download; headings in the language of the interface (FR-022). */
    @GetMapping(Paths.SET_EXPORT_MD)
    public ResponseEntity<Object> exportMarkdown(@PathVariable long id, Locale locale) {
        return Downloads.attachment(exports.export(id, ExportFormat.MD, locale));
    }

    @GetMapping(Paths.SET_EXPORT_JSON)
    public ResponseEntity<Object> exportJson(@PathVariable long id, Locale locale) {
        return Downloads.attachment(exports.export(id, ExportFormat.JSON, locale));
    }

    /**
     * Every failure comes back to the set with a message: no replacement, a page that is out of date (the question
     * was already replaced, e.g. after a double click without JavaScript) or a parallel replacement. An unknown set
     * then shows the 404 page.
     */
    @PostMapping(Paths.SET_REPLACE)
    public String replace(@PathVariable long id, @PathVariable long questionId, RedirectAttributes redirect) {
        try {
            draws.replace(id, questionId);
            flash.success(redirect, Messages.SET_REPLACED);
        } catch (UnprocessableException | NotFoundException | ConflictException e) {
            error(redirect, e);
        }
        return Paths.REDIRECT_SETS + id;
    }

    private void error(RedirectAttributes redirect, ApplicationException e) {
        flash.error(redirect, e.getMessageKey(), e.getArgs());
    }
}
