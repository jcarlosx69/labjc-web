package es.labjc.labjcweb.controller;

import es.labjc.labjcweb.security.JwtUtil;
import es.labjc.labjcweb.service.AdminLoginRateLimiterService;
import es.labjc.labjcweb.util.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/auth")
public class AdminAuthController {

    private final JwtUtil jwtUtil;
    private final AdminLoginRateLimiterService loginRateLimiter;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    // Credenciales inyectadas desde properties
    @Value("${labjc.admin.username}")
    private String adminUsername;

    @Value("${labjc.admin.password}")
    private String adminPassword;

    public AdminAuthController(JwtUtil jwtUtil, AdminLoginRateLimiterService loginRateLimiter) {
        this.jwtUtil = jwtUtil;
        this.loginRateLimiter = loginRateLimiter;
    }

    /**
     * Endpoint de login del panel admin.
     * Soporta contraseña en texto plano (comparación en tiempo constante)
     * o hash BCrypt ($2a$/$2b$/$2y$) en labjc.admin.password.
     * Protegido con rate limiting por IP tras intentos fallidos.
     */
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> credentials,
                                   HttpServletRequest request) {

        String clientIp = ClientIpResolver.resolve(request);
        if (loginRateLimiter.isBlocked(clientIp)) {
            return ResponseEntity.status(429)
                    .body(Map.of("error", "Demasiados intentos fallidos. Espera unos minutos."));
        }

        String username = credentials != null ? credentials.get("username") : null;
        String password = credentials != null ? credentials.get("password") : null;

        if (username != null && password != null
                && safeEquals(adminUsername, username)
                && matchesPassword(password)) {
            loginRateLimiter.reset(clientIp);
            String token = jwtUtil.generateToken(username);
            return ResponseEntity.ok(Map.of("token", token, "username", username));
        }

        loginRateLimiter.recordFailure(clientIp);
        return ResponseEntity.status(401).body(Map.of("error", "Credenciales incorrectas"));
    }

    private boolean matchesPassword(String rawPassword) {
        if (adminPassword == null || rawPassword == null) {
            return false;
        }
        if (adminPassword.startsWith("$2a$") || adminPassword.startsWith("$2b$") || adminPassword.startsWith("$2y$")) {
            return passwordEncoder.matches(rawPassword, adminPassword);
        }
        return safeEquals(adminPassword, rawPassword);
    }

    private boolean safeEquals(String expected, String actual) {
        if (expected == null || actual == null) {
            return false;
        }
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                actual.getBytes(StandardCharsets.UTF_8));
    }
}
