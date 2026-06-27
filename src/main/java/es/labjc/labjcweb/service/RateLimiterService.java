package es.labjc.labjcweb.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class RateLimiterService {

    // Máximo de descargas permitidas por IP en la ventana de tiempo
    private static final int MAX_REQUESTS = 5;

    // Ventana de tiempo en segundos (1 minuto)
    private static final long WINDOW_SECONDS = 60;

    // Intervalo mínimo en segundos entre descargas de la misma IP
    // Un bot hace varias en <1s, un usuario real tarda más de 2s entre clics
    private static final long MIN_INTERVAL_SECONDS = 2;

    // Mapa en memoria: IP -> lista de timestamps de sus descargas recientes
    private final Map<String, List<Instant>> requestMap = new ConcurrentHashMap<>();

    /**
     * Comprueba si la IP puede realizar una descarga.
     * Aplica dos controles:
     *   1. Intervalo mínimo entre descargas (MIN_INTERVAL_SECONDS)
     *   2. Máximo de descargas en la ventana de tiempo (MAX_REQUESTS / WINDOW_SECONDS)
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

            // Control 1: intervalo mínimo entre descargas
            // Compara la última descarga registrada con el momento actual
            if (!timestamps.isEmpty()) {
                Instant lastRequest = timestamps.get(timestamps.size() - 1);
                long secondsSinceLast = now.getEpochSecond() - lastRequest.getEpochSecond();
                if (secondsSinceLast < MIN_INTERVAL_SECONDS) {
                    return false; // Demasiado rápido, se bloquea
                }
            }

            // Control 2: máximo de descargas en la ventana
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