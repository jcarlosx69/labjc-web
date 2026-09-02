package es.labjc.labjcweb.util;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Resuelve la IP real del cliente cuando la aplicación está detrás de
 * Cloudflare Tunnel. Como todo el tráfico llega a través de un túnel local,
 * request.getRemoteAddr() siempre devolvería 127.0.0.1 si no se usaran
 * las cabeceras que Cloudflare añade con la IP original del visitante.
 */
public class ClientIpResolver {

    // Evita que se pueda instanciar esta clase de utilidades
    private ClientIpResolver() {

    }

    /**
     * Obtiene la IP real del visitante siguiendo este orden de prioridad:
     * 1. CF-Connecting-IP: cabecera de Cloudflare con la IP real, sin proxies
     * intermedios.
     * 2. X-Forwarded-For: fallback si por algún motivo Cloudflare no la añadió;
     * puede contener varias IPs encadenadas, la primera es la del cliente original.
     * 3. request.getRemoteAddr(): último recurso, será 127.0.0.1 con Cloudflare
     * Tunnel.
     */
    public static String resolve(HttpServletRequest request) {
        String ipAddress = request.getHeader("CF-Connecting-IP");

        if (ipAddress == null || ipAddress.isBlank()) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                ipAddress = forwarded.split(",")[0].trim();
            } else {
                ipAddress = request.getRemoteAddr();
            }
        }

        return ipAddress;
    }
}