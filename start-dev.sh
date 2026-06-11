#!/bin/bash
echo "🚀 Arrancando entorno de desarrollo labjc-web..."

# Arrancar MariaDB
docker compose up -d
echo "⏳ Esperando a que MariaDB esté lista..."
sleep 5

# Cargar variables y arrancar Spring Boot
export $(cat .env | xargs) && mvn spring-boot:run
