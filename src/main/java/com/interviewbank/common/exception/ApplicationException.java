package com.interviewbank.common.exception;

/**
 * Base class for domain errors. The message is a key in {@code messages*.properties}, resolved in the
 * language of the request when the error is rendered (REST ProblemDetail or MVC page).
 */
public abstract class ApplicationException extends RuntimeException {

    private final String messageKey;
    private final transient Object[] args;

    protected ApplicationException(String messageKey, Object... args) {
        super(messageKey);
        this.messageKey = messageKey;
        this.args = args == null ? new Object[0] : args.clone();
    }

    public String getMessageKey() {
        return messageKey;
    }

    public Object[] getArgs() {
        return args.clone();
    }
}
