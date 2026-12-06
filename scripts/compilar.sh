#!/usr/bin/env bash
# Compila o frontend (gerado dentro do backend) e o backend (JAR único).
set -euo pipefail
RAIZ="$(cd "$(dirname "$0")/.." && pwd)"
echo ">> Frontend"
(cd "$RAIZ/frontend" && { [ -d node_modules ] || npm ci --no-audit --no-fund; } && npm run build)
echo ">> Backend"
(cd "$RAIZ/backend" && mvn -q -B clean package -DskipTests)
ls -lh "$RAIZ/backend/target/assistente-fiscal.jar"
