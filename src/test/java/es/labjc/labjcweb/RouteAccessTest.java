package es.labjc.labjcweb;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Qué ve un visitante sin autenticar según la ruta que pide.
 * Usa un servidor real (no MockMvc) para comprobar también la página de
 * error, que MockMvc no llega a pintar.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@DisplayName("Acceso a rutas sin autenticar")
class RouteAccessTest {

    @Autowired
    private TestRestTemplate rest;

    // Pide la ruta como lo haría un navegador
    private ResponseEntity<String> visitar(String path) {
        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(List.of(MediaType.TEXT_HTML, MediaType.ALL));
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }

    @ParameterizedTest(name = "{0} devuelve 404")
    @ValueSource(strings = { "/blgo", "/proyectos/uno", "/apis", "/wp-login.php" })
    void rutaInexistente_404(String path) {
        ResponseEntity<String> response = visitar(path);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertTrue(response.getBody().contains("Página no encontrada"));
    }

    @ParameterizedTest(name = "{0} sigue cerrada con 403")
    @ValueSource(strings = {
            "/api/admin/overview",
            "/api/admin/messages",
            "/api/admin/stats/downloads/total",
            "/api/inexistente",
            "/actuator",
            "/actuator/env"
    })
    void zonaPrivada_403(String path) {
        assertEquals(HttpStatus.FORBIDDEN, visitar(path).getStatusCode());
    }

    @ParameterizedTest(name = "{0} sigue siendo pública")
    @ValueSource(strings = { "/", "/blog", "/descargas", "/contacto", "/contacto-exito",
            "/css/app.css", "/images/logo-nav.png", "/images/apple-touch-icon.png",
            "/favicon.ico", "/robots.txt", "/actuator/health" })
    void rutaPublica_200(String path) {
        assertEquals(HttpStatus.OK, visitar(path).getStatusCode());
    }

    @Test
    @DisplayName("Un token inválido no abre la API")
    void tokenInvalido_403() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth("token-falso");

        ResponseEntity<String> response = rest.exchange("/api/admin/overview",
                HttpMethod.GET, new HttpEntity<>(headers), String.class);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }
}
