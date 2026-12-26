package es.labjc.labjcweb.service;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rate limiter específico para intentos fallidos de login en /api/admin/auth/login.
 * Frena ataques de fuerza bruta por IP sin interferir en inicios de sesión válidos.
 */
@Service
public class AdminLoginRateLimiterService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long WINDOW_SECONDS = 600; // 10 minutos

    private final Map<String, List<Instant>> failedAttempts = new ConcurrentHashMap<>();

    public boolean isBlocked(String ip) {
        List<Instant> attempts = failedAttempts.get(ip);
        if (attempts == null) {
            return false;
        }
        Instant cutoff = Instant.now().minusSeconds(WINDOW_SECONDS);
        synchronized (attempts) {
            attempts.removeIf(t -> t.isBefore(cutoff));
            return attempts.size() >= MAX_FAILED_ATTEMPTS;
        }
    }

    public void recordFailure(String ip) {
        Instant now = Instant.now();
        Instant cutoff = now.minusSeconds(WINDOW_SECONDS);
        List<Instant> attempts = failedAttempts.computeIfAbsent(
                ip, k -> Collections.synchronizedList(new ArrayList<>()));
        synchronized (attempts) {
            attempts.removeIf(t -> t.isBefore(cutoff));
            attempts.add(now);
        }
    }

    public void reset(String ip) {
        failedAttempts.remove(ip);
    }
}
