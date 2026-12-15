package com.interviewbank.claude;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Test double for {@link ClaudeGateway}: answers from a per-operation queue (a response object or an
 * exception to throw) and records every request for assertions. Import with
 * {@code @Import(StubClaudeGateway.Config.class)}.
 */
public class StubClaudeGateway implements ClaudeGateway {

    private final Map<String, Deque<Object>> answers = new ConcurrentHashMap<>();
    private final List<ClaudeRequest> requests = new ArrayList<>();

    /**
     * Queues a response for the next call of {@code operation}: a response object, a {@link RuntimeException} to
     * throw, or a {@link Supplier} called at that moment (e.g. to keep a call running while a test checks it).
     */
    public StubClaudeGateway enqueue(String operation, Object responseOrException) {
        answers.computeIfAbsent(operation, key -> new ArrayDeque<>()).addLast(responseOrException);
        return this;
    }

    public synchronized List<ClaudeRequest> requests() {
        return List.copyOf(requests);
    }

    public synchronized void reset() {
        answers.clear();
        requests.clear();
    }

    @Override
    public <T> T completeJson(ClaudeRequest request, Class<T> responseType) {
        Object answer = next(request);
        if (answer instanceof Supplier<?> supplier) {
            // called outside the lock, so a slow answer does not block other requests
            answer = supplier.get();
        }
        if (answer instanceof RuntimeException exception) {
            throw exception;
        }
        return responseType.cast(answer);
    }

    private synchronized Object next(ClaudeRequest request) {
        requests.add(request);
        Deque<Object> queue = answers.get(request.operation());
        if (queue == null || queue.isEmpty()) {
            throw new IllegalStateException("No stubbed answer for operation " + request.operation());
        }
        return queue.removeFirst();
    }

    @TestConfiguration(proxyBeanMethods = false)
    public static class Config {

        @Bean
        @Primary
        StubClaudeGateway stubClaudeGateway() {
            return new StubClaudeGateway();
        }
    }
}
