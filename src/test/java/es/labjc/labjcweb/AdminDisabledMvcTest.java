package es.labjc.labjcweb;

import es.labjc.labjcweb.controller.AdminContentController;
import es.labjc.labjcweb.security.JwtUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Comprueba el comportamiento de producción con el panel nuevo apagado
 * (labjc.admin.web.enabled=false): ni la página ni su API responden,
 * pero lo que usa admin.labjc.es sigue funcionando.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "labjc.admin.web.enabled=false")
@DisplayName("Panel Admin – interruptor apagado")
class AdminDisabledMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private ApplicationContext context;

    private String bearer() {
        return "Bearer " + jwtUtil.generateToken("testadmin");
    }

    @Test
    @DisplayName("GET /admin devuelve 404")
    void paginaAdmin_404() throws Exception {
        mockMvc.perform(get("/admin")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("AdminContentController no se crea")
    void controladorDeContenidos_noExiste() {
        assertEquals(0, context.getBeanNamesForType(AdminContentController.class).length);
    }

    @ParameterizedTest(name = "{0} {1} devuelve 404 aunque el token sea válido")
    @CsvSource({
            "GET, /api/admin/overview",
            "GET, /api/admin/messages",
            "DELETE, /api/admin/messages/1",
            "POST, /api/admin/posts",
            "PATCH, /api/admin/apps/1/toggle"
    })
    void apiDeContenidos_conToken_404(String method, String path) throws Exception {
        mockMvc.perform(request(HttpMethod.valueOf(method), path)
                        .header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("El login y las estadísticas de admin.labjc.es siguen funcionando")
    void loginYEstadisticas_siguenActivos() throws Exception {
        mockMvc.perform(post("/api/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"testadmin\",\"password\":\"testpassword\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/stats/downloads/total")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk());
    }
}
