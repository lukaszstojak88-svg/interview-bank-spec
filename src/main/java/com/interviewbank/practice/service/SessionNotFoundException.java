package com.interviewbank.practice.service;

import com.interviewbank.common.exception.NotFoundException;

/**
 * No session under this address: it never existed, was removed by retention, or the address is not a UUID. All
 * cases look the same (FR-024b, research.md D18): one message, one 404, no hint whether a session existed.
 */
public class SessionNotFoundException extends NotFoundException {

    public SessionNotFoundException() {
        super("error.practice.session-not-found");
    }
}
