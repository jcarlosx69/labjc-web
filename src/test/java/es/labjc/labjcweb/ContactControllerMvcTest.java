package es.labjc.labjcweb;

import es.labjc.labjcweb.repository.ContactMessageRepository;
import es.labjc.labjcweb.model.ContactMessage;
import es.labjc.labjcweb.service.ContactRateLimiterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("ContactController – integración MockMvc")
class ContactControllerMvcTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private ContactMessageRepository contactRepository;

        // Mockeamos el rate limiter de contacto para que no interfiera en los
        // tests existentes (en producción sí limita, en tests siempre se permite)
        @MockitoBean
        private ContactRateLimiterService contactRateLimiterService;

        @BeforeEach
        void configurarMocks() {
                when(contactRateLimiterService.isAllowed(anyString())).thenReturn(true);
        }

        // ── GET /contacto ─────────────────────────────────────────────────

        @Test
        @DisplayName("GET /contacto devuelve HTTP 200 y el formulario")
        void getContacto_status200() throws Exception {
                mockMvc.perform(get("/contacto"))
                                .andExpect(status().isOk())
                                .andExpect(view().name("contacto"))
                                .andExpect(model().attributeExists("contactMessage"));
        }

        // ── GET /contacto-exito ───────────────────────────────────────────

        @Test
        @DisplayName("GET /contacto-exito devuelve HTTP 200")
        void getContactoExito_status200() throws Exception {
                mockMvc.perform(get("/contacto-exito"))
                                .andExpect(status().isOk())
                                .andExpect(view().name("contacto-exito"));
        }

        // ── POST /contacto ────────────────────────────────────────────────

        @Test
        @DisplayName("POST /contacto con datos válidos redirige a confirmación")
        void postContacto_datosValidos_redirige() throws Exception {
                // Simulamos que el repositorio guarda sin problemas
                when(contactRepository.save(any(ContactMessage.class)))
                                .thenAnswer(inv -> inv.getArgument(0));

                mockMvc.perform(post("/contacto")
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param("senderName", "Juan Test")
                                .param("senderEmail", "juan@test.com")
                                .param("message", "Mensaje de prueba desde los tests automatizados")
                                // Simula un envío legítimo: honeypot vacío + campo testigo correcto
                                .param("website", "")
                                .param("form_source", "labjc-contacto-web")
                                .with(csrf()))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/contacto-exito"));

                // Verificamos que se llamó a save() exactamente una vez
                verify(contactRepository, times(1)).save(any(ContactMessage.class));
        }

        @Test
        @DisplayName("POST /contacto conserva entero un mensaje de 5000 caracteres")
        void postContacto_mensajeLargo_seGuardaEntero() throws Exception {
                String mensaje = "a".repeat(5000);

                ContactMessage guardado = enviarYCapturar("Juan Test", mensaje, "Mozilla/5.0");

                assertEquals(mensaje, guardado.getMessage());
                assertEquals("Mozilla/5.0", guardado.getUserAgent());
        }

        @Test
        @DisplayName("POST /contacto recorta lo que no cabe en la BD en vez de fallar")
        void postContacto_camposExcesivos_seRecortan() throws Exception {
                ContactMessage guardado = enviarYCapturar(
                                "n".repeat(300), "a".repeat(20_000), "u".repeat(600));

                assertEquals(255, guardado.getSenderName().length());
                assertEquals(10_000, guardado.getMessage().length());
                assertEquals(512, guardado.getUserAgent().length());
        }

        // Envía el formulario como un usuario legítimo y devuelve lo que se guarda
        private ContactMessage enviarYCapturar(String nombre, String mensaje, String userAgent)
                        throws Exception {
                mockMvc.perform(post("/contacto")
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .header("User-Agent", userAgent)
                                .param("senderName", nombre)
                                .param("senderEmail", "juan@test.com")
                                .param("message", mensaje)
                                .param("website", "")
                                .param("form_source", "labjc-contacto-web")
                                .with(csrf()))
                                .andExpect(redirectedUrl("/contacto-exito"));

                ArgumentCaptor<ContactMessage> captor = ArgumentCaptor.forClass(ContactMessage.class);
                verify(contactRepository).save(captor.capture());
                return captor.getValue();
        }

        @Test
        @DisplayName("POST /contacto con honeypot relleno se bloquea sin guardar")
        void postContacto_honeypotRelleno_bloqueaSinGuardar() throws Exception {
                mockMvc.perform(post("/contacto")
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param("senderName", "Bot Test")
                                .param("senderEmail", "bot@test.com")
                                .param("message", "Mensaje enviado por un bot")
                                // El bot rellena el campo trampa: debe ser rechazado
                                .param("website", "http://spam.example")
                                .param("form_source", "labjc-contacto-web")
                                .with(csrf()))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/contacto-exito"));

                verify(contactRepository, never()).save(any(ContactMessage.class));
        }

        @Test
        @DisplayName("POST /contacto sin el campo honeypot (POST directo) se bloquea sin guardar")
        void postContacto_sinHoneypot_bloqueaSinGuardar() throws Exception {
                mockMvc.perform(post("/contacto")
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param("senderName", "Bot Test")
                                .param("senderEmail", "bot@test.com")
                                .param("message", "Mensaje enviado por un bot sin cargar el HTML")
                                // No se envía el campo "website" en absoluto
                                .param("form_source", "labjc-contacto-web")
                                .with(csrf()))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/contacto-exito"));

                verify(contactRepository, never()).save(any(ContactMessage.class));
        }

        @Test
        @DisplayName("POST /contacto bloqueado por el rate limiter se bloquea sin guardar")
        void postContacto_rateLimiterBloquea_bloqueaSinGuardar() throws Exception {
                // Simula que esta IP ya superó el límite de envíos (p.ej. la
                // segunda petición de una ráfaga de duplicados)
                when(contactRateLimiterService.isAllowed(anyString())).thenReturn(false);

                mockMvc.perform(post("/contacto")
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param("senderName", "Juan Test")
                                .param("senderEmail", "juan@test.com")
                                .param("message", "Segundo envío inmediato desde la misma IP")
                                .param("website", "")
                                .param("form_source", "labjc-contacto-web")
                                .with(csrf()))
                                .andExpect(status().is3xxRedirection())
                                .andExpect(redirectedUrl("/contacto-exito"));

                verify(contactRepository, never()).save(any(ContactMessage.class));
        }

        @Test
        @DisplayName("POST /contacto sin token CSRF se rechaza con 403")
        void postContacto_sinCsrf_403() throws Exception {
                mockMvc.perform(post("/contacto")
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param("senderName", "Juan Test")
                                .param("senderEmail", "juan@test.com")
                                .param("message", "Mensaje sin token CSRF")
                                .param("website", "")
                                .param("form_source", "labjc-contacto-web"))
                                // Sin .with(csrf()): debe ser rechazado por el filtro CSRF
                                .andExpect(status().isForbidden());

                verify(contactRepository, never()).save(any(ContactMessage.class));
        }

        @Test
        @DisplayName("POST /contacto cuando el repositorio falla lanza excepción")
        void postContacto_repositorioFalla_lanzaExcepcion() {
                // Simulamos que la BD está caída
                when(contactRepository.save(any(ContactMessage.class)))
                                .thenThrow(new RuntimeException("Fallo simulado de BD"));

                assertThrows(Exception.class, () -> mockMvc.perform(post("/contacto")
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param("senderName", "Juan Test")
                                .param("senderEmail", "juan@test.com")
                                .param("message", "Mensaje cuando la BD está caída")
                                // Simula un envío legítimo para que la petición llegue a save()
                                .param("website", "")
                                .param("form_source", "labjc-contacto-web")
                                .with(csrf())));
        }
}