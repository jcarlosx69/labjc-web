package es.labjc.labjcweb;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.util.List;

import es.labjc.labjcweb.repository.DownloadableAppRepository;
import es.labjc.labjcweb.service.DownloadService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Comprueba el comportamiento de producción con la sección de descargas
 * desactivada (labjc.downloads.enabled=false).
 * @TestPropertySource tiene prioridad sobre application-test.properties.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "labjc.downloads.enabled=false")
@DisplayName("DownloadController – descargas desactivadas")
class DownloadsDisabledMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DownloadableAppRepository appRepository;

    @MockitoBean
    private DownloadService downloadService;

    @Test
    @DisplayName("GET /descargas responde 200 con lista vacía y sin consultar la BD")
    void descargas_desactivadas_listaVacia() throws Exception {
        mockMvc.perform(get("/descargas"))
                .andExpect(status().isOk())
                .andExpect(view().name("descargas"))
                // La plantilla mostrará "Aún no hay aplicaciones disponibles"
                .andExpect(model().attribute("apps", List.of()));

        // Con el interruptor apagado no se debe leer la tabla de apps
        verify(appRepository, never()).findAll();
    }

    @Test
    @DisplayName("GET /descargar/{id} devuelve 404 sin contar ni registrar la descarga")
    void descargar_desactivado_404() throws Exception {
        // ID 9 = antiguo enlace de "Celador Test" en la sección Novedades
        mockMvc.perform(get("/descargar/9"))
                .andExpect(status().isNotFound());

        // No debe incrementarse el contador ni escribirse en download_log
        verify(downloadService, never()).incrementAndGetApp(anyLong(), anyString());
    }
}