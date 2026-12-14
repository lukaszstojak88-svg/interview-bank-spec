package com.interviewbank.common.web;

import java.util.ArrayList;
import java.util.List;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Adds messages shown after a Post/Redirect/Get round trip ({@code fragments/flash.html}).
 * Texts are resolved in the language of the POST request.
 */
@Component
public class FlashMessages {

    public static final String ATTRIBUTE = "flashMessages";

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
        add(attributes, Level.SUCCESS, key, args);
    }

    public void warning(RedirectAttributes attributes, String key, Object... args) {
        add(attributes, Level.WARNING, key, args);
    }

    public void error(RedirectAttributes attributes, String key, Object... args) {
        add(attributes, Level.ERROR, key, args);
    }

    public String text(String key, Object... args) {
        return messages.getMessage(key, args, LocaleContextHolder.getLocale());
    }

    @SuppressWarnings("unchecked")
    private void add(RedirectAttributes attributes, Level level, String key, Object... args) {
        List<FlashMessage> list = (List<FlashMessage>) attributes.getFlashAttributes().get(ATTRIBUTE);
        if (list == null) {
            list = new ArrayList<>();
            attributes.addFlashAttribute(ATTRIBUTE, list);
        }
        list.add(new FlashMessage(level, text(key, args)));
    }
}
