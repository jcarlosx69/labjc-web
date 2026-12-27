package es.labjc.labjcweb;

import es.labjc.labjcweb.security.JwtUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Comprueba que el panel funciona desde su propio dominio. El navegador envía
 * la cabecera Origin en los POST y PATCH aunque la página y la API compartan
 * dominio. Aquí el servidor es localhost y el origen https://labjc.es: no
 * coinciden, igual que puede ocurrir en producción detrás del túnel.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "labjc.admin.web.enabled=true")
@DisplayName("Panel Admin – peticiones con cabecera Origin")
class AdminOriginTest {

    private static final String SITE = "https://labjc.es";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @Test
    @DisplayName("El login desde labjc.es funciona")
    void login_desdeLaWeb_200() throws Exception {
        mockMvc.perform(post("/api/admin/auth/login")
                        .header("Origin", SITE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"testadmin\",\"password\":\"testpassword\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Un PATCH desde labjc.es llega al controlador")
    void patch_desdeLaWeb_llegaAlControlador() throws Exception {
        // 404 porque la app no existe; un 403 sería un rechazo por el origen
        mockMvc.perform(patch("/api/admin/apps/999999/toggle")
                        .header("Origin", SITE)
                        .header("Authorization", "Bearer " + jwtUtil.generateToken("testadmin")))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Un dominio ajeno no recibe permiso CORS")
    void preflight_dominioAjeno_sinPermiso() throws Exception {
        mockMvc.perform(options("/api/admin/auth/login")
                        .header("Origin", "https://otra.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
