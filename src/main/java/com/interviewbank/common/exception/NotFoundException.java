package com.interviewbank.common.exception;

/** A category, question, set or session does not exist (HTTP 404). */
public class NotFoundException extends ApplicationException {

    public NotFoundException(String messageKey, Object... args) {
        super(messageKey, args);
    }
}
