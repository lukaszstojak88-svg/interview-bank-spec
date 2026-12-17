package com.interviewbank.claude;

import java.util.Locale;

/**
 * How much reasoning and how many tokens the model spends on a call ({@code output_config.effort}). Current models
 * take no {@code temperature}, so effort is the setting per operation (research.md §2).
 */
public enum ClaudeEffort {
    LOW,
    MEDIUM,
    HIGH,
    XHIGH,
    MAX;

    /** The value sent to the API. */
    public String apiValue() {
        return name().toLowerCase(Locale.ROOT);
    }
}
