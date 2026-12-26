package es.labjc.labjcweb.controller;

import es.labjc.labjcweb.model.BlogPost;
import es.labjc.labjcweb.repository.BlogPostRepository;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

@Controller
public class BlogController {

    @Autowired
    private BlogPostRepository blogPostRepository;

    @GetMapping("/blog")
    public String blogList(Model model) {
        // 1. Busca TODOS los posts en la BBDD ordenados del más reciente al más antiguo
        List<BlogPost> posts = blogPostRepository.findAllByOrderByCreatedAtDesc();

        // 2. Los pasa a la plantilla
        model.addAttribute("posts", posts);
        model.addAttribute("activeNav", "blog");

        // 3. Devuelve el HTML (buscará /resources/templates/blog.html)
        return "blog";
    }

    @GetMapping("/blog/{id}")
    public String blogPost(@PathVariable Long id, Model model, HttpServletResponse response) {
        // 1. Busca el post por su ID
        BlogPost post = blogPostRepository.findById(id)
                .orElse(null);

        // Si no existe, la plantilla muestra "Post no encontrado". Se responde 404
        // para que los buscadores no indexen la página; con setStatus (y no
        // sendError) se conserva esa pantalla en vez de saltar a error.html
        if (post == null) {
            response.setStatus(HttpServletResponse.SC_NOT_FOUND);
        }

        // 2. Lo pasa a la plantilla
        model.addAttribute("post", post);
        model.addAttribute("activeNav", "blog");

        // 3. Devuelve el HTML (buscará /resources/templates/post-detail.html)
        return "post-detail";
    }
}