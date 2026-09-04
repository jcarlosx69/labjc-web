package es.labjc.labjcweb.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rate limiter independiente para el formulario de contacto.
 * Estado propio (no comparte mapa con RateLimiterService) para no mezclar
 * el riesgo de descargas y de contacto.
 * Umbrales más estrictos que los de descargas: un usuario legítimo casi
 * nunca envía varios mensajes de contacto seguidos.
 */
@Service
public class ContactRateLimiterService {

    // Máximo de envíos permitidos por IP en la ventana de tiempo
    private static final int MAX_REQUESTS = 3;

    // Ventana de tiempo en segundos (10 minutos)
    private static final long WINDOW_SECONDS = 600;

    // Intervalo mínimo en segundos entre envíos de la misma IP
    // Un bot manda varios en <1s, un usuario real tarda mucho más en rellenar el formulario otra vez
    private static final long MIN_INTERVAL_SECONDS = 10;

    // Mapa en memoria: IP -> lista de timestamps de sus envíos recientes
    private final Map<String, List<Instant>> requestMap = new ConcurrentHashMap<>();

    /**
     * Comprueba si la IP puede enviar el formulario de contacto.
     * Aplica dos controles:
     *   1. Intervalo mínimo entre envíos (MIN_INTERVAL_SECONDS)
     *   2. Máximo de envíos en la ventana de tiempo (MAX_REQUESTS / WINDOW_SECONDS)
     * Devuelve true si se permite, false si se bloquea.
     */
    public boolean isAllowed(String ipAddress) {
        Instant now = Instant.now();
        Instant windowStart = now.minusSeconds(WINDOW_SECONDS);

        // Obtiene o crea la lista de timestamps para esta IP (thread-safe)
        List<Instant> timestamps = requestMap.computeIfAbsent(
                ipAddress, k -> Collections.synchronizedList(new ArrayList<>())
        );

        synchronized (timestamps) {
            // Elimina timestamps fuera de la ventana de tiempo
            timestamps.removeIf(t -> t.isBefore(windowStart));

            // Control 1: intervalo mínimo entre envíos
            // Compara el último envío registrado con el momento actual
            if (!timestamps.isEmpty()) {
                Instant lastRequest = timestamps.get(timestamps.size() - 1);
                long secondsSinceLast = now.getEpochSecond() - lastRequest.getEpochSecond();
                if (secondsSinceLast < MIN_INTERVAL_SECONDS) {
                    return false; // Demasiado rápido, se bloquea
                }
            }

            // Control 2: máximo de envíos en la ventana
            if (timestamps.size() >= MAX_REQUESTS) {
                return false; // Límite superado, se bloquea
            }

            // Pasa los dos controles, se registra y se permite
            timestamps.add(now);
            return true;
        }
    }

    /**
     * Limpia el mapa cada 10 minutos para liberar memoria
     * de IPs que ya no están activas.
     */
    @Scheduled(fixedDelay = 600_000)
    public void cleanup() {
        Instant windowStart = Instant.now().minusSeconds(WINDOW_SECONDS);
        requestMap.entrySet().removeIf(entry -> {
            synchronized (entry.getValue()) {
                entry.getValue().removeIf(t -> t.isBefore(windowStart));
                return entry.getValue().isEmpty();
            }
        });
    }
}
