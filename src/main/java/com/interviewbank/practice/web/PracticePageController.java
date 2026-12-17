package com.interviewbank.practice.web;

import com.interviewbank.category.service.CategoryService;
import com.interviewbank.common.exception.ApplicationException;
import com.interviewbank.common.exception.ConflictException;
import com.interviewbank.common.exception.NotFoundException;
import com.interviewbank.common.exception.UnprocessableException;
import com.interviewbank.common.i18n.ContentLanguageResolver;
import com.interviewbank.common.ratelimit.ClientIpResolver;
import com.interviewbank.common.web.FlashMessages;
import com.interviewbank.common.web.FormValidator;
import com.interviewbank.common.web.LayoutModelAdvice;
import com.interviewbank.common.web.RequestLog;
import com.interviewbank.draw.web.dto.DrawRequest;
import com.interviewbank.draw.web.form.DrawForm;
import com.interviewbank.practice.service.PracticeService;
import com.interviewbank.practice.service.SessionNotFoundException;
import com.interviewbank.practice.web.dto.SessionStateResponse;
import com.interviewbank.practice.web.dto.StartSessionRequest;
import com.interviewbank.question.Language;
import com.interviewbank.question.service.QuestionService;
import jakarta.servlet.http.HttpServletRequest;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Practice screens (mockups 04–06, contracts/mvc-pages.md): start, one question at a time, its evaluation and the
 * summary, all with Post/Redirect/Get. The question page never contains the criteria or red flags (FR-025). AI
 * errors, "in progress" and the per-IP limit of {@code RateLimitFilter} come back to the question as form
 * messages with the typed answer kept. Session addresses appear only in these pages and their redirects (FR-024a).
 */
@Controller
public class PracticePageController {

    static final String FORM = "form";
    static final String ANSWER_TEXT = "answerText";
    private static final String SESSION = "practice";
    private static final String ITEM = "item";

    private final PracticeService practice;
    private final CategoryService categories;
    private final QuestionService questions;
    private final ContentLanguageResolver languageResolver;
    private final FormValidator validator;
    private final FlashMessages flash;
    private final ClientIpResolver clientIp;

    @SuppressWarnings("java:S107") // collaborators of one screen flow
    public PracticePageController(PracticeService practice, CategoryService categories, QuestionService questions,
            ContentLanguageResolver languageResolver, FormValidator validator, FlashMessages flash,
            ClientIpResolver clientIp) {
        this.practice = practice;
        this.categories = categories;
        this.questions = questions;
        this.languageResolver = languageResolver;
        this.validator = validator;
        this.flash = flash;
        this.clientIp = clientIp;
    }

    @GetMapping("/practice")
    public String start(Model model) {
        DrawForm form = new DrawForm();
        form.setLanguage(Language.valueOf(languageResolver.currentCode()));
        model.addAttribute(FORM, form);
        return startView(model);
    }

    /**
     * A new session on a saved set ({@code questionSetId}, the button on the set page) or on a set drawn with the
     * form's parameters; every submit creates a new session (FR-024). An unknown set shows the 404 page.
     */
    @PostMapping("/practice")
    public String begin(@RequestParam(required = false) @Nullable Long questionSetId,
            @ModelAttribute(FORM) DrawForm form, BindingResult result, Model model) {
        if (questionSetId != null) {
            return redirectToCurrent(practice.start(new StartSessionRequest(questionSetId, null)));
        }
        DrawRequest request = form.toRequest();
        if (!validator.validate(request, result)) {
            return startView(model);
        }
        try {
            return redirectToCurrent(practice.start(new StartSessionRequest(null, request)));
        } catch (UnprocessableException e) {
            RequestLog.handled(e);
            result.reject("no-questions", flash.text(e.getMessageKey(), e.getArgs()));
        } catch (NotFoundException e) {
            RequestLog.handled(e);
            result.rejectValue("categories", "not-found", flash.text(e.getMessageKey(), e.getArgs()));
        }
        return startView(model);
    }

    /** Question {@code n}; an answered or skipped one goes to its evaluation instead. */
    @GetMapping("/practice/{sessionId}/q/{n}")
    public String question(@PathVariable String sessionId, @PathVariable int n, Model model) {
        SessionStateResponse session = practice.state(sessionId);
        SessionStateResponse.Item item = item(session, n);
        if (!item.pending()) {
            return redirect(session, n, "/feedback");
        }
        model.addAttribute(SESSION, session);
        model.addAttribute(ITEM, item);
        if (!model.containsAttribute(ANSWER_TEXT)) {
            model.addAttribute(ANSWER_TEXT, "");
        }
        return "practice/question";
    }

    /**
     * Sends the answer to evaluation (FR-026, FR-027). An empty or too long answer stays on the page with a field
     * error; AI errors and "in progress" come back as form messages; an answer given meanwhile (double submit)
     * leads to its evaluation.
     */
    @PostMapping("/practice/{sessionId}/q/{n}")
    public String answer(@PathVariable String sessionId, @PathVariable int n,
            @RequestParam(name = ANSWER_TEXT, required = false) @Nullable String answerText, Model model,
            RedirectAttributes redirect, HttpServletRequest request) {
        SessionStateResponse session = practice.state(sessionId);
        SessionStateResponse.Item item = item(session, n);
        if (!item.pending()) {
            return redirect(session, n, "/feedback");
        }
        String text = answerText == null ? "" : answerText;
        String error = answerError(text);
        if (error != null) {
            model.addAttribute(SESSION, session);
            model.addAttribute(ITEM, item);
            model.addAttribute(ANSWER_TEXT, text);
            model.addAttribute("answerError", error);
            return "practice/question";
        }
        try {
            practice.answerFor(clientIp.resolve(request), sessionId, item.questionId(), text);
            return redirect(session, n, "/feedback");
        } catch (ConflictException e) {
            RequestLog.handled(e);
            if ("error.practice.already-answered".equals(e.getMessageKey())) {
                return redirect(session, n, "/feedback");
            }
            keepAnswer(redirect, e, text);
        } catch (SessionNotFoundException e) {
            throw e;
        } catch (ApplicationException e) {
            RequestLog.handled(e);
            // AI unavailable (503) or failed (502): nothing was saved, the question can be answered again
            keepAnswer(redirect, e, text);
        }
        return redirect(session, n, "");
    }

    /** Skips question {@code n} (score 0, no AI) and moves on to the next open question or the summary. */
    @PostMapping("/practice/{sessionId}/q/{n}/skip")
    public String skip(@PathVariable String sessionId, @PathVariable int n) {
        SessionStateResponse.Item item = item(practice.state(sessionId), n);
        if (item.pending()) {
            try {
                practice.skip(sessionId, item.questionId());
            } catch (ConflictException e) {
                // answered or skipped meanwhile: just move on
            }
        }
        return redirectToCurrent(practice.state(sessionId));
    }

    @GetMapping("/practice/{sessionId}/q/{n}/feedback")
    public String feedback(@PathVariable String sessionId, @PathVariable int n, Model model) {
        SessionStateResponse session = practice.state(sessionId);
        SessionStateResponse.Item item = item(session, n);
        if (item.pending()) {
            return redirect(session, n, "");
        }
        model.addAttribute(SESSION, session);
        model.addAttribute(ITEM, item);
        return "practice/feedback";
    }

    @GetMapping("/practice/{sessionId}/summary")
    public String summary(@PathVariable String sessionId, Model model) {
        model.addAttribute("summary", practice.summary(sessionId));
        return "practice/summary";
    }

    /** Unknown, expired and malformed session ids all show the same page (FR-024b, research.md D18). */
    @ExceptionHandler(SessionNotFoundException.class)
    ModelAndView sessionNotFound(SessionNotFoundException ex, HttpServletRequest request) {
        RequestLog.handled(HttpStatus.NOT_FOUND, ex);
        return LayoutModelAdvice.errorView("error/session-expired", HttpStatus.NOT_FOUND, request);
    }

    private static SessionStateResponse.Item item(SessionStateResponse session, int n) {
        if (n < 1 || n > session.totalQuestions()) {
            throw new NotFoundException("error.practice.question-not-found", String.valueOf(n));
        }
        return session.item(n);
    }

    private @Nullable String answerError(String text) {
        if (text.isBlank()) {
            return flash.text("validation.practice.answer.blank");
        }
        if (text.length() > 4000) {
            return flash.text("validation.practice.answer.too-long", "4000");
        }
        return null;
    }

    private void keepAnswer(RedirectAttributes redirect, ApplicationException e, String text) {
        flash.formError(redirect, e.getMessageKey(), e.getArgs());
        redirect.addFlashAttribute(ANSWER_TEXT, text);
    }

    private String startView(Model model) {
        model.addAttribute("categories", categories.list());
        model.addAttribute("bankEmpty", questions.bankIsEmpty());
        model.addAttribute("languages", Language.values());
        return "practice/start";
    }

    private static String redirectToCurrent(SessionStateResponse session) {
        Integer current = session.currentPosition();
        return current == null
                ? "redirect:/practice/" + session.id() + "/summary"
                : "redirect:/practice/" + session.id() + "/q/" + current;
    }

    /** Redirects use the id of the loaded session, never the raw path value. */
    private static String redirect(SessionStateResponse session, int n, String suffix) {
        return "redirect:/practice/" + session.id() + "/q/" + n + suffix;
    }
}
