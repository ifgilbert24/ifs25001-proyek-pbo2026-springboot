package org.delcom.ifs25001proyekpbo2026springboot.adapter.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityUnitTest {

    @Test
    void bcryptUsesRandomSaltAndHandlesInvalidInputsSafely() {
        BCryptPasswordHasher hasher = new BCryptPasswordHasher();
        String hash1 = hasher.hash("rahasia-sati-2026");
        String hash2 = hasher.hash("rahasia-sati-2026");
        assertThat(hash1).isNotEqualTo(hash2).startsWith("$2a$12$");
        assertThat(hasher.matches("rahasia-sati-2026", hash1)).isTrue();
        assertThat(hasher.matches("salah-sandi-2026", hash1)).isFalse();
        assertThat(hasher.matches(null, hash1)).isFalse();
        assertThat(hasher.matches("abc", null)).isFalse();
        assertThat(hasher.matches("abc", "bukan-bcrypt")).isFalse();
    }

    @Test
    void rateLimiterLocksAfterFiveAccountFailuresAndUnlocksAfterFifteenMinutes() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-15T01:00:00Z"));
        Clock clock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        };

        InMemoryLoginRateLimiter limiter = new InMemoryLoginRateLimiter(clock);
        for (int i = 0; i < 4; i++) {
            limiter.recordFailure("ifs25001", "127.0.0.1");
            assertThat(limiter.isLocked("ifs25001", "127.0.0.1")).isFalse();
        }
        limiter.recordFailure("ifs25001", "127.0.0.1");
        assertThat(limiter.isLocked("ifs25001", "127.0.0.1")).isTrue();
        assertThat(limiter.remainingLockSeconds("ifs25001", "127.0.0.1")).isGreaterThan(800L);

        now.set(now.get().plusSeconds(15 * 60 + 1));
        assertThat(limiter.isLocked("ifs25001", "127.0.0.1")).isFalse();

        // Successful login clears account failures
        for (int i = 0; i < 4; i++) {
            limiter.recordFailure("ifs25002", "10.0.0.1");
        }
        limiter.recordSuccess("ifs25002");
        limiter.recordFailure("ifs25002", "10.0.0.1");
        assertThat(limiter.isLocked("ifs25002", "10.0.0.1")).isFalse();

        // 20 failures from same IP across distinct accounts triggers IP lock
        for (int i = 0; i < 20; i++) {
            limiter.recordFailure("akun-" + i, "192.168.1.99");
        }
        assertThat(limiter.isLocked("akun-baru", "192.168.1.99")).isTrue();
    }
}
