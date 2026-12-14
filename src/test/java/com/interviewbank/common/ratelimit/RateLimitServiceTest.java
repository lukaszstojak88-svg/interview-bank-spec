package com.interviewbank.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.bucket4j.TimeMeter;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class RateLimitServiceTest {

    static final class FakeTimeMeter implements TimeMeter {
        long nanos;

        void advance(Duration duration) {
            nanos += duration.toNanos();
        }

        @Override
        public long currentTimeNanos() {
            return nanos;
        }

        @Override
        public boolean isWallClockBased() {
            return false;
        }
    }

    private final FakeTimeMeter clock = new FakeTimeMeter();
    private final RateLimitService service = new RateLimitService(new RateLimitProperties(3, 10, false), clock);

    @Test
    void generateAllowsThreePerMinute() {
        for (int i = 0; i < 3; i++) {
            assertThat(service.tryConsume("1.1.1.1", RateLimitedOperation.GENERATE).allowed()).isTrue();
        }
        RateLimitService.Decision fourth = service.tryConsume("1.1.1.1", RateLimitedOperation.GENERATE);

        assertThat(fourth.allowed()).isFalse();
        assertThat(fourth.retryAfterSeconds()).isBetween(1L, 60L);
    }

    @Test
    void evaluateHasItsOwnLimitOfTen() {
        for (int i = 0; i < 3; i++) {
            service.tryConsume("1.1.1.1", RateLimitedOperation.GENERATE);
        }
        for (int i = 0; i < 10; i++) {
            assertThat(service.tryConsume("1.1.1.1", RateLimitedOperation.EVALUATE).allowed()).as("call %d", i + 1).isTrue();
        }
        assertThat(service.tryConsume("1.1.1.1", RateLimitedOperation.EVALUATE).allowed()).isFalse();
    }

    @Test
    void limitsArePerIp() {
        for (int i = 0; i < 3; i++) {
            service.tryConsume("1.1.1.1", RateLimitedOperation.GENERATE);
        }
        assertThat(service.tryConsume("2.2.2.2", RateLimitedOperation.GENERATE).allowed()).isTrue();
    }

    @Test
    void refillsAfterOneMinute() {
        for (int i = 0; i < 3; i++) {
            service.tryConsume("1.1.1.1", RateLimitedOperation.GENERATE);
        }
        clock.advance(Duration.ofSeconds(30));
        RateLimitService.Decision blocked = service.tryConsume("1.1.1.1", RateLimitedOperation.GENERATE);
        assertThat(blocked.allowed()).isFalse();
        assertThat(blocked.retryAfterSeconds()).isEqualTo(30);

        clock.advance(Duration.ofSeconds(30));
        assertThat(service.tryConsume("1.1.1.1", RateLimitedOperation.GENERATE).allowed()).isTrue();
    }

    @Test
    void escapesMessagesForJson() {
        assertThat(RateLimitFilter.json("a \"b\" \\ c\n")).isEqualTo("a \\\"b\\\" \\\\ c\\u000a");
    }
}
