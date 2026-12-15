package com.interviewbank.common.web;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Path;
import jakarta.validation.Validator;
import java.util.Iterator;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindingResult;

/**
 * Validates the request DTO built from an HTML form and reports violations on the form fields of the same
 * name, so pages and the REST API share one set of rules. Messages come already resolved in the language of
 * the request; a field keeps at most one error, and a binding error (e.g. not a number) wins.
 */
@Component
public class FormValidator {

    private final Validator validator;

    public FormValidator(Validator validator) {
        this.validator = validator;
    }

    /** Returns {@code true} when the request is valid and the binding had no errors. */
    public <T> boolean validate(T request, BindingResult result) {
        for (ConstraintViolation<T> violation : validator.validate(request)) {
            String field = rootField(violation.getPropertyPath());
            if (result.getFieldErrorCount(field) == 0) {
                result.rejectValue(field, "invalid", violation.getMessage());
            }
        }
        return !result.hasErrors();
    }

    /** Errors of list elements ({@code goodAnswerPoints[0].<list element>}) belong to the list field. */
    private static String rootField(Path path) {
        Iterator<Path.Node> nodes = path.iterator();
        return nodes.hasNext() ? nodes.next().getName() : "";
    }
}
