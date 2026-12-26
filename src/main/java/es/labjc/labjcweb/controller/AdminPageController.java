package es.labjc.labjcweb.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.server.ResponseStatusException;

/**
 * Sirve la carcasa HTML del panel de administración (/admin).
 * No expone ningún dato en el HTML: toda la información se carga desde
 * /api/admin/** tras autenticarse con JWT.
 * Además, queda oculta (404) salvo que labjc.admin.web.enabled=true.
 */
@Controller
public class AdminPageController {

    @Value("${labjc.admin.web.enabled:false}")
    private boolean adminWebEnabled;

    @GetMapping("/admin")
    public String adminPanel() {
        if (!adminWebEnabled) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return "admin";
    }
}
