# Instalação e execução local

## Requisitos

| Item | Versão | Observação |
|---|---|---|
| Java (JDK) | 25 | Exigido pelos motores oficiais. Ex.: `apt install openjdk-25-jdk-headless` ou Eclipse Temurin 25. |
| Maven | 3.9+ | Para o backend. Os motores usam o próprio Maven Wrapper. |
| Node.js | 22+ | Apenas para compilar a interface. |
| git, curl | — | Usados pelos scripts. |
| Internet | 1ª vez | Para baixar os repositórios oficiais (github.com) e as dependências (Maven Central e npm). |

Sistema testado: Linux. Em Windows, use WSL2.

## Passo a passo

```bash
# 1. Preparar os motores oficiais (só na primeira vez ou ao trocar de versão)
scripts/preparar-motores.sh
#    → clona os repositórios oficiais nos commits de motores/versoes.env
#    → gera a base oficial com o Flyway (conforme o README de cada repositório)
#    → compila os JARs (cerca de 30 s com cache; alguns minutos na primeira vez)

# 2. Configuração (opcional)
cp .env.exemplo .env    # e edite; sem .env valem os padrões

# 3. Iniciar tudo
./iniciar.sh            # http://localhost:8090
./iniciar.sh --dev      # também a interface com recarga automática em http://localhost:5173
```

`./iniciar.sh` compila a aplicação se ainda não houver JAR, sobe os dois motores, espera ficarem prontos e então sobe
a aplicação. `Ctrl+C` encerra os três. Logs em `logs/`.

Para recompilar após mudanças: `scripts/compilar.sh`.

## Testes

```bash
scripts/testar.sh
```

| Etapa | O que cobre | Precisa dos motores? |
|---|---|---|
| Backend (`mvn test`) | Validação de CNPJ/CPF, regras de ISS, IRRF, CSRF, INSS, vigências (2026 × 2027 × 2029 × 2033), catálogo de regras, monitoramento (detecção, indisponibilidade, fluxo de revisão), API (validação, erros 400/415/503, cabeçalhos de segurança, token de revisão, controle de acesso), ausência de dados da nota nos logs e em arquivos | Não |
| Frontend (`vitest`) | Máscaras, datas inválidas, montagem da requisição, etapas progressivas, fonte cadastral indisponível, dado manual "não confirmado", tabela de resultado, erros da API, nada gravado no navegador | Não |
| Integração (`mvn -Pintegracao test`) | Exemplo oficial do repositório (vCBS 42,24 e erro REG-011), conferências Regime Regular 2026/2027, Simples 2026 (não suportado) e 2027, consultas à base e ao motor | Sim |
| Ponta a ponta (`e2e/conferencia.e2e.cjs`) | Navegador real (Chromium/Playwright): preenche uma nota fictícia, confere pelo motor, verifica valores, ausência de erros de console/CSP e de armazenamento no navegador, versão para celular | Sim (com a aplicação no ar) |

O teste ponta a ponta usa o pacote `playwright` com Chromium instalado na máquina
(`npm i -g playwright && npx playwright install chromium`, se necessário).

Testes oficiais dos motores (opcional): `cd motores/calculadora-rtc-regime-regular && ./mvnw test` (o mesmo no
Simples Nacional). Na preparação deste projeto: Regime Regular 1.314 testes e Simples Nacional 376 testes, sem falhas.

## Portas

| Serviço | Porta padrão | Variável |
|---|---|---|
| Aplicação | 8090 | `PORTA` |
| Motor Regime Regular | 8080 | `PORTA_MOTOR_REGIME_REGULAR` |
| Motor Simples Nacional | 8082 | `PORTA_MOTOR_SIMPLES_NACIONAL` |

## Problemas comuns

| Sintoma | Causa provável |
|---|---|
| "Motores ainda não preparados" | Rode `scripts/preparar-motores.sh`. |
| Painel mostra "Motor oficial indisponível" | Veja `logs/motor-*.log`; confirme Java 25 e a base em `motores/*/calculadora/db/`. |
| Consulta de CNPJ sempre "fonte indisponível" | O servidor não alcança brasilapi.com.br / minhareceita.org (firewall/proxy). Libere o domínio, aponte `CNPJ_MINHARECEITA_URL` para uma instalação interna ou use `CNPJ_PROVEDOR=desabilitado`. |
| Fontes do monitoramento "indisponíveis" | O servidor não alcança planalto.gov.br, gov.br ou api.github.com. |
