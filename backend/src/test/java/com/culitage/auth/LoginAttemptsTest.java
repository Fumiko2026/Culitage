package com.culitage.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** ログインの失敗の数え方（時間の経過は、時計を差し替えて確かめる）。 */
class LoginAttemptsTest {

    /** 進められる時計 */
    static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void 時間内に5回失敗すると止まり_最初の失敗から15分たつと解ける() {
        MutableClock clock = new MutableClock();
        LoginAttempts attempts = new LoginAttempts(clock);
        for (int i = 0; i < 5; i++) {
            assertThat(attempts.isBlocked("alice")).isFalse();
            attempts.recordFailure("alice");
            clock.now = clock.now.plus(Duration.ofMinutes(1));
        }
        assertThat(attempts.isBlocked("alice")).isTrue();

        // 最初の失敗（0 分）から 15 分たつと、古い失敗が数から外れる
        clock.now = Instant.parse("2026-01-01T00:15:00Z");
        assertThat(attempts.isBlocked("alice")).isFalse();
    }

    @Test
    void 間隔をあけた失敗は_止める数に達しない() {
        MutableClock clock = new MutableClock();
        LoginAttempts attempts = new LoginAttempts(clock);
        for (int i = 0; i < 10; i++) {
            attempts.recordFailure("alice");
            clock.now = clock.now.plus(Duration.ofMinutes(4)); // 15 分の間に 4 回まで
        }
        assertThat(attempts.isBlocked("alice")).isFalse();
    }
}
