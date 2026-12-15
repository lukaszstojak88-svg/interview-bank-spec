package com.interviewbank;

import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Distinct client addresses for requests that pass the per-IP AI limits. Rate-limit buckets live as long as the
 * Spring context, which test classes share, so every test that calls a limited path uses its own client.
 */
public final class TestClients {

    private static final AtomicInteger NEXT = new AtomicInteger();

    private TestClients() {
    }

    /** A new client with an address no other test uses; reuse the returned value to stay the same client. */
    public static Client newClient() {
        int n = NEXT.incrementAndGet();
        // Made-up private addresses 10.77.x.y, one per client: x = n / 250 and y = n % 250 + 1 (1-250), so every
        // n gives a different, valid IPv4 address (250 clients per x). 10.77 is arbitrary; only uniqueness matters.
        return new Client("10.77." + (n / 250) + "." + (n % 250 + 1));
    }

    /** One client address; use it as a {@link RequestPostProcessor} of every request of that client. */
    public record Client(String ip) implements RequestPostProcessor {

        @Override
        public MockHttpServletRequest postProcessRequest(MockHttpServletRequest request) {
            request.setRemoteAddr(ip);
            return request;
        }
    }
}
