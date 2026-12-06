# Implantação

> **A ferramenta não foi publicada na internet.** Qualquer publicação depende de autorização expressa da empresa.
> As decisões abaixo (servidor, domínio, certificado, controle de acesso) são da empresa; nenhuma credencial foi criada.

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
