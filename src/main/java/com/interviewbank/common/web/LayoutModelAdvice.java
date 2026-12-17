package com.interviewbank.common.web;

import com.interviewbank.common.i18n.LocaleConfig;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Model attributes used by {@code layout.html}: the current UI language and the links of the language
 * switcher, which point to the current address with {@code ?lang=} and keep the other query parameters.
 * Thymeleaf 3.1 has no {@code #request} object, so the links are built here.
 */
@ControllerAdvice(annotations = Controller.class)
public class LayoutModelAdvice {

    /**
     * A page view for an {@code @ExceptionHandler}: such methods do not get {@code @ModelAttribute} values, so the
     * model attributes the layout needs are added here.
     */
    public static ModelAndView errorView(String viewName, HttpStatusCode status, HttpServletRequest request) {
        ModelAndView view = new ModelAndView(viewName, status);
        view.addObject("uiLang", currentLang());
        view.addObject("langUrlPl", switchUrl(request, "pl"));
        view.addObject("langUrlEn", switchUrl(request, "en"));
        return view;
    }

    @ModelAttribute("uiLang")
    public String uiLang() {
        return currentLang();
    }

    private static String currentLang() {
        return LocaleContextHolder.getLocale().getLanguage().toLowerCase(Locale.ROOT);
    }

    @ModelAttribute("langUrlPl")
    public String langUrlPl(HttpServletRequest request) {
        return switchUrl(request, "pl");
    }

    @ModelAttribute("langUrlEn")
    public String langUrlEn(HttpServletRequest request) {
        return switchUrl(request, "en");
    }

    static String switchUrl(HttpServletRequest request, String lang) {
        Object errorUri = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        String path = errorUri instanceof String uri ? uri : request.getRequestURI();
        String query = errorUri instanceof String ? null : request.getQueryString();
        return UriComponentsBuilder.fromPath(path)
                .query(query)
                .replaceQueryParam(LocaleConfig.PARAM_NAME, lang)
                .build()
                .toUriString();
    }
}
