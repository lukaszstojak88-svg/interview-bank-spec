package com.interviewbank.claude;

import com.interviewbank.common.error.ApplicationException;

/** The AI API rejected the request with an error other than overload or rate limit (HTTP 502). */
public class ClaudeApiException extends ApplicationException {

    public ClaudeApiException(Throwable cause) {
        super("error.ai.api");
        initCause(cause);
    }
}
