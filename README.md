# 🪵 labjc.es

[![CI/CD](https://github.com/jcarlosx69/labjc-web/actions/workflows/deploy.yml/badge.svg)](https://github.com/jcarlosx69/labjc-web/actions/workflows/deploy.yml)
![Java 17](https://img.shields.io/badge/Java-17-0e5a62)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-0e5a62)
![Thymeleaf](https://img.shields.io/badge/Thymeleaf-3-0e5a62)
![MariaDB](https://img.shields.io/badge/MariaDB-0e5a62)
![Tests](https://img.shields.io/badge/tests-83-2e7d32)

**De la madera al código** · Blog técnico y portfolio personal

> Web personal en producción en [labjc.es](https://labjc.es): blog técnico y portfolio con Spring Boot 3.5, Thymeleaf y MariaDB, autoalojada en un servidor propio detrás de Cloudflare Tunnel. Un pipeline de GitHub Actions ejecuta 83 tests automatizados (unitarios, de integración con MockMvc y E2E con Selenium) y, solo si pasan, despliega en el servidor mediante un runner autoalojado.

## Estado del proyecto

- ✅ **En producción** en [labjc.es](https://labjc.es).
- ✅ **Despliegue continuo**: cada push a `main` ejecuta los tests y, si todo está en verde, despliega la nueva versión en el servidor.
- ✅ **Sección de descargas activa**: apps Android, sobre todo tests para preparar oposiciones del Servicio Canario de la Salud, y, para iPhone, una [versión web del test de Celador](https://test.labjc.es/celador/).
- 💤 **Panel de administración apagado** en producción. El código está en el repositorio, detrás de un interruptor de configuración.
- 👉 Para probarla: [Pruébalo en local](#pruébalo-en-local).

---

## Sobre este proyecto

Después de treinta años trabajando la madera, empecé una segunda carrera como desarrollador. **"De la madera al código"** es el nombre que le di a esa transición, y labjc.es fue su primera pieza.

Quería una web que no fuera una plantilla en un servicio de terceros, sino algo construido y mantenido por mí de punta a punta: el código, la base de datos, el servidor, el despliegue y la seguridad. Mantenerla en producción ha traído problemas reales que no salen en un tutorial. Llegó spam automatizado al formulario de contacto y hubo que defenderlo en capas. Detrás de Cloudflare Tunnel todas las peticiones parecían venir de `127.0.0.1` y hubo que recuperar la IP real de cada visitante. Y cada cambio tenía que llegar al servidor sin romper lo que ya funcionaba.

Los proyectos posteriores cubren lo que esta web no: [TallerAPI](https://github.com/jcarlosx69/tallerapi) (API REST con contenedores y despliegue en AWS) y [Regalos 3D](https://github.com/jcarlosx69/regalos3d) (aplicación fullstack con Angular).

## Qué hace

- **Portfolio y página de inicio** con la presentación del proyecto y de mi perfil.
- **Blog técnico**: listado y detalle de artículos guardados en MariaDB.
- **Formulario de contacto** con protección antispam en varias capas (ver [Seguridad del formulario](#seguridad-del-formulario-de-contacto)).
- **Sección de descargas** de apps Android, con guía de instalación, límite de descargas por IP y registro de cada descarga para estadísticas. Enlaza también a la versión web de los tests, una PWA hecha con Angular en un proyecto aparte.
- **API REST de administración** bajo `/api/admin`, protegida con JWT y con límite de intentos de acceso: login, estadísticas de descargas y gestión de artículos, apps y mensajes.
- **Panel de administración** en `/admin`, que usa esa API. La página y la gestión de contenidos están apagadas por defecto (`labjc.admin.web.enabled`).
- **Health check** público con Spring Boot Actuator (`/actuator/health`).

## Capturas

| Inicio | Blog |
| --- | --- |
| ![Página de inicio](docs/img/inicio.png) | ![Blog](docs/img/blog.png) |

![Formulario de contacto](docs/img/contacto.png)

## Arquitectura

```mermaid
flowchart LR
    V["Visitante"] -->|"HTTPS"| CF["Cloudflare<br/>DNS · TLS"]
    CF -->|"Cloudflare Tunnel"| T

    subgraph S["Servidor propio (Debian)"]
        T["cloudflared"] --> APP["labjc-web<br/>Spring Boot · servicio systemd"]
        APP -->|"JPA / Hibernate"| DB[("MariaDB")]
        R["Runner autoalojado<br/>de GitHub Actions"]
    end

    subgraph GH["GitHub Actions"]
        direction TB
        P["Push a main"] --> TEST["Job test<br/>runner de GitHub"]
        TEST -->|"solo si pasan"| DEP["Job deploy"]
    end

    DEP -.->|"se ejecuta en"| R
    R -->|"compila el JAR,<br/>lo sustituye y reinicia"| APP
```

- **Entrada del tráfico.** Las peticiones llegan a Cloudflare, que gestiona el DNS y el certificado TLS, y viajan hasta el servidor por Cloudflare Tunnel. `cloudflared` abre la conexión desde dentro hacia Cloudflare, así que la aplicación no necesita IP pública fija ni redirección de puertos para servir la web.
- **Aplicación.** Un único JAR de Spring Boot ejecutado como servicio de systemd. Las credenciales (base de datos, secreto JWT, usuario de administración) se inyectan como variables de entorno del servicio y nunca están en el repositorio: `application-prod.properties` solo contiene referencias a ellas.
- **Despliegue.** El workflow [`deploy.yml`](.github/workflows/deploy.yml) tiene dos jobs. `test` se ejecuta en un runner de GitHub y publica el informe JUnit. `deploy` depende de él (`needs: test`) y se ejecuta en un runner autoalojado en el propio servidor: compila el JAR, sustituye el anterior y reinicia el servicio. Si un test falla, no se despliega nada.

## Stack tecnológico

| Capa | Tecnología |
| --- | --- |
| Lenguaje | Java 17 |
| Framework | Spring Boot 3.5 (Web, Data JPA, Security, Actuator) |
| Vistas | Thymeleaf, Bootstrap 5 y CSS propio |
| Base de datos | MariaDB (H2 en memoria para los tests) |
| Seguridad | Spring Security: CSRF en la web, JWT (JJWT 0.12.6) en la API de administración |
| Testing | JUnit 5, Mockito, MockMvc, Selenium WebDriver |
| CI/CD | GitHub Actions con runner autoalojado |
| Infraestructura | Servidor Debian propio, systemd, Cloudflare Tunnel |
| Build | Maven (con Maven Wrapper) |

## Seguridad del formulario de contacto

El formulario recibió spam automatizado en producción. La defensa se construyó por capas, comprobando cada una antes de añadir la siguiente:

| Capa | Qué frena |
| --- | --- |
| Token CSRF | Envíos que no proceden de un formulario servido por la propia web (responde 403) |
| Honeypot | Bots que rellenan todos los campos, incluido uno oculto que ninguna persona ve |
| Campo testigo | Peticiones POST lanzadas directamente contra el endpoint sin cargar la página |
| Valores de ejemplo | Envíos que dejan sin cambiar los textos de ejemplo de los campos |
| Rate limiting por IP | Ráfagas desde una misma IP: intervalo mínimo entre envíos y máximo de envíos por ventana de tiempo |

Todos los bloqueos, salvo el de CSRF, son **silenciosos**: el bot recibe la misma página de confirmación que un usuario real, así que no obtiene pistas para ajustar su ataque. Cada mensaje aceptado guarda la IP real y el User-Agent del remitente para poder analizar intentos futuros.

## Tests y CI

```bash
./mvnw test
```

La suite tiene **83 tests automatizados** en 14 clases:

| Tipo | Clases | Qué cubre |
| --- | --- | --- |
| Unitarios (17) | `ContactRateLimiterServiceTest`, `SiteStatsServiceTest`, `FileNameValidatorTest` | Límites del rate limiter, contador de visitas, validación de nombres de archivo |
| Integración con MockMvc (60) | `RouteAccessTest`, `ContactControllerMvcTest`, `DownloadControllerMvcTest`, `DownloadsDisabledMvcTest`, `BlogControllerMvcTest`, `PageMetadataMvcTest`, `AdminApiMvcTest`, `AdminDisabledMvcTest`, `AdminOriginTest` | Acceso público y privado a cada ruta, formulario completo (capas antispam, CSRF, errores), descargas activadas y desactivadas, blog, título y descripción de cada página, y API de administración encendida y apagada |
| E2E con Selenium (5) | `LabJCEndToEndTest` | Flujos reales en Chrome sin interfaz: navegación, blog, descargas y envío del formulario de contacto |
| Contexto (1) | `LabjcWebApplicationTests` | Arranque completo de la aplicación |

Los tests usan el perfil `test`, con H2 en memoria y credenciales ficticias, así que no necesitan MariaDB. Los E2E necesitan Google Chrome instalado; WebDriverManager descarga el driver correspondiente. En el CI se ejecutan en cada push a `main` y bloquean el despliegue si alguno falla.

## Pruébalo en local

**Requisitos:** JDK 17 o 21, Docker o Podman con Compose y, solo para los tests E2E, Google Chrome.

```bash
git clone https://github.com/jcarlosx69/labjc-web.git
cd labjc-web
cp .env.example .env     # credenciales de desarrollo; coinciden con compose.yml
./start-dev.sh           # arranca MariaDB en un contenedor y después la aplicación
```

La web queda disponible en `http://localhost:8080`. Al arrancar por primera vez, Hibernate crea las tablas en una base de datos vacía, así que el blog y las descargas aparecen sin contenido. El formulario de contacto funciona desde el primer momento y guarda los mensajes en esa base de datos.

- **Ver el panel de administración:** arranca con `LABJC_ADMIN_WEB_ENABLED=true ./start-dev.sh` y entra en `http://localhost:8080/admin` con el usuario y la contraseña de tu `.env`.
- **Si el puerto 8080 está ocupado:** `SERVER_PORT=8085 ./start-dev.sh`.
- **Si el puerto 3306 está ocupado:** detén la otra base de datos antes de lanzar el script.
- **Para parar el entorno:** `Ctrl+C` y después `docker compose down` (o `podman compose down`). Los datos se conservan para la próxima vez.

Las credenciales de `.env.example` son **solo para desarrollo local**. En producción se definen como variables de entorno del servicio.

## Decisiones técnicas

- **IP real detrás de Cloudflare Tunnel.** Como todo el tráfico entra por el túnel, `getRemoteAddr()` devuelve siempre `127.0.0.1`. [`ClientIpResolver`](src/main/java/es/labjc/labjcweb/util/ClientIpResolver.java) lee la cabecera `CF-Connecting-IP` (con `X-Forwarded-For` como alternativa). Sin él, el rate limiting habría tratado a todos los visitantes como uno solo.
- **Rechazo silencioso del spam.** Devolver un error le diría al bot qué ha fallado. Redirigir a la página de éxito no le da información.
- **CSRF con cookie y token resuelto a tiempo.** El token se guarda en cookie para respetar la política sin sesión. Un filtro propio fuerza su resolución justo después de `CsrfFilter`, porque en páginas grandes Tomcat podía enviar la respuesta antes de que Thymeleaf generara el campo `_csrf` y la cookie no llegaba a guardarse.
- **CSRF solo donde aplica.** Las rutas web de Thymeleaf usan CSRF; la API `/api/**` queda exenta porque se autentica con JWT en cabecera, sin cookies.
- **Tests fuera del servidor.** Los tests se ejecutan en un runner de GitHub y el runner autoalojado solo compila y despliega. El servidor de producción nunca ejecuta código de prueba ni Chrome.
- **Desactivar sin borrar.** La sección de descargas y el panel de administración tienen cada uno su interruptor de configuración (`labjc.downloads.enabled` y `labjc.admin.web.enabled`). Apagarlos no borra código ni datos, y cada app se publica o se retira por separado con un campo en la base de datos.

## Próximos pasos

- Pasar de `ddl-auto=update` a un esquema versionado con migraciones, como en TallerAPI y Regalos 3D.
- `sitemap.xml` para los buscadores.

## Contacto

**Juan Carlos**
Carpintero de oficio, desarrollador fullstack junior (Java + Angular).

- GitHub: [@jcarlosx69](https://github.com/jcarlosx69)
- Portfolio: [labjc.es](https://labjc.es)

---

*Este proyecto forma parte de "De la madera al código": treinta años construyendo en madera, ahora construyendo en código.*
