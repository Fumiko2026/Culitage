package com.culitage.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * ログインの失敗の回数（総当たり対策。docs/api-design.md の 1.2 節）。同じユーザーIDで、{@link #WINDOW} の間に {@link #MAX_FAILURES} 回
 * 失敗したら、最初の失敗から {@link #WINDOW} たつまで、ログインを受け付けない（正しいパスワードでも）。
 *
 * <p>存在しないユーザーIDも同じように数える（応答で、ユーザーIDの有無がわからないように）。記録はメモリに持つ。
 * 本番はバックエンドが 1 台なので、これで足りる（複数台にするなら、DB などで共有する）。
 */
@Component
class LoginAttempts {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);
    /** 記録するユーザーIDの数の上限の目安（存在しない ID を大量に試されても、メモリが増え続けないように） */
    static final int CLEANUP_THRESHOLD = 10_000;

    private final Map<String, Deque<Instant>> failures = new ConcurrentHashMap<>();
    private final Clock clock;

    LoginAttempts() {
        this(Clock.systemUTC());
    }

    LoginAttempts(Clock clock) {
        this.clock = clock;
    }

    /** いま、このユーザーIDのログインを止めているか。 */
    boolean isBlocked(String loginId) {
        Deque<Instant> list = failures.get(key(loginId));
        if (list == null) {
            return false;
        }
        synchronized (list) {
            prune(list);
            return list.size() >= MAX_FAILURES;
        }
    }

    void recordFailure(String loginId) {
        if (failures.size() > CLEANUP_THRESHOLD) {
            cleanup();
        }
        Deque<Instant> list = failures.computeIfAbsent(key(loginId), k -> new ArrayDeque<>());
        synchronized (list) {
            prune(list);
            list.addLast(clock.instant());
        }
    }

    /** ログインに成功したら、失敗の記録を消す。 */
    void recordSuccess(String loginId) {
        failures.remove(key(loginId));
    }

    /** すべての記録を消す（テスト用）。 */
    void clear() {
        failures.clear();
    }

    private void prune(Deque<Instant> list) {
        Instant since = clock.instant().minus(WINDOW);
        while (!list.isEmpty() && !list.peekFirst().isAfter(since)) {
            list.removeFirst();
        }
    }

    private void cleanup() {
        failures.entrySet().removeIf(e -> {
            synchronized (e.getValue()) {
                prune(e.getValue());
                return e.getValue().isEmpty();
            }
        });
    }

    /** ユーザーIDは、大文字小文字を区別しない（ログインと同じ） */
    private static String key(String loginId) {
        return loginId == null ? "" : loginId.toLowerCase(Locale.ROOT);
    }
}
