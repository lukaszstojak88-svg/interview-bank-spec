package com.interviewbank.common.web;

import com.interviewbank.claude.exception.ClaudeApiException;
import com.interviewbank.claude.exception.ClaudeResponseInvalidException;
import com.interviewbank.claude.exception.ClaudeUnavailableException;
import com.interviewbank.common.exception.ApplicationException;
import com.interviewbank.common.exception.ConflictException;
import com.interviewbank.common.exception.InvalidRequestException;
import com.interviewbank.common.exception.NotFoundException;
import com.interviewbank.common.exception.UnprocessableException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Turns errors of REST controllers into RFC 9457 {@link ProblemDetail} responses. Title and detail are
 * resolved from {@code messages*.properties} in the language of the request.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(annotations = RestController.class)
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private final MessageSource messages;

    public ApiExceptionHandler(MessageSource messages) {
        this.messages = messages;
        setMessageSource(messages);
    }

    @ExceptionHandler(NotFoundException.class)
    ResponseEntity<Object> notFound(NotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, ex);
    }

    @ExceptionHandler(InvalidRequestException.class)
    ResponseEntity<Object> invalid(InvalidRequestException ex) {
        return problem(HttpStatus.BAD_REQUEST, ex);
    }

    @ExceptionHandler(ConflictException.class)
    ResponseEntity<Object> conflict(ConflictException ex) {
        return problem(HttpStatus.CONFLICT, ex);
    }

    @ExceptionHandler(UnprocessableException.class)
    ResponseEntity<Object> unprocessable(UnprocessableException ex) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, ex);
    }

    @ExceptionHandler(ClaudeUnavailableException.class)
    ResponseEntity<Object> aiUnavailable(ClaudeUnavailableException ex) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, ex);
    }

    @ExceptionHandler({ClaudeApiException.class, ClaudeResponseInvalidException.class})
    ResponseEntity<Object> aiFailed(ApplicationException ex) {
        return problem(HttpStatus.BAD_GATEWAY, ex);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Map<String, String>> errors = ex.getBindingResult().getAllErrors().stream()
                .map(error -> Map.of(
                        "field", error instanceof FieldError fe ? fe.getField() : error.getObjectName(),
                        "message", messages.getMessage(error, locale())))
                .toList();
        RequestLog.handled(HttpStatus.BAD_REQUEST, "validation " + fields(errors), ex.getClass());
        return validationProblem(errors, headers);
    }

    @Override
    protected @Nullable ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Map<String, String>> errors = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> Map.of(
                                "field", result.getMethodParameter().getParameterName() == null
                                        ? "" : result.getMethodParameter().getParameterName(),
                                "message", messages.getMessage(error, locale()))))
                .toList();
        RequestLog.handled(HttpStatus.BAD_REQUEST, "validation " + fields(errors), ex.getClass());
        return validationProblem(errors, headers);
    }

    /** Localizes title and detail of the standard Spring MVC errors (400, 404, 405, 415...). */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, @Nullable Object body, @Nullable HttpHeaders headers, HttpStatusCode statusCode,
            WebRequest request) {
        // getProperties() is null until a property is set, e.g. for unreadable JSON or an unknown enum value
        if (body instanceof ProblemDetail problem
                && (problem.getProperties() == null || !problem.getProperties().containsKey("errors"))) {
            problem.setTitle(title(statusCode));
            problem.setDetail(messages.getMessage(
                    "problem.detail." + statusCode.value(), null, problem.getDetail(), locale()));
        }
        RequestLog.handled(statusCode, "mvc", ex.getClass());
        return super.handleExceptionInternal(ex, body, headers, statusCode, request);
    }

    private ResponseEntity<Object> validationProblem(List<Map<String, String>> errors, HttpHeaders headers) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle(title(HttpStatus.BAD_REQUEST));
        problem.setDetail(message("problem.detail.validation", new Object[0]));
        problem.setProperty("errors", errors);
        return ResponseEntity.badRequest().headers(headers).body(problem);
    }

    /** Names of the invalid fields only; the rejected values are never logged (FR-040). */
    private static List<String> fields(List<Map<String, String>> errors) {
        return errors.stream().map(error -> error.get("field")).distinct().toList();
    }

    private ResponseEntity<Object> problem(HttpStatus status, ApplicationException ex) {
        RequestLog.handled(status, ex);
        ProblemDetail problem = ProblemDetail.forStatus(status);
        problem.setTitle(title(status));
        problem.setDetail(message(ex.getMessageKey(), ex.getArgs()));
        return ResponseEntity.status(status).body(problem);
    }

    private String title(HttpStatusCode status) {
        return messages.getMessage("problem.title." + status.value(), null,
                HttpStatus.valueOf(status.value()).getReasonPhrase(), locale());
    }

    private String message(String key, Object[] args) {
        return messages.getMessage(key, args, key, locale());
    }

    private static Locale locale() {
        return LocaleContextHolder.getLocale();
    }
}
