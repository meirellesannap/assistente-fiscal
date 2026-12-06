# Integração com as calculadoras da Receita Federal

## Princípio

A ferramenta **não reimplementa** o cálculo de CBS e IBS. Todo cálculo é feito pelas APIs REST locais das calculadoras
oficiais, executadas na infraestrutura da empresa. Somente endpoints documentados no OpenAPI de cada motor são usados.

## Endpoints usados — Regime Regular (`/api`)

| Uso na ferramenta | Endpoint |
|---|---|
| Cálculo de CBS/IBS com memória de cálculo | `POST /calculadora/observabilidade/regime-geral` (`tpDoc` 91 = NFS-e) |
| Base de cálculo unificada da NFS-e | `POST /calculadora/base-calculo/base-calculo-unificada-nfse` |
| Versão do motor e da base | `GET /calculadora/dados-abertos/versao` |
| NBS, NCM, lista de NBS | `GET /calculadora/dados-abertos/nbs`, `/ncm`, `/nbs/lista` |
| CST e cClassTrib | `GET /calculadora/dados-abertos/situacoes-tributarias/cbs-ibs`, `/classificacoes-tributarias/cbs-ibs/class-trib/{codigo}` |
| Fundamentações legais | `GET /calculadora/dados-abertos/fundamentacoes-legais` |
| UFs, municípios, alíquotas de referência | `GET /calculadora/dados-abertos/ufs`, `/ufs/municipios`, `/aliquota-uniao`, `/aliquota-uf`, `/aliquota-municipio` |
| Classificações admitidas por NBS na NFS-e | `GET /calculadora/nfse/situacoes-classificacoes-tributarias` |
| Indicadores de operação (local de incidência) | `GET /calculadora/nfse/indicador-operacao` |

## Endpoints usados — Simples Nacional (`/api`)

| Uso | Endpoint |
|---|---|
| Cálculo de CBS/IBS no Simples | `POST /calculadora/observabilidade/simples-nacional/nao-assistido` |
| Atividades do Simples | `GET /simples-nacional/atividades`, `/simples-nacional/atividades/{codigo}` |
| Versão | `GET /versao` |

## Tabelas da base oficial lidas diretamente (somente leitura)

Tabelas sem endpoint REST equivalente, lidas do arquivo SQLite gerado pelo Flyway:
`LISTA_SERVICOS_LC_116`, `CLASSIF_NBS_INDOP_LC` (correlação LC 116 × NBS × indicador × cClassTrib), `NBS`,
`CLASSIFICACAO_TRIBUTARIA`, `SITUACAO_TRIBUTARIA`, `INDICADOR_OPERACAO_IBS_CBS`, `VERSAO_BASE_DADO`.
O arquivo é aberto em modo `mode=ro`.

## Como a conferência usa os motores

1. **Validações de enquadramento:** NBS existente; NBS correlacionada ao subitem da LC 116; cClassTrib admitida para a
   NBS na NFS-e; CST compatível com a cClassTrib.
2. **Base de cálculo:** calculada pelo endpoint de base unificada (em 2026 deduz ISS, PIS e COFINS; a partir de 2027,
   apenas ISS — regra do próprio motor).
3. **Município de incidência do IBS:** pelo indicador de operação informado (local do tomador, do prestador ou da
   prestação), senão o município da prestação ou do prestador.
4. **Cálculo:** operação enviada ao motor do regime do fornecedor (Regime Regular ou Simples Nacional).
5. **Interpretação do retorno:**

| Retorno do motor | Resultado na ferramenta |
|---|---|
| `CALCULADO` | Valores comparados com os destacados na nota (tolerância de R$ 0,01): CORRETO ou DIVERGENTE |
| `CALCULO_SIMULADO` (alíquotas informadas, a partir de 2027) | Comparação marcada como ATENÇÃO + aviso de simulação |
| `INCONSISTENCIA_ENTRADA` ou HTTP 422 | DIVERGENTE, com código e mensagem oficiais do erro |
| `NAO_IMPLEMENTADO`, VSN-015 (Simples antes de 2027), REG-028 | NÃO SUPORTADO PELO MOTOR |
| Motor fora do ar | ATENÇÃO / HTTP 503 com mensagem clara; o restante da conferência continua |

## Regras de vigência respeitadas

- 2026: alíquotas de referência de teste da base oficial (CBS 0,9%, IBS 0,1%); `aliquotasNominais` não são enviadas.
- A partir de 2027: o motor exige `aliquotasNominais`; a ferramenta pede ao analista e o resultado sai como simulado.
- Simples Nacional: o motor oficial calcula CBS/IBS a partir de 01/01/2027.
- A ferramenta não aplica regras de 2027 a fatos geradores de 2026 (PIS/COFINS, CSRF, alíquotas).

## Integrações que exigem autorização da empresa (não implementadas)

| Integração | Situação |
|---|---|
| Consulta oficial ao CNPJ em tempo real (API CNPJ da Receita/Serpro) | Exige contrato e credenciais. A ferramenta usa dados abertos redistribuídos, com aviso, e permite desativar. Para adotar a API oficial basta um novo provedor em `cnpj/ProvedorCnpj`. |
| Ambiente nacional da NFS-e (consulta de notas por chave) | Exige certificado digital da empresa. Fora do escopo: a ferramenta não se integra a sistemas emissores e trabalha com os dados digitados. |
| Calculadora online da Receita (`piloto-cbs.tributos.gov.br`) | Não usada: os motores rodam localmente, e os dados não saem da empresa. |
