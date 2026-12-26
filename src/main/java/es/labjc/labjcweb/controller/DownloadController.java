package es.labjc.labjcweb.controller;

import es.labjc.labjcweb.model.DownloadableApp;
import es.labjc.labjcweb.repository.DownloadableAppRepository;
import es.labjc.labjcweb.service.DownloadService;
import es.labjc.labjcweb.service.RateLimiterService;
import es.labjc.labjcweb.util.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.PathResource;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.io.IOException;
import java.util.List;
import es.labjc.labjcweb.exception.RateLimitExceededException;

@Controller
public class DownloadController {

    @Autowired
    private DownloadableAppRepository appRepository;

    @Autowired
    private DownloadService downloadService;

    @Autowired
    private RateLimiterService rateLimiterService;

    // Ruta externa configurable donde se guardan los archivos descargables
    @Value("${labjc.downloads.path}")
    private String downloadsPath;

    // Interruptor de la sección de descargas (ver application.properties).
    // Si no está definida la propiedad, por seguridad vale false
    @Value("${labjc.downloads.enabled:false}")
    private boolean downloadsEnabled;

    // 1. Muestra la página HTML con la lista de descargas
    @GetMapping("/descargas")
    public String showDownloadsPage(Model model) {

        // Con las descargas desactivadas se envía una lista vacía y la
        // plantilla muestra "Aún no hay aplicaciones disponibles".
        // Con el interruptor encendido, solo se listan las apps marcadas
        // como activas (ver DownloadableApp.activo); el resto sigue en
        // la BD pero no se publica.
        List<DownloadableApp> apps = downloadsEnabled
                ? appRepository.findByActivoTrue()
                : List.of();

        model.addAttribute("apps", apps);
        model.addAttribute("activeNav", "descargas");
        // El contador total ("totalDownloads") se ha retirado de la vista

        return "descargas";
    }

    // 2. Maneja la descarga real, el contador y el registro del log
    @GetMapping("/descargar/{id}")
    public ResponseEntity<Resource> downloadFile(@PathVariable Long id,
                                                 HttpServletRequest request) throws IOException {

        // Descargas desactivadas globalmente: 404 sin tocar el contador ni el log,
        // así los enlaces antiguos (/descargar/9, /10, /11...) dejan de funcionar
        if (!downloadsEnabled) {
            return ResponseEntity.notFound().build();
        }

        // App concreta no activa: también 404. Así una app oculta en el
        // listado no se puede saltar la restricción entrando directo por
        // la URL (/descargar/{id} con un ID antiguo conocido)
        DownloadableApp requestedApp = appRepository.findById(id).orElse(null);
        if (requestedApp == null || !requestedApp.isActivo()) {
            return ResponseEntity.notFound().build();
        }

        // Resuelve la IP real del visitante (prioriza CF-Connecting-IP,
        // ver ClientIpResolver para el detalle del orden de prioridad)
        String ipAddress = ClientIpResolver.resolve(request);

        // Bloquea IPs que superan el límite de descargas o el intervalo mínimo.
        // Lanza excepción capturada por GlobalExceptionHandler que redirige
        // a /descargas con un mensaje amigable en lugar de error 429 en blanco
        if (!rateLimiterService.isAllowed(ipAddress)) {
            throw new RateLimitExceededException("Límite de descargas superado para IP: " + ipAddress);
        }

        // Filtra bots conocidos por User-Agent para no contaminar las estadísticas
        String userAgent = request.getHeader("User-Agent");
        if (userAgent != null && userAgent.toLowerCase().contains("bot")) {
            return ResponseEntity.status(403).build();
        }
        // Incrementa contador, registra log y obtiene la app
        DownloadableApp app = downloadService.incrementAndGetApp(id, ipAddress);

        String fileName = app.getFileName();

        // Validación básica del nombre de archivo (evita rutas tipo ../ o separadores)
        if (fileName == null || fileName.isBlank()
                || fileName.contains("..")
                || fileName.contains("/")
                || fileName.contains("\\")) {
            return ResponseEntity.badRequest().build();
        }

        // Prepara el archivo para ser descargado desde carpeta externa
        Path filePath = Paths.get(downloadsPath, fileName);
        Resource resource = new PathResource(filePath);

        if (!resource.exists()) {
            return ResponseEntity.notFound().build();
        }

        // Prepara la respuesta HTTP
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + fileName);

        // Devuelve la respuesta con el archivo
        return ResponseEntity.ok()
                .headers(headers)
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(resource);
    }
}