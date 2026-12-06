# Implantação

> A publicação na internet, **aberta e sem login**, foi autorizada pela responsável pelo projeto. Servidor, domínio e
> pagamento da hospedagem são providenciados por ela; nenhuma credencial foi criada pelo desenvolvimento.

## Opção recomendada — servidor na internet com instalador automático

Para quem não tem equipe de TI. Requisitos: um servidor (VPS) com **Ubuntu 24.04**, **4 GB de memória** ou mais
(a ferramenta usa cerca de 1,6 GB), portas 80 e 443 liberadas, e o projeto em um repositório git acessível pelo servidor.

No terminal do servidor (a maioria das hospedagens oferece um terminal no próprio site):

```bash
curl -fsSL https://raw.githubusercontent.com/<usuario>/<repositorio>/main/scripts/instalar-servidor.sh \
  | sudo bash -s -- https://github.com/<usuario>/<repositorio>.git
```

Em cerca de 10 minutos o instalador mostra o endereço, por exemplo `https://203-0-113-10.sslip.io` (endereço
automático pelo IP, com HTTPS). Com domínio próprio, passe-o como segundo parâmetro, depois de apontar o DNS para o servidor.

O que o instalador faz: instala Java 25, Maven, git e Caddy (HTTPS automático com Let's Encrypt); baixa o projeto e as
calculadoras oficiais; compila; cria o serviço `assistente-fiscal`, que inicia sozinho com o servidor. As calculadoras e a
aplicação só aceitam conexões da própria máquina; apenas o HTTPS fica público. Para **atualizar**, rode o mesmo comando.

Proteções para uso aberto: limite de 120 consultas e 30 conferências por minuto por IP (`LIMITE_REQUISICOES_POR_MINUTO`,
`LIMITE_CALCULOS_POR_MINUTO`), corpo das requisições limitado a 64 KB e área de revisão protegida por chave
(gerada pelo instalador em `/opt/assistente-fiscal/.env`).

Comandos úteis: `sudo systemctl status assistente-fiscal`, `sudo systemctl restart assistente-fiscal`,
`sudo journalctl -u assistente-fiscal -n 50`.

O instalador foi testado num Ubuntu 24.04 limpo (instalação, compilação, início pelo usuário do serviço,
calculadoras restritas à máquina local e teste ponta a ponta). A emissão do certificado HTTPS e o serviço systemd não
puderam ser testados no ambiente de desenvolvimento.

## Opção A — servidor Linux (testada)

1. Instale Java 25, Maven, Node.js 22 e git (ver [INSTALACAO.md](INSTALACAO.md)).
2. Copie o projeto para o servidor e rode `scripts/preparar-motores.sh` e `scripts/compilar.sh`.
3. Crie o `.env` a partir de `.env.exemplo` (veja "Configuração mínima de produção").
4. Execute `./iniciar.sh` como serviço. Exemplo de unidade systemd (`/etc/systemd/system/assistente-fiscal.service`):

```ini
[Unit]
Description=Assistente Fiscal Inteligente
After=network.target

[Service]
User=assistente
WorkingDirectory=/opt/assistente-fiscal
Environment=JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64
ExecStart=/opt/assistente-fiscal/iniciar.sh
Restart=on-failure

[Install]
WantedBy=multi-user.target
```

5. Coloque um **proxy reverso com HTTPS** na frente (abaixo). Os motores (8080/8082) e a aplicação (8090) devem ficar
   acessíveis somente pela própria máquina ou rede interna (firewall).

## Opção B — Docker Compose (não testada)

Arquivos em `implantacao/`. **Não foram executados** no ambiente de desenvolvimento, que não tinha Docker disponível;
teste-os antes de usar.

```bash
docker compose -f implantacao/docker-compose.yml --env-file .env up -d --build
```

Os motores ficam apenas na rede interna do Compose; a aplicação é publicada em `127.0.0.1:8090`, para um proxy reverso.

## HTTPS (proxy reverso)

A aplicação não lida com certificados: use o proxy padrão da empresa. Exemplo com nginx:

```nginx
server {
    listen 443 ssl http2;
    server_name assistente-fiscal.intranet.exemplo;          # definido pela empresa
    ssl_certificate     /etc/ssl/certs/assistente-fiscal.crt; # emitido pela empresa
    ssl_certificate_key /etc/ssl/private/assistente-fiscal.key;
    add_header Strict-Transport-Security "max-age=31536000" always;
    client_max_body_size 64k;
    location / {
        proxy_pass http://127.0.0.1:8090;
        proxy_set_header Host $host;
        proxy_set_header X-Forwarded-Proto https;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        access_log off;   # evita registrar URLs de consulta (ex.: CNPJ) nos logs do proxy
    }
}
server { listen 80; server_name assistente-fiscal.intranet.exemplo; return 301 https://$host$request_uri; }
```

## Controle de acesso (decisão da empresa)

A ferramenta não tem cadastro individual de usuários. Alternativas, da mais simples à mais robusta:

| Opção | Como |
|---|---|
| Rede interna/VPN | Publicar só na intranet, sem login. |
| Credencial única | Definir `APP_USUARIO` e `APP_SENHA`: o navegador pede usuário/senha (HTTP Basic, sempre sob HTTPS). |
| SSO corporativo | Autenticar no proxy reverso (ex.: oauth2-proxy com o provedor de identidade da empresa). |

A **área de revisão** (validar regras, mover alterações detectadas, forçar verificação) exige a chave
`APP_ADMIN_TOKEN`. Sem ela, a área fica desativada. Gere uma chave longa (`openssl rand -hex 32`) e entregue-a apenas
aos responsáveis pela validação.

## Configuração mínima de produção

```bash
APP_ADMIN_TOKEN=<chave longa e aleatória>   # se houver revisão de regras
APP_USUARIO=... / APP_SENHA=...             # se a empresa optar pela credencial única
CNPJ_PROVEDOR=minhareceita                  # recomendado: instalação própria do Minha Receita
CNPJ_MINHARECEITA_URL=http://servidor-interno:8000
MONITORAMENTO_DIRETORIO=/var/lib/assistente-fiscal
```

Guarde o `.env` com permissão restrita (`chmod 600 .env`). Faça cópia de segurança de `MONITORAMENTO_DIRETORIO`
(estado do monitoramento e histórico de validação das regras); não há outros dados a preservar.

## Acesso de saída necessário

| Destino | Para quê | Obrigatório? |
|---|---|---|
| github.com, repo.maven.apache.org, registry.npmjs.org | Preparação e compilação | Só na instalação/atualização |
| brasilapi.com.br ou minhareceita.org | Consulta de CNPJ | Não (pode ser desabilitada ou interna) |
| servicodados.ibge.gov.br | Consulta de CNAE | Não |
| www.planalto.gov.br, www.gov.br, api.github.com | Monitoramento das fontes | Não (sem ele, o monitoramento mostra "indisponível") |

## Atualização dos motores oficiais

1. Altere os commits em `motores/versoes.env`.
2. `scripts/preparar-motores.sh` e `scripts/testar.sh` (com os motores no ar).
3. Registre as versões em [FONTES_OFICIAIS.md](FONTES_OFICIAIS.md).
