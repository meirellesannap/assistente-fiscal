#!/usr/bin/env bash
# Compila o frontend (gerado dentro do backend) e o backend (JAR único).
set -euo pipefail
RAIZ="$(cd "$(dirname "$0")/.." && pwd)"
if command -v npm >/dev/null 2>&1; then
  echo ">> Frontend"
  (cd "$RAIZ/frontend" && { [ -d node_modules ] || npm ci --no-audit --no-fund; } && npm run build)
elif [ -f "$RAIZ/backend/src/main/resources/static/index.html" ]; then
  echo ">> Frontend: usando a versão já compilada que acompanha o projeto (Node.js não instalado)"
else
  echo "Node.js não encontrado e não há interface compilada. Instale o Node.js 22+." >&2; exit 1
fi
echo ">> Backend"
(cd "$RAIZ/backend" && mvn -q -B clean package -DskipTests)
ls -lh "$RAIZ/backend/target/assistente-fiscal.jar"
