package com.interviewbank.common.ratelimit;

/** Operations that call the AI and therefore have their own per-IP limit. */
public enum RateLimitedOperation {
    GENERATE,
    EVALUATE
}
