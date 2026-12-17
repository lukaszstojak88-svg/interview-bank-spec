package com.interviewbank.claude;

/**
 * One Messages API call: a system prompt and a single user message.
 *
 * @param operation name used in logs, e.g. {@code generate-questions}
 */
public record ClaudeRequest(String operation, String system, String user, ClaudeEffort effort, int maxTokens) {

    @Override
    public String toString() {
        // Prompts may contain candidate answers; keep them out of logs and exception messages (FR-040).
        return "ClaudeRequest[operation=" + operation + ", effort=" + effort + ", maxTokens=" + maxTokens + "]";
    }
}
