package com.interviewbank.claude.exception;

import com.interviewbank.common.exception.ApplicationException;

/** The model answered, but the response did not parse or validate after the allowed retries (HTTP 502). */
public class ClaudeResponseInvalidException extends ApplicationException {

    public ClaudeResponseInvalidException(String reason) {
        super("error.ai.invalid-response");
        // The reason describes validation failures only, never the response content (FR-040).
        addSuppressed(new IllegalStateException(reason));
    }
}
