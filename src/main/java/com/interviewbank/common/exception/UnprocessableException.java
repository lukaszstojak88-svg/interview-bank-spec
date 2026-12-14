package com.interviewbank.common.exception;

/** A valid request that cannot be carried out, e.g. a draw on an empty bank (HTTP 422). */
public class UnprocessableException extends ApplicationException {

    public UnprocessableException(String messageKey, Object... args) {
        super(messageKey, args);
    }
}
