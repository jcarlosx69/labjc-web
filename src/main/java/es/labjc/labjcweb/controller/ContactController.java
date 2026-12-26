package es.labjc.labjcweb.controller;

import es.labjc.labjcweb.model.ContactMessage;
import es.labjc.labjcweb.repository.ContactMessageRepository;
import es.labjc.labjcweb.service.ContactRateLimiterService;
import jakarta.servlet.http.HttpServletRequest;
import es.labjc.labjcweb.util.ClientIpResolver;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDateTime;
import java.util.List;

@Controller
public class ContactController {

    @Autowired
    private ContactMessageRepository contactRepository;

    @Autowired
    private ContactRateLimiterService contactRateLimiterService;

    // 1. Muestra la página con el formulario
    @GetMapping("/contacto")
    public String showContactForm(Model model) {
        // Crea un objeto vacío para que Thymeleaf pueda rellenarlo
        model.addAttribute("contactMessage", new ContactMessage());
        model.addAttribute("activeNav", "contacto");
        return "contacto"; // Devuelve /resources/templates/contacto.html
    }

    // Lista de valores placeholder típicos que los bots envían sin modificar
    private static final List<String> PLACEHOLDER_NAMES = List.of("escribe tu nombre", "tu nombre", "your name",
            "nombre");
    private static final List<String> PLACEHOLDER_EMAILS = List.of("nombre@ejemplo.com", "email@ejemplo.com",
            "your@email.com", "ejemplo@ejemplo.com");

    // Tamaños máximos que se guardan. El formulario limita el mensaje a 5000
    // caracteres; aquí se deja el doble porque el navegador envía cada salto de
    // línea como dos (\r\n). 10.000 caracteres caben siempre en una columna TEXT.
    private static final int MAX_FIELD = 255;
    private static final int MAX_MESSAGE = 10_000;
    private static final int MAX_USER_AGENT = 512;

    // Recorta un texto que no cabe en su columna: es preferible guardar el
    // mensaje recortado que perderlo con un error 500
    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }

    // 2. Recibe los datos del formulario cuando el usuario lo envía
    @PostMapping("/contacto")
    public String submitContactForm(
            @ModelAttribute("contactMessage") ContactMessage contactMessage,
            @RequestParam(name = "website", required = false) String honeypot,
            @RequestParam(name = "form_source", required = false) String formSource,
            HttpServletRequest request) {

        // Capa 1 — Honeypot: un formulario legítimo SIEMPRE envía este campo
        // (está en el HTML, aunque oculto) y SIEMPRE vacío (ningún humano lo rellena).
        // Rechazamos si el campo no llega (POST directo sin cargar el HTML)
        // o si llega con contenido (bot que sí lo rellena).
        if (honeypot == null || !honeypot.isBlank()) {
            return "redirect:/contacto-exito"; // Silencioso: el bot cree que tuvo éxito
        }

        // Capa 1b — Campo testigo: confirma que el envío viene del formulario real.
        // Si falta o no coincide, es un POST directo al endpoint sin pasar por la
        // página.
        if (!"labjc-contacto-web".equals(formSource)) {
            return "redirect:/contacto-exito"; // Silencioso
        }

        // Capa 2 — Validación de placeholders: rechaza envíos con valores por defecto
        // El bot del registro enviό exactamente el texto del placeholder del campo
        String name = contactMessage.getSenderName();
        String email = contactMessage.getSenderEmail();

        if (name == null || PLACEHOLDER_NAMES.contains(name.toLowerCase().trim())) {
            return "redirect:/contacto-exito"; // Silencioso
        }
        if (email == null || PLACEHOLDER_EMAILS.contains(email.toLowerCase().trim())) {
            return "redirect:/contacto-exito"; // Silencioso
        }

        // Resuelve la IP real una sola vez: se usa tanto para el rate limiter
        // como para la trazabilidad del mensaje guardado
        String clientIp = ClientIpResolver.resolve(request);

        // Capa 3 — Rate limiting: bloquea ráfagas de envíos duplicados desde
        // la misma IP (bots con navegador real que sortean el honeypot).
        // Umbrales propios de contacto, más estrictos que los de descargas.
        if (!contactRateLimiterService.isAllowed(clientIp)) {
            return "redirect:/contacto-exito"; // Silencioso: el bot cree que tuvo éxito
        }

        // Establece la fecha de envío
        contactMessage.setSentAt(LocalDateTime.now());
        contactMessage.setRead(false);

        // Trazabilidad: registra IP real y User-Agent para poder analizar
        // futuros intentos de spam sin depender de logs externos
        contactMessage.setClientIp(clientIp);
        contactMessage.setUserAgent(truncate(request.getHeader("User-Agent"), MAX_USER_AGENT));

        // El maxlength del HTML se puede saltar: se asegura también en el servidor
        contactMessage.setSenderName(truncate(name, MAX_FIELD));
        contactMessage.setSenderEmail(truncate(email, MAX_FIELD));
        contactMessage.setMessage(truncate(contactMessage.getMessage(), MAX_MESSAGE));

        // Guarda el mensaje en la BBDD
        contactRepository.save(contactMessage);
        // Redirige al usuario a una página de "gracias"
        return "redirect:/contacto-exito";
    }

    // 3. Página de "Gracias"
    @GetMapping("/contacto-exito")
    public String contactSuccess() {
        return "contacto-exito"; // Devuelve /resources/templates/contacto-exito.html
    }
}