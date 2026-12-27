package es.labjc.labjcweb.controller;

import es.labjc.labjcweb.model.BlogPost;
import es.labjc.labjcweb.model.ContactMessage;
import es.labjc.labjcweb.model.DownloadableApp;
import es.labjc.labjcweb.repository.BlogPostRepository;
import es.labjc.labjcweb.repository.ContactMessageRepository;
import es.labjc.labjcweb.repository.DownloadableAppRepository;
import es.labjc.labjcweb.service.SiteStatsService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Endpoints REST de administración (protegidos por JWT bajo /api/admin/**):
 * resumen, gestión de entradas del blog, aplicaciones descargables y mensajes de contacto.
 *
 * Usa el mismo interruptor que la página /admin: si labjc.admin.web.enabled no es
 * true, Spring no crea este controlador y sus rutas no existen (404 aunque el
 * token sea válido). El login y las estadísticas no dependen de él y siguen
 * activos, protegidos con límite de intentos y token.
 */
@RestController
@ConditionalOnProperty(name = "labjc.admin.web.enabled", havingValue = "true")
@RequestMapping("/api/admin")
public class AdminContentController {

    private final SiteStatsService siteStatsService;
    private final BlogPostRepository blogPostRepository;
    private final DownloadableAppRepository appRepository;
    private final ContactMessageRepository contactRepository;

    @Value("${labjc.downloads.enabled:false}")
    private boolean downloadsEnabled;

    public AdminContentController(SiteStatsService siteStatsService,
                                  BlogPostRepository blogPostRepository,
                                  DownloadableAppRepository appRepository,
                                  ContactMessageRepository contactRepository) {
        this.siteStatsService = siteStatsService;
        this.blogPostRepository = blogPostRepository;
        this.appRepository = appRepository;
        this.contactRepository = contactRepository;
    }

    // ── RESUMEN GENERAL ───────────────────────────────────────────────

    @GetMapping("/overview")
    public Map<String, Object> getOverview() {
        List<DownloadableApp> allApps = appRepository.findAll();
        long activeApps = allApps.stream().filter(DownloadableApp::isActivo).count();
        long totalDownloads = allApps.stream().mapToLong(DownloadableApp::getDownloadCount).sum();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("totalVisits", siteStatsService.getVisitCount());
        data.put("totalDownloads", totalDownloads);
        data.put("activeAppsCount", activeApps);
        data.put("totalAppsCount", allApps.size());
        data.put("totalPosts", blogPostRepository.count());
        data.put("unreadMessages", contactRepository.countByReadFalse());
        data.put("totalMessages", contactRepository.count());
        data.put("downloadsEnabled", downloadsEnabled);
        return data;
    }

    // ── GESTIÓN DEL BLOG ──────────────────────────────────────────────

    @GetMapping("/posts")
    public List<BlogPost> listPosts() {
        return blogPostRepository.findAllByOrderByCreatedAtDesc();
    }

    @PostMapping("/posts")
    public ResponseEntity<?> createPost(@RequestBody Map<String, String> payload) {
        String title = payload != null ? trimOrNull(payload.get("title")) : null;
        String content = payload != null ? trimOrNull(payload.get("content")) : null;
        if (title == null || content == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "El título y el contenido son obligatorios."));
        }
        BlogPost post = new BlogPost(title, content);
        post.setCreatedAt(LocalDateTime.now());
        return ResponseEntity.ok(blogPostRepository.save(post));
    }

    @PutMapping("/posts/{id}")
    public ResponseEntity<?> updatePost(@PathVariable Long id, @RequestBody Map<String, String> payload) {
        BlogPost existing = blogPostRepository.findById(id).orElse(null);
        if (existing == null) {
            return ResponseEntity.notFound().build();
        }
        String title = payload != null ? trimOrNull(payload.get("title")) : null;
        String content = payload != null ? trimOrNull(payload.get("content")) : null;
        if (title == null || content == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "El título y el contenido son obligatorios."));
        }
        existing.setTitle(title);
        existing.setContent(content);
        return ResponseEntity.ok(blogPostRepository.save(existing));
    }

    @DeleteMapping("/posts/{id}")
    public ResponseEntity<?> deletePost(@PathVariable Long id) {
        if (!blogPostRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        blogPostRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    // ── GESTIÓN DE APPS (/descargas) ──────────────────────────────────

    @GetMapping("/apps")
    public List<DownloadableApp> listApps() {
        return appRepository.findAll(Sort.by(Sort.Direction.ASC, "id"));
    }

    @PostMapping("/apps")
    public ResponseEntity<?> createApp(@RequestBody Map<String, Object> payload) {
        String appName = payload != null ? trimOrNull(asString(payload.get("appName"))) : null;
        String description = payload != null ? trimOrNull(asString(payload.get("description"))) : null;
        String fileName = payload != null ? trimOrNull(asString(payload.get("fileName"))) : null;
        boolean activo = payload != null && Boolean.TRUE.equals(payload.get("activo"));

        if (appName == null || description == null || !isSafeFileName(fileName)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Nombre, descripción y nombre de archivo válido son obligatorios."));
        }
        DownloadableApp app = new DownloadableApp(appName, description, fileName);
        app.setActivo(activo);
        return ResponseEntity.ok(appRepository.save(app));
    }

    @PutMapping("/apps/{id}")
    public ResponseEntity<?> updateApp(@PathVariable Long id, @RequestBody Map<String, Object> payload) {
        DownloadableApp existing = appRepository.findById(id).orElse(null);
        if (existing == null) {
            return ResponseEntity.notFound().build();
        }
        String appName = payload != null ? trimOrNull(asString(payload.get("appName"))) : null;
        String description = payload != null ? trimOrNull(asString(payload.get("description"))) : null;
        String fileName = payload != null ? trimOrNull(asString(payload.get("fileName"))) : null;

        if (appName == null || description == null || !isSafeFileName(fileName)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Nombre, descripción y nombre de archivo válido son obligatorios."));
        }
        existing.setAppName(appName);
        existing.setDescription(description);
        existing.setFileName(fileName);
        if (payload != null && payload.containsKey("activo")) {
            existing.setActivo(Boolean.TRUE.equals(payload.get("activo")));
        }
        return ResponseEntity.ok(appRepository.save(existing));
    }

    @PatchMapping("/apps/{id}/toggle")
    public ResponseEntity<?> toggleApp(@PathVariable Long id) {
        DownloadableApp existing = appRepository.findById(id).orElse(null);
        if (existing == null) {
            return ResponseEntity.notFound().build();
        }
        existing.setActivo(!existing.isActivo());
        return ResponseEntity.ok(appRepository.save(existing));
    }

    // ── MENSAJES DE CONTACTO ──────────────────────────────────────────

    @GetMapping("/messages")
    public List<ContactMessage> listMessages() {
        return contactRepository.findAllByOrderBySentAtDesc();
    }

    @PatchMapping("/messages/{id}/read")
    public ResponseEntity<?> toggleRead(@PathVariable Long id) {
        ContactMessage existing = contactRepository.findById(id).orElse(null);
        if (existing == null) {
            return ResponseEntity.notFound().build();
        }
        existing.setRead(!existing.isRead());
        return ResponseEntity.ok(contactRepository.save(existing));
    }

    @DeleteMapping("/messages/{id}")
    public ResponseEntity<?> deleteMessage(@PathVariable Long id) {
        if (!contactRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        contactRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    // ── UTILIDADES ────────────────────────────────────────────────────

    private boolean isSafeFileName(String fileName) {
        return fileName != null
                && !fileName.isBlank()
                && !fileName.contains("..")
                && !fileName.contains("/")
                && !fileName.contains("\\");
    }

    private String asString(Object val) {
        return val == null ? null : String.valueOf(val);
    }

    private String trimOrNull(String val) {
        if (val == null) {
            return null;
        }
        String trimmed = val.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
