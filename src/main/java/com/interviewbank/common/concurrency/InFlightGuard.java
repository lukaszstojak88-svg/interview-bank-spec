package com.interviewbank.common.concurrency;

import com.interviewbank.common.exception.ConflictException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

/**
 * Server-side "in progress" lock (research.md D9, FR-012): a second concurrent request with the same key
 * (IP + operation + resource) is rejected with {@link ConflictException} instead of starting another AI call.
 * Works without JavaScript; the button lock in the browser is only an extra.
 */
@Component
public class InFlightGuard {

    private final Set<String> running = ConcurrentHashMap.newKeySet();

    public <T> T run(String key, Supplier<T> action) {
        if (!running.add(key)) {
            throw new ConflictException("error.operation-in-progress");
        }
        try {
            return action.get();
        } finally {
            running.remove(key);
        }
    }

    public static String key(String ip, String operation, Object resource) {
        return ip + "|" + operation + "|" + resource;
    }
}
