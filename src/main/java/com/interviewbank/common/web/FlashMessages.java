package com.interviewbank.common.web;

import java.util.ArrayList;
import java.util.List;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Adds messages shown after a Post/Redirect/Get round trip ({@code fragments/flash.html}).
 * Texts are resolved in the language of the POST request. Page messages ({@link #ATTRIBUTE}) appear at the top of
 * the page; form messages ({@link #FORM_ATTRIBUTE}) appear next to the form of an AI operation (generation,
 * answer evaluation), where its errors, the "in progress" lock and the rate limit are reported.
 */
@Component
public class FlashMessages {

    public static final String ATTRIBUTE = "flashMessages";
    public static final String FORM_ATTRIBUTE = "formMessages";

    public enum Level { SUCCESS, WARNING, ERROR }

    public record FlashMessage(Level level, String text) {

        public String cssClass() {
            return switch (level) {
                case SUCCESS -> "flash";
                case WARNING -> "flash flash-warning";
                case ERROR -> "flash flash-error";
            };
        }
    }

    private final MessageSource messages;

    public FlashMessages(MessageSource messages) {
        this.messages = messages;
    }

    public void success(RedirectAttributes attributes, String key, Object... args) {
        add(attributes, ATTRIBUTE, Level.SUCCESS, key, args);
    }

    public void warning(RedirectAttributes attributes, String key, Object... args) {
        add(attributes, ATTRIBUTE, Level.WARNING, key, args);
    }

    public void error(RedirectAttributes attributes, String key, Object... args) {
        add(attributes, ATTRIBUTE, Level.ERROR, key, args);
    }

    /** A warning whose text is already resolved in the request language. */
    public void warningText(RedirectAttributes attributes, String text) {
        addText(attributes, ATTRIBUTE, Level.WARNING, text);
    }

    /** An error shown next to the form of an AI operation. */
    public void formError(RedirectAttributes attributes, String key, Object... args) {
        add(attributes, FORM_ATTRIBUTE, Level.ERROR, key, args);
    }

    public String text(String key, Object... args) {
        return messages.getMessage(key, args, LocaleContextHolder.getLocale());
    }

    private void add(RedirectAttributes attributes, String attribute, Level level, String key, Object... args) {
        addText(attributes, attribute, level, text(key, args));
    }

    @SuppressWarnings("unchecked")
    private static void addText(RedirectAttributes attributes, String attribute, Level level, String text) {
        List<FlashMessage> list = (List<FlashMessage>) attributes.getFlashAttributes().get(attribute);
        if (list == null) {
            list = new ArrayList<>();
            attributes.addFlashAttribute(attribute, list);
        }
        list.add(new FlashMessage(level, text));
    }
}
