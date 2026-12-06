#!/usr/bin/env bash
# Baixa as calculadoras oficiais da Receita Federal nas versões fixadas, gera o banco de dados oficial
# (Flyway, conforme o README de cada repositório) e compila os JARs.
# Não altera o código dos motores. Requer Java 25, git e acesso a github.com e ao Maven Central.
set -euo pipefail
RAIZ="$(cd "$(dirname "$0")/.." && pwd)"
source "$RAIZ/motores/versoes.env"
cd "$RAIZ/motores"

preparar() { # nome repo commit
  local nome=$1 repo=$2 commit=$3
  if [ ! -d "$nome/.git" ]; then
    echo ">> Clonando $nome"
    git clone --quiet "$repo" "$nome"
  fi
  echo ">> $nome: commit $commit"
  git -C "$nome" fetch --quiet origin
  git -C "$nome" checkout --quiet "$commit"
}

preparar calculadora-rtc-regime-regular "$MOTOR_RR_REPO" "$MOTOR_RR_COMMIT"
preparar calculadora-rtc-simples-nacional "$MOTOR_SN_REPO" "$MOTOR_SN_COMMIT"

echo ">> Gerando o banco oficial (Regime Regular)"
(cd calculadora-rtc-regime-regular && mkdir -p calculadora/db && ./mvnw -q flyway:migrate -Dflyway.configFiles=./flyway/flyway-pro.conf --batch-mode --errors)

echo ">> Gerando o banco oficial (Simples Nacional) com os scripts do repositório do Regime Regular"
rm -rf calculadora-rtc-simples-nacional/flyway
cp -r calculadora-rtc-regime-regular/flyway calculadora-rtc-simples-nacional/flyway
(cd calculadora-rtc-simples-nacional && mkdir -p calculadora/db && ./mvnw -q flyway:migrate -Dflyway.configFiles=./flyway/flyway-pro.conf --batch-mode --errors)

echo ">> Compilando os motores (testes oficiais: rode './mvnw test' em cada pasta)"
(cd calculadora-rtc-regime-regular && ./mvnw -q -B clean package -DskipTests)
(cd calculadora-rtc-simples-nacional && ./mvnw -q -B clean package -DskipTests)

ls -lh calculadora-rtc-regime-regular/target/*.jar calculadora-rtc-simples-nacional/target/*.jar \
  calculadora-rtc-regime-regular/calculadora/db/calculadora-pro.db
echo ">> Motores prontos."
