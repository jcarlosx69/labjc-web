package es.labjc.labjcweb;

import es.labjc.labjcweb.model.BlogPost;
import es.labjc.labjcweb.repository.BlogPostRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@DisplayName("Título y descripción de cada página")
class PageMetadataMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BlogPostRepository blogPostRepository;

    @ParameterizedTest(name = "{0} tiene su propio título y descripción")
    @CsvSource(delimiter = '|', value = {
            "/|labjc.es — De la madera al código|Laboratorio digital de Juan Carlos",
            "/blog|Blog · labjc.es|Apuntes técnicos",
            "/descargas|Descargas · labjc.es|Apps de test",
            "/contacto|Contacto · labjc.es|Escríbeme si tienes"
    })
    void paginas_metadatosPropios(String path, String title, String description) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "<meta property=\"og:title\" content=\"" + title + "\"")))
                .andExpect(content().string(containsString(
                        "<meta name=\"description\" content=\"" + description)))
                .andExpect(content().string(containsString(
                        "<meta property=\"og:description\" content=\"" + description)));
    }

    @Test
    @DisplayName("Un artículo usa su título y su extracto, con las comillas bien escapadas")
    void articulo_metadatosPropios() throws Exception {
        when(blogPostRepository.findById(1L)).thenReturn(Optional.of(
                new BlogPost("Depurar \"a mano\" & sin prisa", "<p>Primer <b>párrafo</b> del artículo.</p>")));

        mockMvc.perform(get("/blog/1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("content=\"Depurar &quot;a mano&quot; &amp; sin prisa\"")))
                .andExpect(content().string(containsString("content=\"Primer párrafo del artículo.\"")));
    }
}
