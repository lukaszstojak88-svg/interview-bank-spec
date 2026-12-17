package com.interviewbank.common.exception;

/** A request that is well-formed but refers to something it may not, e.g. a question outside the session (400). */
public class InvalidRequestException extends ApplicationException {

    public InvalidRequestException(String messageKey, Object... args) {
        super(messageKey, args);
    }
}
