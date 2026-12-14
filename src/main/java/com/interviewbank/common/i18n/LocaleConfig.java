package com.interviewbank.common.i18n;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.SimpleLocaleContext;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.i18n.CookieLocaleResolver;
import org.springframework.web.servlet.i18n.LocaleChangeInterceptor;

/**
 * UI language (FR-043): cookie {@code lang} set by the {@code ?lang=pl|en} switcher, Polish by default.
 * {@code Accept-Language} is ignored, so the first visit is always in Polish (research.md section 7).
 */
@Configuration(proxyBeanMethods = false)
public class LocaleConfig implements WebMvcConfigurer {

    public static final String COOKIE_NAME = "lang";
    public static final String PARAM_NAME = "lang";
    public static final Locale POLISH = Locale.of("pl");
    public static final List<Locale> SUPPORTED = List.of(POLISH, Locale.ENGLISH);

    @Bean
    public LocaleResolver localeResolver() {
        return new SupportedLocaleCookieResolver();
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        LocaleChangeInterceptor interceptor = new LocaleChangeInterceptor();
        interceptor.setParamName(PARAM_NAME);
        interceptor.setIgnoreInvalidLocale(true);
        registry.addInterceptor(interceptor);
    }

    /** Maps any locale to one of the supported ones; unsupported values fall back to Polish. */
    static Locale supported(@Nullable Locale locale) {
        if (locale == null) {
            return POLISH;
        }
        return SUPPORTED.stream()
                .filter(candidate -> candidate.getLanguage().equals(locale.getLanguage()))
                .findFirst()
                .orElse(POLISH);
    }

    static final class SupportedLocaleCookieResolver extends CookieLocaleResolver {

        SupportedLocaleCookieResolver() {
            super(COOKIE_NAME);
            setDefaultLocale(POLISH);
            setCookieMaxAge(Duration.ofDays(365));
            setCookiePath("/");
            setCookieSameSite("Lax");
        }

        @Override
        public LocaleContext resolveLocaleContext(HttpServletRequest request) {
            // Lazy: DispatcherServlet resolves the context before LocaleChangeInterceptor runs.
            LocaleContext resolved = super.resolveLocaleContext(request);
            return () -> supported(resolved.getLocale());
        }

        @Override
        public void setLocaleContext(HttpServletRequest request, @Nullable HttpServletResponse response,
                @Nullable LocaleContext localeContext) {
            Locale locale = localeContext == null ? null : localeContext.getLocale();
            super.setLocaleContext(request, response, new SimpleLocaleContext(supported(locale)));
        }
    }
}
