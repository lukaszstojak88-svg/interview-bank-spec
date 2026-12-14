package com.interviewbank.claude;

import com.interviewbank.claude.exception.ClaudeApiException;
import com.interviewbank.claude.exception.ClaudeResponseInvalidException;
import com.interviewbank.claude.exception.ClaudeUnavailableException;

/**
 * The only entry point to the AI service. Returns a validated response record or throws
 * {@link ClaudeUnavailableException} (503), {@link ClaudeApiException} (502) or
 * {@link ClaudeResponseInvalidException} (502).
 */
public interface ClaudeGateway {

    <T> T completeJson(ClaudeRequest request, Class<T> responseType);
}
