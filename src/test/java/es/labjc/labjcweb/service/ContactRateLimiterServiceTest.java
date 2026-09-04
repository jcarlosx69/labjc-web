package es.labjc.labjcweb.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("ContactRateLimiterService – unitario")
class ContactRateLimiterServiceTest {

    private ContactRateLimiterService rateLimiter;

    @BeforeEach
    void setUp() {
        rateLimiter = new ContactRateLimiterService();
    }

    @Test
    @DisplayName("Permite el primer envío de una IP")
    void primerEnvio_sePermite() {
        assertTrue(rateLimiter.isAllowed("192.168.1.1"));
    }

    @Test
    @DisplayName("Bloquea un segundo envío inmediato de la misma IP (intervalo mínimo)")
    void segundoEnvioInmediato_seBloquea() {
        assertTrue(rateLimiter.isAllowed("192.168.1.2"));
        // Ráfaga: el bot reenvía el mismo mensaje en menos de 1 segundo
        assertFalse(rateLimiter.isAllowed("192.168.1.2"));
        assertFalse(rateLimiter.isAllowed("192.168.1.2"));
    }

    @Test
    @DisplayName("Distintas IPs no se afectan entre sí")
    void ipsDistintas_sonIndependientes() {
        assertTrue(rateLimiter.isAllowed("10.0.0.1"));
        assertTrue(rateLimiter.isAllowed("10.0.0.2"));
    }

    @Test
    @DisplayName("Bloquea al superar el máximo de envíos en la ventana, aunque respete el intervalo mínimo")
    void superaMaximoEnVentana_seBloquea() throws Exception {
        String ip = "192.168.1.3";

        // Simula 3 envíos ya registrados hace más de MIN_INTERVAL_SECONDS
        // pero dentro de la ventana de 10 minutos, sin esperar en tiempo real
        java.lang.reflect.Field mapField = ContactRateLimiterService.class.getDeclaredField("requestMap");
        mapField.setAccessible(true);
        @SuppressWarnings("unchecked")
        java.util.Map<String, java.util.List<java.time.Instant>> requestMap =
                (java.util.Map<String, java.util.List<java.time.Instant>>) mapField.get(rateLimiter);

        java.time.Instant now = java.time.Instant.now();
        java.util.List<java.time.Instant> timestamps = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        timestamps.add(now.minusSeconds(300));
        timestamps.add(now.minusSeconds(200));
        timestamps.add(now.minusSeconds(100));
        requestMap.put(ip, timestamps);

        // Ya hay 3 envíos (el máximo permitido) dentro de la ventana: se bloquea
        assertFalse(rateLimiter.isAllowed(ip));
    }
}
