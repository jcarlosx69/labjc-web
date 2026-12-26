package es.labjc.labjcweb;

import es.labjc.labjcweb.model.BlogPost;
import es.labjc.labjcweb.repository.BlogPostRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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
@DisplayName("BlogController – detalle de artículo")
class BlogControllerMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BlogPostRepository blogPostRepository;

    @Test
    @DisplayName("GET /blog/{id} de un artículo existente devuelve 200 con su contenido")
    void articuloExistente_200() throws Exception {
        when(blogPostRepository.findById(1L))
                .thenReturn(Optional.of(new BlogPost("Título de prueba", "<p>Texto de prueba</p>")));

        mockMvc.perform(get("/blog/1"))
                .andExpect(status().isOk())
                .andExpect(view().name("post-detail"))
                .andExpect(content().string(containsString("Texto de prueba")));
    }

    @Test
    @DisplayName("GET /blog/{id} de un artículo inexistente devuelve 404 con su propia pantalla")
    void articuloInexistente_404() throws Exception {
        when(blogPostRepository.findById(999L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/blog/999"))
                .andExpect(status().isNotFound())
                .andExpect(view().name("post-detail"))
                .andExpect(content().string(containsString("Post no encontrado")));
    }
}
