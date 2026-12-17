package com.interviewbank.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.event.Level;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * One log line per request: method, route pattern, status and time. Every log line of the request carries a short
 * {@code requestId} (MDC, a field of the JSON log). Static files are logged at DEBUG only. Runs before the rate
 * limit filter, so rejected requests are logged as well.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RequestLoggingFilter extends OncePerRequestFilter {

    static final String REQUEST_ID = "requestId";

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);
    private static final List<String> STATIC = List.of("/css/", "/js/", "/img/", "/favicon", "/webjars/",
            "/swagger-ui", "/v3/api-docs");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long start = System.nanoTime();
        MDC.put(REQUEST_ID, UUID.randomUUID().toString().substring(0, 8));
        @Nullable Class<?> failure = null;
        try {
            chain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException e) {
            failure = e.getClass();
            throw e;
        } finally {
            log(request, response, (System.nanoTime() - start) / 1_000_000, failure);
            MDC.remove(REQUEST_ID);
        }
    }

    private static void log(HttpServletRequest request, HttpServletResponse response, long durationMs,
            @Nullable Class<?> failure) {
        int status = failure == null ? response.getStatus() : 500;
        String route = RequestLog.route(request);
        Level level = failure != null ? Level.ERROR
                : status >= 500 ? Level.WARN
                : isStatic(request) ? Level.DEBUG
                : Level.INFO;
        // the exception itself (stack trace) is logged by the servlet container; its message may carry data
        log.atLevel(level)
                .addKeyValue("method", request.getMethod())
                .addKeyValue("route", route)
                .addKeyValue("status", status)
                .addKeyValue("durationMs", durationMs)
                .log(failure == null ? "{} {} status={} durationMs={}" : "{} {} status={} durationMs={} failed: {}",
                        request.getMethod(), route, status, durationMs, failure == null ? "" : failure.getSimpleName());
    }

    private static boolean isStatic(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return STATIC.stream().anyMatch(path::startsWith);
    }
}
