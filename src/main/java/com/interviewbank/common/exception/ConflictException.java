package com.interviewbank.common.exception;

/** Duplicate, state conflict or an operation already in progress (HTTP 409). */
public class ConflictException extends ApplicationException {

    public ConflictException(String messageKey, Object... args) {
        super(messageKey, args);
    }
}
