package es.labjc.labjcweb;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import es.labjc.labjcweb.service.AdminLoginRateLimiterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Panel Admin – autenticación JWT, rate limit y API REST")
class AdminApiMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AdminLoginRateLimiterService loginRateLimiter;

    @BeforeEach
    void limpiarRateLimiter() {
        loginRateLimiter.reset("127.0.0.1");
        loginRateLimiter.reset("10.0.0.99");
    }

    private String obtainValidToken() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/admin/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"testadmin\",\"password\":\"testpassword\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token", not(emptyOrNullString())))
                .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    @Test
    @DisplayName("GET /admin carga la carcasa HTML cuando está habilitada")
    void getAdminPage_habilitada_200() throws Exception {
        mockMvc.perform(get("/admin"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin"));
    }

    @Test
    @DisplayName("GET /api/admin/overview sin token JWT se bloquea con 403")
    void overviewSinJwt_403() throws Exception {
        mockMvc.perform(get("/api/admin/overview"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("POST /api/admin/auth/login con credenciales erróneas devuelve 401 y bloquea tras 5 fallos (429)")
    void loginFallido_yRateLimit() throws Exception {
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/admin/auth/login")
                            .header("CF-Connecting-IP", "10.0.0.99")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"testadmin\",\"password\":\"incorrecta\"}"))
                    .andExpect(status().isUnauthorized());
        }

        // 6.º intento desde la misma IP bloqueado con 429
        mockMvc.perform(post("/api/admin/auth/login")
                        .header("CF-Connecting-IP", "10.0.0.99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"testadmin\",\"password\":\"testpassword\"}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("Flujo completo con JWT: overview, CRUD de post y gestión de app")
    void flujoCompletoConJwt() throws Exception {
        String token = obtainValidToken();

        // 1. Overview
        mockMvc.perform(get("/api/admin/overview")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVisits").exists())
                .andExpect(jsonPath("$.downloadsEnabled").value(true));

        // 2. Crear, actualizar y borrar un post
        MvcResult postRes = mockMvc.perform(post("/api/admin/posts")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Post de prueba admin\",\"content\":\"<p>Contenido inicial</p>\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").isNumber())
                .andReturn();
        long postId = objectMapper.readTree(postRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/admin/posts/" + postId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Post editado\",\"content\":\"<p>Contenido editado</p>\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Post editado"));

        mockMvc.perform(delete("/api/admin/posts/" + postId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        // 3. Rechazar app con path traversal
        mockMvc.perform(post("/api/admin/apps")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appName\":\"Mala\",\"description\":\"Desc\",\"fileName\":\"../secreto.apk\",\"activo\":false}"))
                .andExpect(status().isBadRequest());

        // 4. Crear app válida y alternar estado activo
        MvcResult appRes = mockMvc.perform(post("/api/admin/apps")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appName\":\"Demo Admin\",\"description\":\"App de prueba\",\"fileName\":\"demo-admin.apk\",\"activo\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(false))
                .andReturn();
        long appId = objectMapper.readTree(appRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(patch("/api/admin/apps/" + appId + "/toggle")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo").value(true));

        // 5. Listar mensajes
        mockMvc.perform(get("/api/admin/messages")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }
}
