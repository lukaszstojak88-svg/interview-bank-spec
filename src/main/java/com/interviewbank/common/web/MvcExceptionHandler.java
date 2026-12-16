package com.interviewbank.common.web;

import com.interviewbank.claude.exception.ClaudeApiException;
import com.interviewbank.claude.exception.ClaudeResponseInvalidException;
import com.interviewbank.claude.exception.ClaudeUnavailableException;
import com.interviewbank.common.exception.ApplicationException;
import com.interviewbank.common.exception.NotFoundException;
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
    ModelAndView notFound(NotFoundException ex) {
        RequestLog.handled(HttpStatus.NOT_FOUND, ex);
        ModelAndView view = new ModelAndView("error/404", HttpStatus.NOT_FOUND);
        view.addObject("errorText", text(ex));
        return view;
    }

    @ExceptionHandler(ClaudeUnavailableException.class)
    ModelAndView aiUnavailable(ClaudeUnavailableException ex) {
        return errorPage(HttpStatus.SERVICE_UNAVAILABLE, ex);
    }

    @ExceptionHandler({ClaudeApiException.class, ClaudeResponseInvalidException.class})
    ModelAndView aiFailed(ApplicationException ex) {
        return errorPage(HttpStatus.BAD_GATEWAY, ex);
    }

    private ModelAndView errorPage(HttpStatus status, ApplicationException ex) {
        RequestLog.handled(status, ex);
        ModelAndView view = new ModelAndView("error/500", status);
        view.addObject("errorText", text(ex));
        return view;
    }

    private String text(ApplicationException ex) {
        return messages.text(ex.getMessageKey(), ex.getArgs());
    }
}
