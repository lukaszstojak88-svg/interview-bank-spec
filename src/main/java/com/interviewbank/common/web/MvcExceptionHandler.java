package com.interviewbank.common.web;

import com.interviewbank.claude.exception.ClaudeApiException;
import com.interviewbank.claude.exception.ClaudeResponseInvalidException;
import com.interviewbank.claude.exception.ClaudeUnavailableException;
import com.interviewbank.common.exception.ApplicationException;
import com.interviewbank.common.exception.NotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;

/**
 * Error pages for MVC (HTML) controllers. REST controllers are handled first by
 * {@link ApiExceptionHandler}; errors outside controllers (unknown URL, 500) are rendered by Spring Boot
 * from {@code templates/error/{status}.html}.
 */
@Order(Ordered.LOWEST_PRECEDENCE)
@ControllerAdvice(annotations = Controller.class)
public class MvcExceptionHandler {

    private final FlashMessages messages;

    public MvcExceptionHandler(FlashMessages messages) {
        this.messages = messages;
    }

    @ExceptionHandler(NotFoundException.class)
    ModelAndView notFound(NotFoundException ex, HttpServletRequest request) {
        RequestLog.handled(HttpStatus.NOT_FOUND, ex);
        ModelAndView view = LayoutModelAdvice.errorView("error/404", HttpStatus.NOT_FOUND, request);
        view.addObject("errorText", text(ex));
        return view;
    }

    @ExceptionHandler(ClaudeUnavailableException.class)
    ModelAndView aiUnavailable(ClaudeUnavailableException ex, HttpServletRequest request) {
        return errorPage(HttpStatus.SERVICE_UNAVAILABLE, ex, request);
    }

    @ExceptionHandler({ClaudeApiException.class, ClaudeResponseInvalidException.class})
    ModelAndView aiFailed(ApplicationException ex, HttpServletRequest request) {
        return errorPage(HttpStatus.BAD_GATEWAY, ex, request);
    }

    private ModelAndView errorPage(HttpStatus status, ApplicationException ex, HttpServletRequest request) {
        RequestLog.handled(status, ex);
        ModelAndView view = LayoutModelAdvice.errorView("error/500", status, request);
        view.addObject("errorText", text(ex));
        return view;
    }

    private String text(ApplicationException ex) {
        return messages.text(ex.getMessageKey(), ex.getArgs());
    }
}
