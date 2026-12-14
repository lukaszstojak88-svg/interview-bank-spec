package com.interviewbank.common.error;

/** Duplicate, state conflict or an operation already in progress (HTTP 409). */
public class ConflictException extends ApplicationException {

    public ConflictException(String messageKey, Object... args) {
        super(messageKey, args);
    }
}
