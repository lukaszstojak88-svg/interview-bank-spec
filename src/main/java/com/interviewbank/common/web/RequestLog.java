package com.interviewbank.common.web;

import com.interviewbank.claude.exception.ClaudeApiException;
import com.interviewbank.claude.exception.ClaudeResponseInvalidException;
import com.interviewbank.claude.exception.ClaudeUnavailableException;
import com.interviewbank.common.exception.ApplicationException;
import com.interviewbank.common.exception.ConflictException;
import com.interviewbank.common.exception.InvalidRequestException;
import com.interviewbank.common.exception.NotFoundException;
import com.interviewbank.common.exception.UnprocessableException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Logs errors the application handled itself: an error page, a ProblemDetail or a form shown again with a message.
 * Only the route pattern, the status, the message key and the exception type are logged; never request content,
 * candidate answers or session addresses (FR-036, FR-040, constitution VII).
 */
public final class RequestLog {

    private static final Logger log = LoggerFactory.getLogger(RequestLog.class);
    private static final Pattern UUID = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final Pattern NUMBER = Pattern.compile("/\\d+(?=/|$)");

    private RequestLog() {
    }

    /** A handled application error of the current request, with the status its type stands for. */
    public static void handled(ApplicationException ex) {
        handled(statusOf(ex), ex.getMessageKey(), ex.getClass());
    }

    /** A handled application error of the current request answered with this status. */
    public static void handled(HttpStatusCode status, ApplicationException ex) {
        handled(status, ex.getMessageKey(), ex.getClass());
    }

    /** WARN for 4xx and for 503 (AI not available), ERROR for any other 5xx. */
    public static void handled(HttpStatusCode status, String reason, Class<?> type) {
        HttpServletRequest request = currentRequest();
        String method = request == null ? "-" : request.getMethod();
        String route = route(request);
        Level level = status.is5xxServerError() && status.value() != HttpStatus.SERVICE_UNAVAILABLE.value()
                ? Level.ERROR : Level.WARN;
        log.atLevel(level)
                .addKeyValue("status", status.value())
                .addKeyValue("reason", reason)
                .addKeyValue("exception", type.getSimpleName())
                .addKeyValue("method", method)
                .addKeyValue("route", route)
                .log("handled error {} {} status={} reason={}", method, route, status.value(), reason);
    }

    /**
     * The route of a request without identifiers: the matched pattern ({@code /practice/{sessionId}/q/{n}}) or,
     * before a handler is chosen, the path with UUIDs and numeric segments replaced.
     */
    public static String route(@Nullable HttpServletRequest request) {
        if (request == null) {
            return "-";
        }
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (pattern != null) {
            return pattern.toString();
        }
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return NUMBER.matcher(UUID.matcher(path).replaceAll("{id}")).replaceAll("/{n}");
    }

    static HttpStatus statusOf(ApplicationException ex) {
        return switch (ex) {
            case NotFoundException e -> HttpStatus.NOT_FOUND;
            case InvalidRequestException e -> HttpStatus.BAD_REQUEST;
            case ConflictException e -> HttpStatus.CONFLICT;
            case UnprocessableException e -> HttpStatus.UNPROCESSABLE_CONTENT;
            case ClaudeUnavailableException e -> HttpStatus.SERVICE_UNAVAILABLE;
            case ClaudeApiException e -> HttpStatus.BAD_GATEWAY;
            case ClaudeResponseInvalidException e -> HttpStatus.BAD_GATEWAY;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }

    private static @Nullable HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest() : null;
    }
}
