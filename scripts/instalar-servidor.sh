#!/usr/bin/env bash
# Instalador para um servidor Ubuntu 24.04 novo (VPS) — publica a ferramenta na internet com HTTPS.
#
# Uso (no terminal do servidor, como administrador):
#   curl -fsSL <endereço deste arquivo> | sudo bash -s -- <endereço do repositório git> [domínio]
#
# Sem domínio, usa um endereço automático baseado no IP do servidor (ex.: 203-0-113-10.sslip.io).
# O que faz: instala Java 25, Maven, git e Caddy (HTTPS automático); baixa o projeto e as calculadoras
# oficiais; compila; cria o serviço que inicia sozinho com o servidor. Pode ser executado de novo para atualizar.
set -euo pipefail

REPO=${1:?Informe o endereço do repositório git do projeto}
DOMINIO=${2:-}
DESTINO=/opt/assistente-fiscal
DADOS=/var/lib/assistente-fiscal
USUARIO=assistente
TESTE=${INSTALADOR_TESTE:-0}   # 1 = não configura serviço nem HTTPS (usado nos testes do instalador)

[ "$(id -u)" -eq 0 ] || { echo "Execute como administrador (sudo)."; exit 1; }
. /etc/os-release
[ "${VERSION_ID:-}" = "24.04" ] || echo "Aviso: testado no Ubuntu 24.04; este servidor é $PRETTY_NAME."

echo "==> 1/6 Instalando os programas necessários"
export DEBIAN_FRONTEND=noninteractive
apt-get update -qq
apt-get install -y -qq openjdk-25-jdk-headless maven git curl ca-certificates >/dev/null
[ "$TESTE" = 1 ] || apt-get install -y -qq caddy >/dev/null
export JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64

echo "==> 2/6 Baixando o projeto"
como() { runuser -u "$USUARIO" -- env JAVA_HOME="$JAVA_HOME" HOME=/home/$USUARIO "$@"; }
id "$USUARIO" >/dev/null 2>&1 || useradd --system --create-home --home-dir /home/$USUARIO --shell /usr/sbin/nologin "$USUARIO"
if [ -d "$DESTINO/.git" ]; then
  como git -C "$DESTINO" pull --quiet --ff-only
else
  git clone --quiet "$REPO" "$DESTINO"
  chown -R "$USUARIO:" "$DESTINO"
fi
mkdir -p "$DADOS" && chown -R "$USUARIO:" "$DADOS"

echo "==> 3/6 Preparando as calculadoras oficiais da Receita Federal (alguns minutos)"
como bash "$DESTINO/scripts/preparar-motores.sh" >/tmp/assistente-preparar.log 2>&1 \
  || { echo "Falhou. Detalhes em /tmp/assistente-preparar.log"; exit 1; }

echo "==> 4/6 Compilando a aplicação"
rm -f "$DESTINO/backend/target/assistente-fiscal.jar"
como bash "$DESTINO/scripts/compilar.sh" >/tmp/assistente-compilar.log 2>&1 \
  || { echo "Falhou. Detalhes em /tmp/assistente-compilar.log"; exit 1; }

echo "==> 5/6 Configurando"
if [ ! -f "$DESTINO/.env" ]; then
  cat >"$DESTINO/.env" <<CONF
# Gerado pelo instalador em $(date -I). Ver .env.exemplo para todas as opções.
SERVER_ADDRESS=127.0.0.1
PORTA=8090
MONITORAMENTO_DIRETORIO=$DADOS
CNPJ_PROVEDOR=brasilapi
APP_ADMIN_TOKEN=$(head -c 32 /dev/urandom | od -An -tx1 | tr -d ' \n')
CONF
  chown "$USUARIO:" "$DESTINO/.env"; chmod 600 "$DESTINO/.env"
fi

if [ "$TESTE" = 1 ]; then
  echo "==> Modo de teste: serviço e HTTPS não configurados."
  exit 0
fi

cat >/etc/systemd/system/assistente-fiscal.service <<SERV
[Unit]
Description=Assistente Fiscal Inteligente
After=network-online.target
Wants=network-online.target

[Service]
User=$USUARIO
WorkingDirectory=$DESTINO
Environment=JAVA_HOME=$JAVA_HOME
ExecStart=$DESTINO/scripts/iniciar.sh
Restart=on-failure
RestartSec=10

[Install]
WantedBy=multi-user.target
SERV
systemctl daemon-reload
systemctl enable --quiet assistente-fiscal
systemctl restart assistente-fiscal

echo "==> 6/6 Ativando o HTTPS"
if [ -z "$DOMINIO" ]; then
  IP=$(curl -fsS https://api.ipify.org || curl -fsS https://ifconfig.me)
  DOMINIO="${IP//./-}.sslip.io"
fi
cat >/etc/caddy/Caddyfile <<CADDY
$DOMINIO {
	encode gzip
	request_body {
		max_size 64KB
	}
	reverse_proxy 127.0.0.1:8090
}
CADDY
systemctl restart caddy

printf "Aguardando a ferramenta iniciar"
for _ in $(seq 1 180); do curl -sf -o /dev/null http://127.0.0.1:8090/actuator/health && break; printf "."; sleep 2; done
echo
if curl -sf -o /dev/null http://127.0.0.1:8090/actuator/health; then
  echo "============================================================"
  echo " PRONTO! Acesse: https://$DOMINIO"
  echo " (o certificado HTTPS pode levar 1 minuto para ser emitido)"
  echo " Chave da área de revisão: veja APP_ADMIN_TOKEN em $DESTINO/.env"
  echo "============================================================"
else
  echo "A ferramenta não respondeu. Veja: journalctl -u assistente-fiscal -n 50 e $DESTINO/logs/"
  exit 1
fi
