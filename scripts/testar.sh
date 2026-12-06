#!/usr/bin/env bash
# Executa todos os testes. Os de integração e o ponta a ponta exigem os motores e a aplicação no ar
# (./iniciar.sh em outro terminal); sem eles, são pulados com aviso.
set -uo pipefail
RAIZ="$(cd "$(dirname "$0")/.." && pwd)"
[ -f "$RAIZ/.env" ] && set -a && source "$RAIZ/.env" && set +a
export MOTOR_REGIME_REGULAR_URL=${MOTOR_REGIME_REGULAR_URL:-http://localhost:8080/api}
export MOTOR_SIMPLES_NACIONAL_URL=${MOTOR_SIMPLES_NACIONAL_URL:-http://localhost:8082/api}
export BASE_OFICIAL_ARQUIVO=${BASE_OFICIAL_ARQUIVO:-$RAIZ/motores/calculadora-rtc-regime-regular/calculadora/db/calculadora-pro.db}
APP=${APP_URL:-http://localhost:${PORTA:-8090}}
falhas=0
passo() { echo; echo "================ $1 ================"; }

passo "Backend — testes unitários e de API"
(cd "$RAIZ/backend" && mvn -q -B test) || falhas=$((falhas+1))

passo "Frontend — verificação de tipos e testes"
(cd "$RAIZ/frontend" && npx tsc -b && npx vitest run) || falhas=$((falhas+1))

if curl -sf -o /dev/null "$MOTOR_REGIME_REGULAR_URL/calculadora/dados-abertos/versao" && curl -sf -o /dev/null "$MOTOR_SIMPLES_NACIONAL_URL/versao"; then
  passo "Integração com os motores oficiais"
  (cd "$RAIZ/backend" && mvn -q -B -Pintegracao test) || falhas=$((falhas+1))
else
  echo; echo "!! Motores fora do ar: testes de integração pulados."
fi

if curl -sf -o /dev/null "$APP/actuator/health"; then
  passo "Ponta a ponta no navegador"
  (cd "$RAIZ/frontend" && node e2e/conferencia.e2e.cjs "$APP") || falhas=$((falhas+1))
else
  echo; echo "!! Aplicação fora do ar: teste ponta a ponta pulado."
fi

echo; [ $falhas -eq 0 ] && echo "TODOS OS TESTES PASSARAM" || echo "FALHAS: $falhas etapa(s)"
exit $falhas
