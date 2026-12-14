package com.interviewbank.claude.exception;

import com.interviewbank.common.exception.ApplicationException;

/** AI is not available: no API key, timeout, connection error, or upstream 429/5xx after retries (HTTP 503). */
public class ClaudeUnavailableException extends ApplicationException {

    public ClaudeUnavailableException(String messageKey, Throwable cause) {
        super(messageKey);
        if (cause != null) {
            initCause(cause);
        }
    }

    public static ClaudeUnavailableException missingKey() {
        return new ClaudeUnavailableException("error.ai.missing-key", null);
    }

    public static ClaudeUnavailableException unavailable(Throwable cause) {
        return new ClaudeUnavailableException("error.ai.unavailable", cause);
    }
}
