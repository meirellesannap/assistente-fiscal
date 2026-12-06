# Arquitetura

## Visão geral

```
Navegador (React)
   │  HTTPS (via proxy reverso da empresa)
   ▼
Assistente Fiscal — backend Spring Boot (porta 8090)
   ├── serve a interface (arquivos estáticos)
   ├── API /api/*  ── conferência, consultas, legislação, regras, monitoramento
   ├── lê a base oficial (SQLite, somente leitura) gerada pelo Flyway dos repositórios oficiais
   ├──► Calculadora RTC — Regime Regular (porta 8080, rede interna)
   ├──► Calculadora RTC — Simples Nacional (porta 8082, rede interna)
   ├──► Consulta de CNPJ (BrasilAPI / Minha Receita) — apenas o número do CNPJ, se habilitada
   └──► Fontes oficiais monitoradas (Planalto, gov.br, GitHub da Receita) — leitura periódica
```

Fluxo da conferência: **usuário → página → backend → motor oficial → resultado**. O backend nunca calcula CBS/IBS por
conta própria: ele monta a operação, chama o endpoint oficial e interpreta a resposta.

## Componentes

### Frontend (`frontend/`)
- React 19 + TypeScript + Vite; CSS próprio com a identidade visual (preto, verde `#3A734B`, fundo claro, vermelho para
  inconsistências, amarelo para atenção).
- Sem bibliotecas de interface de terceiros, sem chamadas a domínios externos, sem `localStorage`/`sessionStorage`/cookies.
- Máscaras e validações em `src/util/mascaras.ts`; regras do formulário em `src/paginas/conferencia/formulario.ts`.
- O build é gerado em `backend/src/main/resources/static`, então a aplicação inteira é um único JAR.

### Backend (`backend/`, pacote `br.assistentefiscal`)
| Pacote | Responsabilidade |
|---|---|
| `motor` | Cliente HTTP dos motores oficiais (`ClienteMotor`), chamadas tipadas (`MotoresService`), cache de municípios. |
| `basenormativa` | Leitura da base oficial (LC 116 × NBS × cClassTrib), catálogo de regras versionadas, catálogo de legislação, tabela de local de incidência do ISS. |
| `conferencia` | Analisadores independentes: fornecedor, ISS, retenções federais (IRRF, CSRF, INSS) e Reforma (CBS/IBS via motor). |
| `consulta` | Endpoints de consulta, status, cronograma e simulação. |
| `cnpj` | Validação (numérico e alfanumérico) e consulta cadastral com fonte e data. |
| `monitoramento` | Verificação periódica das fontes, detecção de diferenças e fluxo de revisão. |
| `config` / `comum` | Segurança, CORS, cabeçalhos, tratamento de erros sem vazamento de dados. |

### Motores oficiais (`motores/`)
Repositórios `ReceitaFederal/calculadora-rtc-regime-regular` e `calculadora-rtc-simples-nacional`, em commits fixados
(`motores/versoes.env`), compilados e executados sem alteração, no perfil `offline` e com a base gerada pelo Flyway.

### Base normativa e regras
- **Oficial** (somente leitura): tabelas da base da calculadora — lista da LC 116, NBS, CST, cClassTrib, correlação
  LC 116 × NBS × indicador de operação, fundamentações legais.
- **Catálogo de regras** (`basenormativa/regras.json`): cada regra tem id, tributo, descrição, fundamentação
  (norma/dispositivo/link), vigência, origem, versão, status de validação, responsável e histórico. Regras da equipe
  nascem `PENDENTE_VALIDACAO`; regras de origem `OFICIAL_MOTOR` não podem ser alteradas pela ferramenta.
- **Estado de validação** (`dados-tecnicos/regras-estado.json`): registrado pela área de revisão, com histórico.

### Monitoramento
1. Agendamento diário (configurável) baixa cada fonte; páginas HTML são convertidas em texto.
2. Primeira leitura = linha de base. Mudança de hash gera uma **publicação DETECTADA**, com trechos incluídos/removidos,
   tributos e datas citados.
3. A equipe move a publicação por **EM_ANÁLISE → VALIDADA → PUBLICADA** (ou DESCARTADA), sempre com responsável.
4. Fonte indisponível: mantém e exibe a última verificação bem-sucedida.
5. **Nenhuma regra é alterada automaticamente.** Alterar uma regra exige editar o catálogo (nova versão) e validá-la.

## Decisões técnicas

| Decisão | Motivo |
|---|---|
| Java/Spring Boot 4 + Java 25 | Mesma plataforma dos motores oficiais: um único runtime para instalar e manter. |
| Frontend embutido no JAR | Uma só aplicação para implantar; CSP restrita a `'self'`. |
| Base oficial lida diretamente (somente leitura) | Algumas tabelas oficiais (ex.: correlação LC 116 × NBS) não têm endpoint REST; ler o arquivo gerado pelo Flyway evita reimplementá-las. |
| Analisadores isolados | Falha em um tributo vira item de ATENÇÃO, sem derrubar a conferência inteira. |
| Regras em JSON versionado | Transparência: qualquer conclusão aponta o id da regra, sua versão e o status de validação. |
| Sem banco de dados próprio | Não há dados fiscais a persistir; apenas dados técnicos em arquivos JSON. |
| Determinístico, sem IA | Exigência do projeto: resultados reprodutíveis e auditáveis. |
