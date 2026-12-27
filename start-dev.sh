#!/bin/bash
# =====================================================================
# start-dev.sh - Arranca el entorno de desarrollo local de labjc-web
#
# 1. Comprueba que existe el fichero .env con las credenciales locales.
# 2. Levanta MariaDB en un contenedor (compose.yml) con Docker o Podman.
# 3. Espera a que MariaDB acepte conexiones.
# 4. Carga las variables del .env y arranca Spring Boot.
# =====================================================================

# Detiene el script ante cualquier error, variable sin definir o fallo
# en una tubería: mejor parar pronto que arrancar a medias
set -euo pipefail

# Trabaja siempre desde la carpeta del script, aunque se lance desde
# otra ruta (./labjc-web/start-dev.sh), para encontrar .env y compose.yml
cd "$(dirname "$0")"

echo "🚀 Arrancando entorno de desarrollo labjc-web..."

# --- 1. Fichero .env ---------------------------------------------------
# Sin .env, Spring fallaría con un error de placeholders poco claro.
# Mejor avisar aquí de qué falta y cómo crearlo.
if [[ ! -f .env ]]; then
    echo "❌ No existe el fichero .env"
    echo "   Créalo a partir de la plantilla y revisa sus valores:"
    echo "   cp .env.example .env"
    exit 1
fi

# --- 2. Motor de contenedores ------------------------------------------
# El README admite Docker o Podman: se usa el que esté instalado,
# dando prioridad a Docker
if command -v docker >/dev/null 2>&1; then
    ENGINE="docker"
elif command -v podman >/dev/null 2>&1; then
    ENGINE="podman"
else
    echo "❌ No se encuentra Docker ni Podman. Instala uno de los dos."
    exit 1
fi

echo "🐳 Levantando MariaDB con $ENGINE compose..."
"$ENGINE" compose up -d

# --- 3. Esperar a MariaDB ----------------------------------------------
# Un "sleep" fijo puede quedarse corto la primera vez (el contenedor
# inicializa la base de datos). Se reutiliza el mismo healthcheck.sh
# que usa compose.yml, con un máximo de 30 intentos (unos 60 segundos)
echo "⏳ Esperando a que MariaDB acepte conexiones..."
for intento in $(seq 1 30); do
    if "$ENGINE" exec labjc-mariadb healthcheck.sh --connect >/dev/null 2>&1; then
        echo "✅ MariaDB lista"
        break
    fi
    if [[ "$intento" -eq 30 ]]; then
        echo "❌ MariaDB no respondió a tiempo. Revisa el contenedor con:"
        echo "   $ENGINE logs labjc-mariadb"
        exit 1
    fi
    sleep 2
done

# --- 4. Variables de entorno y arranque ----------------------------------
# "set -a" exporta automáticamente cada variable que se defina a partir
# de aquí, y "source" lee el .env como un script: admite comentarios y
# líneas vacías, a diferencia del antiguo "export $(cat .env | xargs)"
set -a
source .env
set +a

# Maven Wrapper (./mvnw): funciona aunque no haya Maven instalado
# y usa siempre la misma versión de Maven que el CI
echo "🌱 Arrancando Spring Boot en http://localhost:8080 ..."
./mvnw spring-boot:run
