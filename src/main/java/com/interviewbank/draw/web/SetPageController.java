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
import com.interviewbank.common.web.PageResponse;
import com.interviewbank.common.web.RequestLog;
import com.interviewbank.draw.service.DrawService;
import com.interviewbank.draw.service.export.ExportFormat;
import com.interviewbank.draw.service.export.SetExportService;
import com.interviewbank.draw.web.dto.QuestionSetSummary;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Saved sets: the list (newest first, no mockup) and one set (mockup 03) with questions, criteria and current
 * content, replacing a question (PRG) and downloads.
 */
@Controller
public class SetPageController {

    static final int PAGE_SIZE = 20;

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

    /** An invalid or negative page number shows the first page, like the other lists. */
    @GetMapping(Paths.SETS)
    public String list(@RequestParam(required = false) @Nullable String page, Model model) {
        PageResponse<QuestionSetSummary> sets = draws.list(pageNumber(page), PAGE_SIZE);
        model.addAttribute(Attributes.PAGE, sets);
        model.addAttribute(Attributes.PREV_URL, sets.hasPrevious() ? listUrl(sets.page() - 1) : null);
        model.addAttribute(Attributes.NEXT_URL, sets.hasNext() ? listUrl(sets.page() + 1) : null);
        return Views.SET_LIST;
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
            RequestLog.handled(e);
            error(redirect, e);
        }
        return Paths.REDIRECT_SETS + id;
    }

    private static int pageNumber(@Nullable String value) {
        try {
            return value == null ? 0 : Math.max(0, Integer.parseInt(value.strip()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String listUrl(int page) {
        return page == 0 ? Paths.SETS : Paths.SETS + "?page=" + page;
    }

    private void error(RedirectAttributes redirect, ApplicationException e) {
        flash.error(redirect, e.getMessageKey(), e.getArgs());
    }
}
