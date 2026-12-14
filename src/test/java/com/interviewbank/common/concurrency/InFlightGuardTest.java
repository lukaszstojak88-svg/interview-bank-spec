package com.interviewbank.common.concurrency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.interviewbank.common.exception.ConflictException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class InFlightGuardTest {

    private final InFlightGuard guard = new InFlightGuard();

    @Test
    void secondConcurrentCallWithSameKeyIsConflict() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        CompletableFuture<String> first = CompletableFuture.supplyAsync(() -> guard.run("ip|generate|java", () -> {
            started.countDown();
            await(release);
            return "done";
        }));
        assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();

        assertThatThrownBy(() -> guard.run("ip|generate|java", () -> "second"))
                .isInstanceOf(ConflictException.class)
                .hasMessage("error.operation-in-progress");
        assertThat(guard.run("ip|generate|spring", () -> "other key")).isEqualTo("other key");

        release.countDown();
        assertThat(first.get(5, TimeUnit.SECONDS)).isEqualTo("done");
    }

    @Test
    void keyIsReleasedAfterSuccessAndFailure() {
        assertThat(guard.run("k", () -> 1)).isEqualTo(1);
        assertThatThrownBy(() -> guard.run("k", () -> {
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(guard.run("k", () -> 2)).isEqualTo(2);
    }

    @Test
    void buildsKeyFromIpOperationAndResource() {
        assertThat(InFlightGuard.key("1.2.3.4", "generate", "java")).isEqualTo("1.2.3.4|generate|java");
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
