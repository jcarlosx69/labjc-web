package es.labjc.labjcweb.exception;

// Excepción personalizada que se lanza cuando una IP supera
// el límite de descargas. Será capturada por GlobalExceptionHandler
// para redirigir al usuario con un mensaje amigable.
public class RateLimitExceededException extends RuntimeException {
    public RateLimitExceededException(String message) {
        super(message);
    }
}