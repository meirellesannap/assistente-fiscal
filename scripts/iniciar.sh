#!/usr/bin/env bash
# Inicia tudo em uma máquina: os dois motores oficiais e a aplicação.
# Uso: ./iniciar.sh            → produção local (aplicação em http://localhost:8090)
#      ./iniciar.sh --dev      → também sobe o frontend com recarga automática (http://localhost:5173)
# Configuração: copie .env.exemplo para .env e ajuste.
set -euo pipefail
RAIZ="$(cd "$(dirname "$0")/.." && pwd)"
[ -f "$RAIZ/.env" ] && set -a && source "$RAIZ/.env" && set +a

PORTA_RR=${PORTA_MOTOR_REGIME_REGULAR:-8080}
PORTA_SN=${PORTA_MOTOR_SIMPLES_NACIONAL:-8082}
export PORTA=${PORTA:-8090}
export MOTOR_REGIME_REGULAR_URL=${MOTOR_REGIME_REGULAR_URL:-http://localhost:$PORTA_RR/api}
export MOTOR_SIMPLES_NACIONAL_URL=${MOTOR_SIMPLES_NACIONAL_URL:-http://localhost:$PORTA_SN/api}
export BASE_OFICIAL_ARQUIVO=${BASE_OFICIAL_ARQUIVO:-$RAIZ/motores/calculadora-rtc-regime-regular/calculadora/db/calculadora-pro.db}
export MONITORAMENTO_DIRETORIO=${MONITORAMENTO_DIRETORIO:-$RAIZ/dados-tecnicos}
LOGS="$RAIZ/logs"; mkdir -p "$LOGS" "$MONITORAMENTO_DIRETORIO"
JAVA=${JAVA_HOME:+$JAVA_HOME/bin/}java
# Os motores só aceitam conexões da própria máquina (não ficam expostos na rede)
ENDERECO_MOTORES=${ENDERECO_MOTORES:-127.0.0.1}

RR="$RAIZ/motores/calculadora-rtc-regime-regular"; SN="$RAIZ/motores/calculadora-rtc-simples-nacional"
if [ ! -f "$BASE_OFICIAL_ARQUIVO" ] || ! ls "$RR"/target/*.jar >/dev/null 2>&1; then
  echo "Motores ainda não preparados. Rode primeiro: scripts/preparar-motores.sh"; exit 1
fi
[ -f "$RAIZ/backend/target/assistente-fiscal.jar" ] || "$RAIZ/scripts/compilar.sh"

PIDS=()
encerrar() { echo; echo "Encerrando…"; kill "${PIDS[@]}" 2>/dev/null || true; wait 2>/dev/null; }
trap encerrar EXIT INT TERM

aguardar() { # nome url
  for _ in $(seq 1 90); do curl -sf -o /dev/null "$2" && { echo "   $1 pronto"; return 0; }; sleep 1; done
  echo "   $1 não respondeu; veja $LOGS"; return 1
}

echo ">> Motor oficial — Regime Regular (porta $PORTA_RR)"
(cd "$RR" && exec "$JAVA" -Dspring.profiles.active=offline -Dserver.address="$ENDERECO_MOTORES" -Dserver.port="$PORTA_RR" -jar target/api-regime-geral.jar) >"$LOGS/motor-regime-regular.log" 2>&1 &
PIDS+=($!)
echo ">> Motor oficial — Simples Nacional (porta $PORTA_SN)"
(cd "$SN" && exec "$JAVA" -Dspring.profiles.active=offline -Dserver.address="$ENDERECO_MOTORES" -Dserver.port="$PORTA_SN" -jar target/api-simples-nacional.jar) >"$LOGS/motor-simples-nacional.log" 2>&1 &
PIDS+=($!)
aguardar "Regime Regular" "http://localhost:$PORTA_RR/api/calculadora/dados-abertos/versao"
aguardar "Simples Nacional" "http://localhost:$PORTA_SN/api/versao"

echo ">> Assistente Fiscal (porta $PORTA)"
(cd "$RAIZ/backend" && exec "$JAVA" -jar target/assistente-fiscal.jar) >"$LOGS/assistente-fiscal.log" 2>&1 &
PIDS+=($!)
aguardar "Assistente Fiscal" "http://localhost:$PORTA/actuator/health"

if [ "${1:-}" = "--dev" ]; then
  echo ">> Frontend de desenvolvimento (porta 5173)"
  (cd "$RAIZ/frontend" && exec npx vite --port 5173) >"$LOGS/frontend-dev.log" 2>&1 &
  PIDS+=($!)
  echo "Acesse: http://localhost:5173"
else
  echo "Acesse: http://localhost:$PORTA"
fi
echo "Pressione Ctrl+C para encerrar."
wait
