package com.interviewbank.common.i18n;

import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

/**
 * Default language of question content (FR-041): the language of the request (UI language),
 * unless the caller gives one explicitly. Returns upper-case codes {@code PL} or {@code EN}.
 */
@Component
public class ContentLanguageResolver {

    /** Returns {@code explicitCode} when present, otherwise the code of the current UI language. */
    public String resolve(@Nullable String explicitCode) {
        if (explicitCode != null && !explicitCode.isBlank()) {
            return explicitCode.toUpperCase(Locale.ROOT);
        }
        return currentCode();
    }

    /** {@code pl} maps to {@code PL}, {@code en} to {@code EN}. */
    public String currentCode() {
        return LocaleConfig.supported(LocaleContextHolder.getLocale()).getLanguage().toUpperCase(Locale.ROOT);
    }
}
