package es.labjc.labjcweb.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    // Zonas que responden 403, y no 404, a quien no está autenticado
    private static final RequestMatcher PRIVATE_AREA = new OrRequestMatcher(
            PathPatternRequestMatcher.withDefaults().matcher("/api/**"),
            PathPatternRequestMatcher.withDefaults().matcher("/actuator/**"));

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            // CSRF activo para las rutas web (Thymeleaf), que usan formularios
            // clásicos. La API REST bajo /api/** queda exenta: usa JWT vía
            // header, no cookies, así que CSRF no aporta nada ahí.
            // Repositorio en cookie (no sesión) para ser coherentes con la
            // política STATELESS: no forzamos sesión solo para el token CSRF.
            .csrf(csrf -> csrf
                .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                .ignoringRequestMatchers("/api/**"))

            // Spring Security carga el token CSRF de forma diferida: solo se
            // resuelve y se guarda en la cookie cuando algo llama a
            // CsrfToken.getToken() (p.ej. Thymeleaf al leer _csrf.token).
            // contacto.html es lo bastante grande como para que Tomcat haga
            // flush del buffer de respuesta (comprometiéndola) antes de llegar
            // al campo _csrf, que está cerca del final del formulario — para
            // entonces ya es tarde para añadir la cookie. Este filtro fuerza
            // la resolución del token justo después de CsrfFilter, antes de
            // que se escriba nada de la vista, para que la cookie siempre
            // se guarde a tiempo.
            .addFilterAfter(new OncePerRequestFilter() {
                @Override
                protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                        FilterChain filterChain) throws ServletException, IOException {
                    Object csrfToken = request.getAttribute(CsrfToken.class.getName());
                    if (csrfToken instanceof CsrfToken token) {
                        token.getToken();
                    }
                    filterChain.doFilter(request, response);
                }
            }, CsrfFilter.class)

            // Configuración CORS para permitir peticiones desde el panel React
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))

            // Sin sesiones HTTP: cada petición se autentica con el token JWT
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

            .authorizeHttpRequests(auth -> auth

                // ✅ Rutas públicas de la web Thymeleaf
                // (/admin solo sirve la carcasa de login; todos los datos viven tras /api/admin/** con JWT)
                .requestMatchers("/", "/blog/**", "/descargas/**",
                 "/descargar/**", "/contacto/**",
                 "/contacto-exito", "/admin", "/error", "/robots.txt", "/favicon.ico").permitAll()

                // ✅ Recursos estáticos (CSS, JS, imágenes)
                .requestMatchers("/css/**", "/js/**", "/images/**",
                                 "/webjars/**").permitAll()

                // ✅ Endpoint de login del panel admin — público para obtener token
                .requestMatchers("/api/admin/auth/**").permitAll()

                // ✅ Actuator: solo el health check es público
                .requestMatchers("/actuator/health").permitAll()

                // 🔒 Todo lo demás bajo /api/admin/** requiere JWT válido
                .requestMatchers("/api/admin/**").authenticated()

                // 🔒 Cualquier otra ruta no listada: también requiere autenticación
                .anyRequest().authenticated()
            )

            // Respuesta a quien no está autenticado y pide una ruta no pública.
            // En la web se responde 404: casi siempre es una dirección mal
            // escrita y "Acceso no permitido" confundía. La API y el actuator
            // conservan el 403. Los permisos no cambian: la ruta sigue
            // bloqueada, así que una página nueva que falte en la lista de
            // rutas públicas de arriba también saldrá como 404.
            .exceptionHandling(ex -> ex.authenticationEntryPoint((request, response, authException) ->
                response.sendError(PRIVATE_AREA.matches(request)
                        ? HttpServletResponse.SC_FORBIDDEN
                        : HttpServletResponse.SC_NOT_FOUND)))

            // Añadimos nuestro filtro JWT antes del filtro estándar de usuario/contraseña
            .addFilterBefore(jwtAuthenticationFilter,
                             UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * Configuración CORS: permite peticiones desde el panel React local (dev)
     * y desde admin.labjc.es (producción).
     * Ajusta los orígenes según tu dominio final.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();

        // Orígenes permitidos: React en local y el subdominio admin en producción
        config.setAllowedOrigins(List.of(
            "http://localhost:3000",     // React dev server
            "https://admin.labjc.es"    // Panel admin en producción
        ));

        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}