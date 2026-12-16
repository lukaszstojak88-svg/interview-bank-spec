package com.interviewbank.common.ratelimit;

import com.interviewbank.common.web.FlashMessages;
import com.interviewbank.common.web.FlashMessages.FlashMessage;
import com.interviewbank.common.web.RequestLog;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.support.SessionFlashMapManager;
import org.springframework.web.util.UrlPathHelper;

/**
 * Applies the per-IP AI limits to the POST paths that call the AI (REST and MVC); every other path passes
 * untouched. Over the limit: REST answers 429 ProblemDetail with {@code Retry-After}; MVC redirects back to
 * the form with a form message ({@link FlashMessages#FORM_ATTRIBUTE}) that says how long to wait.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);

    /** POST paths that call the AI. Skipping a practice question does not call the AI and is not limited. */
    static final Map<String, RateLimitedOperation> LIMITED_PATHS = Map.of(
            "/api/categories/*/questions/generate", RateLimitedOperation.GENERATE,
            "/categories/generate", RateLimitedOperation.GENERATE,
            "/api/practice/sessions/*/answers", RateLimitedOperation.EVALUATE,
            "/practice/*/q/*", RateLimitedOperation.EVALUATE);

    private final AntPathMatcher matcher = new AntPathMatcher();
    private final SessionFlashMapManager flashMapManager = new SessionFlashMapManager();
    private final RateLimitService service;
    private final ClientIpResolver clientIp;
    private final MessageSource messages;
    private final LocaleResolver localeResolver;

    public RateLimitFilter(RateLimitService service, ClientIpResolver clientIp, MessageSource messages,
            LocaleResolver localeResolver) {
        this.service = service;
        this.clientIp = clientIp;
        this.messages = messages;
        this.localeResolver = localeResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equalsIgnoreCase(request.getMethod()) || operation(request).isEmpty();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        RateLimitedOperation operation = operation(request).orElseThrow();
        RateLimitService.Decision decision = service.tryConsume(clientIp.resolve(request), operation);
        if (decision.allowed()) {
            chain.doFilter(request, response);
            return;
        }
        log.warn("rate limit exceeded operation={} route={} retryAfterSeconds={}", operation,
                RequestLog.route(request), decision.retryAfterSeconds());
        Locale locale = localeResolver.resolveLocale(request);
        String text = messages.getMessage("error.rate-limit", new Object[] {decision.retryAfterSeconds()}, locale);
        if (path(request).startsWith("/api/")) {
            writeProblem(response, decision.retryAfterSeconds(), locale, text);
        } else {
            redirectBack(request, response, text, operation);
        }
    }

    private Optional<RateLimitedOperation> operation(HttpServletRequest request) {
        String path = path(request);
        return LIMITED_PATHS.entrySet().stream()
                .filter(entry -> matcher.match(entry.getKey(), path))
                .map(Map.Entry::getValue)
                .findFirst();
    }

    private void writeProblem(HttpServletResponse response, long retryAfter, Locale locale, String detail)
            throws IOException {
        String title = messages.getMessage("problem.title.429", null, locale);
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"" + json(title)
                + "\",\"status\":429,\"detail\":\"" + json(detail) + "\"}");
    }

    private void redirectBack(HttpServletRequest request, HttpServletResponse response, String text,
            RateLimitedOperation operation) throws IOException {
        String target = sameOriginReferer(request).orElse(request.getContextPath() + "/");
        FlashMap flash = new FlashMap();
        List<FlashMessage> list = new ArrayList<>();
        list.add(new FlashMessage(FlashMessages.Level.ERROR, text));
        flash.put(FlashMessages.FORM_ATTRIBUTE, list);
        flash.setTargetRequestPath(URI.create(target).getPath());
        flashMapManager.saveOutputFlashMap(flash, request, response);
        // the generation form sits beside the category list; the anchor brings the message into view
        response.sendRedirect(operation == RateLimitedOperation.GENERATE ? target + "#generate" : target);
    }

    /** Only a relative path from the Referer of this host is used, so the redirect cannot leave the app. */
    private static Optional<String> sameOriginReferer(HttpServletRequest request) {
        String referer = request.getHeader(HttpHeaders.REFERER);
        if (referer == null) {
            return Optional.empty();
        }
        try {
            URI uri = URI.create(referer);
            if (uri.getHost() != null && !uri.getHost().equalsIgnoreCase(request.getServerName())) {
                return Optional.empty();
            }
            String path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();
            return Optional.of(uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery());
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /**
     * The path as Spring MVC matches it: decoded and without {@code ;} parameters, so {@code generate;x=1} or
     * {@code gener%61te} cannot reach a limited controller past this filter.
     */
    private static String path(HttpServletRequest request) {
        return UrlPathHelper.defaultInstance.getPathWithinApplication(request);
    }

    /** Escapes a message text for a JSON string literal. */
    static String json(String value) {
        StringBuilder out = new StringBuilder(value.length() + 8);
        for (char c : value.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.toString();
    }
}
