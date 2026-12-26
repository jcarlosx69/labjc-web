package es.labjc.labjcweb.controller;

import es.labjc.labjcweb.model.BlogPost;
import es.labjc.labjcweb.model.DownloadableApp;
import es.labjc.labjcweb.repository.BlogPostRepository;
import es.labjc.labjcweb.repository.DownloadableAppRepository;
import es.labjc.labjcweb.service.SiteStatsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@Controller // <-- OJO: Es @Controller, no @RestController
public class WelcomeController {

    @Autowired
    private SiteStatsService statsService;

    @Autowired
    private BlogPostRepository blogPostRepository;

    @Autowired
    private DownloadableAppRepository appRepository;

    @Value("${labjc.downloads.enabled:false}")
    private boolean downloadsEnabled;

    @GetMapping("/") // <-- Responde a la URL raíz: http://labjc.es/
    public String welcome(Model model) {

        // 1. Incrementa el contador y obtiene el nuevo valor
        long visitCount = statsService.incrementVisitCount();

        // 2. Carga últimas entradas del blog y apps activas (respetando el interruptor global)
        List<BlogPost> recentPosts = blogPostRepository.findTop3ByOrderByCreatedAtDesc();
        List<DownloadableApp> featuredApps = downloadsEnabled
                ? appRepository.findByActivoTrue()
                : List.of();

        // 3. Pasa los valores a la plantilla HTML
        model.addAttribute("totalVisits", visitCount);
        model.addAttribute("recentPosts", recentPosts);
        model.addAttribute("featuredApps", featuredApps);
        model.addAttribute("activeNav", "inicio");

        // 4. Devuelve el nombre del archivo HTML
        // (Spring + Thymeleaf buscarán: /resources/templates/index.html)
        return "index";
    }
}