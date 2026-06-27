package es.labjc.labjcweb.exception;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

// Captura excepciones globales y redirige con mensajes amigables
// en lugar de mostrar páginas de error genéricas del navegador
@ControllerAdvice
public class GlobalExceptionHandler {

  // Captura RateLimitExceededException y redirige a /descargas
  // con un parámetro que activará el mensaje de aviso en la vista
  @ExceptionHandler(RateLimitExceededException.class)
  public String handleRateLimit(RedirectAttributes redirectAttributes) {
    redirectAttributes.addFlashAttribute("rateLimitExceeded", true);
    return "redirect:/descargas";
  }
}