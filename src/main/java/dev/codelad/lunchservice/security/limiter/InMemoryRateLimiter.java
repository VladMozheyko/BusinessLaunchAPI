package dev.codelad.lunchservice.security.limiter;

import dev.codelad.lunchservice.exception.RateLimitException;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory rate limiter для защиты от brute-force атак.
 * Используется для endpoint cancelByCode, который принимает произвольные коды отмены.
 * <p>
 * Ограничение: 5 попыток на 1 минуту на один IP-адрес.
 * Работает в рамках одного JVM-процесса (для кластера нужен Redis-based limiter).
 * Записи с истёкшим окном вытесняются периодической сборкой и при доступе.
 */
@Component
public class InMemoryRateLimiter {

    private static final int MAX_ATTEMPTS = 5;
    private static final long WINDOW_MS = 60_000L; // 1 минута
    private static final int MAX_ENTRIES = 100_000;
    private static final long CLEANUP_INTERVAL_MS = 60_000L;

    private final Map<String, RateLimitEntry> attempts = new ConcurrentHashMap<>();
    private volatile long lastCleanupAt = System.currentTimeMillis();

    /**
     * Проверить, не превышен ли лимит для IP.
     *
     * @param ip IP-адрес клиента
     * @throws RateLimitException если лимит превышен
     */
    public void checkLimit(String ip) {
        evictExpiredIfNeeded();

        long now = System.currentTimeMillis();
        RateLimitEntry entry = attempts.compute(ip, (key, existing) -> {
            if (existing == null || now - existing.windowStart > WINDOW_MS) {
                return new RateLimitEntry(now, 1);
            }
            return new RateLimitEntry(existing.windowStart, existing.count + 1);
        });

        if (entry.count > MAX_ATTEMPTS) {
            throw new RateLimitException("Слишком много попыток. Попробуйте через минуту");
        }
    }

    /**
     * Периодически удаляет истёкшие записи; при переполнении карты
     * выполняет принудительную сборку, чтобы память не росла неограниченно.
     */
    private void evictExpiredIfNeeded() {
        long now = System.currentTimeMillis();
        if (now - lastCleanupAt < CLEANUP_INTERVAL_MS && attempts.size() < MAX_ENTRIES) {
            return;
        }
        lastCleanupAt = now;
        attempts.entrySet().removeIf(e -> now - e.getValue().windowStart > WINDOW_MS);

        // Экстремальный случай (много уникальных IP в пределах окна):
        // очищаем всю карту — лимиты начнут отсчёт заново, это безопаснее OOM.
        if (attempts.size() >= MAX_ENTRIES) {
            attempts.clear();
        }
    }

    private record RateLimitEntry(long windowStart, int count) {
    }
}
