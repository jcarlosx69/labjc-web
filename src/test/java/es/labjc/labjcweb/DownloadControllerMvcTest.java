package es.labjc.labjcweb;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;

import java.util.List;
import java.util.Optional;

import es.labjc.labjcweb.model.DownloadableApp;
import es.labjc.labjcweb.repository.DownloadableAppRepository;
import es.labjc.labjcweb.service.DownloadService;
import es.labjc.labjcweb.service.RateLimiterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;


@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("DownloadController – integración MockMvc")
class DownloadControllerMvcTest {

    @Autowired
    private MockMvc mockMvc;

    // Mockeamos los dos beans que usa el controlador
    @MockitoBean
    private DownloadableAppRepository appRepository;

    @MockitoBean
    private DownloadService downloadService;

    //Mockeamos el rate limiter para que no interfiera en los tests
    //En proucción si limita, pero en tests siempre permitimos la petición
    @MockitoBean
    private RateLimiterService rateLimiterService;

    @BeforeEach
    void configurarMocks(){
        //El rate limiter siempre permite en tests pars on interferir
        //con los códigos de respuesta que se están verificando
        when(rateLimiterService.isAllowed(anyString())).thenReturn(true);
    }

    // ── /descargas ────────────────────────────────────────────────────

    @Test
    @DisplayName("GET /descargas devuelve HTTP 200 y la vista correcta")
    void getDescargas_status200() throws Exception {
        DownloadableApp app = new DownloadableApp();
        app.setId(1L);
        app.setAppName("Test SCS App");
        app.setDescription("App de test para oposiciones SCS");
        app.setFileName("test-scs-v1.apk");
        app.setDownloadCount(10L);
        app.setActivo(true);

        when(appRepository.findByActivoTrue()).thenReturn(List.of(app));

        mockMvc.perform(get("/descargas"))
                .andExpect(status().isOk())
                .andExpect(view().name("descargas"))
                .andExpect(model().attributeExists("apps"))
                // El contador total se retiró de la vista: ya no debe enviarse
                .andExpect(model().attributeDoesNotExist("totalDownloads"));
    }

    @Test
    @DisplayName("GET /descargas con lista vacía no da error")
    void getDescargas_listaVacia_sinError() throws Exception {
        when(appRepository.findByActivoTrue()).thenReturn(List.of());

        mockMvc.perform(get("/descargas"))
                .andExpect(status().isOk())
                .andExpect(view().name("descargas"));
    }

    // ── /descargar/{id} ───────────────────────────────────────────────

    @Test
    @DisplayName("GET /descargar/{id} con ID inexistente devuelve 404")
    void descargar_idInexistente_404() throws Exception {
        // Desde el paso 3, el controlador comprueba primero si la app existe
        // y está activa (appRepository.findById) antes de llamar al servicio.
        // Sin stub, Mockito devuelve Optional.empty() por defecto, que es
        // justo el caso que queremos probar: ID que no existe en absoluto.
        mockMvc.perform(get("/descargar/9999"))
                .andExpect(status().isNotFound());

        // No debe llegar a incrementar el contador ni registrar el log
        verify(downloadService, never()).incrementAndGetApp(anyLong(), anyString());
    }

    @Test
    @DisplayName("GET /descargar/{id} con fileName con '..' devuelve 400")
    void descargar_pathTraversalEnBD_400() throws Exception {
        // Simulamos un registro en BD con fileName malicioso, pero activo
        // (si no, la comprobación del paso 3 la bloquearía antes con 404
        // y nunca llegaríamos a probar la validación del fileName)
        DownloadableApp appMaliciosa = new DownloadableApp();
        appMaliciosa.setId(2L);
        appMaliciosa.setFileName("../../etc/passwd");
        appMaliciosa.setActivo(true);

        when(appRepository.findById(2L)).thenReturn(Optional.of(appMaliciosa));
        when(downloadService.incrementAndGetApp(eq(2L), anyString()))
                .thenReturn(appMaliciosa);

        mockMvc.perform(get("/descargar/2"))
                .andExpect(status().isBadRequest()); // HTTP 400
    }
}