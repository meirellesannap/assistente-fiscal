# Fontes oficiais

## Calculadoras da Receita Federal (motores de cálculo)

| Motor | Repositório | Versão | Commit fixado | Data do commit | Licença |
|---|---|---|---|---|---|
| Regime Regular | [ReceitaFederal/calculadora-rtc-regime-regular](https://github.com/ReceitaFederal/calculadora-rtc-regime-regular) | 1.7.3 | `0d4b073da96db8d015e50736d1552bbc7623224e` | 26/11/2026 | MIT |
| Simples Nacional | [ReceitaFederal/calculadora-rtc-simples-nacional](https://github.com/ReceitaFederal/calculadora-rtc-simples-nacional) | 1.0.2 | `a926d5a76095ac0295a6612a9a54db7ffead2396` | 19/11/2026 | MIT |

- **Base de dados oficial:** versão `V0074` (26/11/2026, "Ajusta as vigências das tabelas CLASSIF_NBS_INDOP_LC e
  INDICADOR_OPERACAO_IBS_CBS"), gerada pelo Flyway a partir dos scripts do repositório do Regime Regular, como manda o
  README de cada repositório (`./mvnw flyway:migrate -Dflyway.configFiles=./flyway/flyway-pro.conf`).
- **Execução:** perfil `offline` dos próprios repositórios, sem nenhuma alteração de código.
- **Testes oficiais** executados na preparação: Regime Regular 1.314 testes e Simples Nacional 376 testes, sem falhas.
- **Não usado:** o repositório `gerador-danfse`, conforme a especificação do projeto.
- **Licença:** MIT, © 2026 Receita Federal do Brasil. Cópias em [`motores/licencas/`](../motores/licencas); o arquivo
  `LICENSE` original acompanha cada repositório baixado e é copiado para a imagem Docker dos motores.

As versões em uso aparecem em tempo real na página **Sobre a ferramenta** (`GET /api/status`).

## Dados cadastrais

| Dado | Fonte | Observação |
|---|---|---|
| CNPJ (razão social, situação e motivo, município, natureza jurídica, CNAEs, opção e exclusão do Simples/MEI, regime tributário declarado por ano) | [BrasilAPI](https://brasilapi.com.br) ou [Minha Receita](https://minhareceita.org), configurável | Ambos **redistribuem os dados abertos do CNPJ publicados pela Receita Federal**; não são serviços da Receita. A defasagem depende da publicação mensal dos dados abertos. A ferramenta mostra a fonte e a data da consulta e marca a fonte como não oficial. |
| CNAE | [IBGE — CONCLA](https://concla.ibge.gov.br/) (API `servicodados.ibge.gov.br/api/v2/cnae`) | Classificação oficial; apenas descritiva. |

**Regime tributário (Lucro Real, Presumido, Arbitrado):** vem do conjunto "Regime Tributário" dos dados abertos, formado
pelo que cada empresa declarou na ECF. A Receita publica esse dado no ano seguinte ao da declaração, então ele mostra o
regime de anos anteriores e não garante o regime atual; a ferramenta exibe o ano de cada informação e esse aviso. A opção
pelo Simples/MEI é atualizada com mais frequência.

**Regime preenchido automaticamente** (`RegimeCadastral`): (1) opção pelo MEI ou pelo Simples registrada na fonte;
(2) se a fonte não traz a opção, mas a empresa declarou Lucro Real, Presumido, Arbitrado ou Imune/Isenta nos últimos 3 anos
publicados, regime regular (optantes do Simples não entregam ECF); (3) caso contrário, o analista informa. A tela mostra
em que informação o preenchimento se baseou, e o analista pode alterar. Endereço, capital social e sócios não são exibidos.

A consulta oficial e em tempo real ao cadastro do CNPJ exige convênio/credenciamento com a Receita Federal (ex.: API
CNPJ do Serpro/Receita), o que depende de autorização e contratação pela empresa. Ver
[INTEGRACAO_RECEITA.md](INTEGRACAO_RECEITA.md).

## Legislação (catálogo `backend/src/main/resources/basenormativa/legislacao.json`)

Atos cadastrados com nome, número, data, órgão, assunto, link oficial, vigência, situação e tributos:

- Constituição Federal; EC 132/2023
- LC 214/2025 (IBS, CBS, IS); LC 116/2003 (ISS), com LC 157/2016 e LC 175/2020; LC 123/2006 (Simples Nacional)
- Lei 10.833/2003 (retenção de PIS/COFINS/CSLL); Lei 13.137/2015; Lei 9.430/1996; Lei 8.212/1991 (retenção do INSS)
- Decreto 9.580/2018 (Regulamento do Imposto de Renda)
- IN SRF 459/2004; IN RFB 765/2007; IN RFB 2.110/2022 — com link para a busca do SIJUT, pois o endereço direto do ato
  não pôde ser confirmado no ambiente de desenvolvimento
- Documentação técnica das duas calculadoras; portais NFS-e, Reforma Tributária, SIJUT, Planalto, DOU e CONFAZ

As fundamentações do IBS/CBS por cClassTrib vêm diretamente da base oficial da calculadora
(`/dados-abertos/fundamentacoes-legais`).

## Natureza do rendimento (`naturezas-rendimento.json`)

- **Tabela 01 — Natureza do Rendimento**, do *Anexo I dos leiautes da EFD-Reinf, versão 2.1.2 — Tabelas*
  (Receita Federal, pacote de janeiro de 2026, publicado em http://sped.rfb.gov.br/). Foram cadastrados os códigos do
  grupo 15 (rendimentos pagos ou creditados a pessoa jurídica) e a coluna "Tributos" (IR, CSLL, COFINS, PIS/Pasep).
- O texto da tabela foi obtido de uma cópia extraída do arquivo oficial, porque os sites gov.br não estavam
  acessíveis no ambiente de desenvolvimento. **Conferir com o arquivo oficial** antes de validar.
- Alíquotas: IRRF 1,5% (RIR/2018, art. 714), 1% (art. 716) e comissões 1,5%; CSRF 4,65% (Lei 10.833/2003, art. 30).
- As sugestões de natureza por subitem da LC 116/2003 foram feitas pela equipe e estão **pendentes de validação**.

## Pesquisa nos sites oficiais (página Legislação e pesquisa)

Os botões abrem, em nova aba, a busca do próprio site (DOU, LexML) ou uma busca do Google restrita ao domínio oficial
(`site:planalto.gov.br`, `site:normas.receita.fazenda.gov.br`, `site:gov.br/receitafederal`, `site:gov.br/nfse`). O
endereço é montado no navegador; o termo pesquisado não passa pelo servidor da ferramenta. Os endereços de busca não
puderam ser testados no ambiente de desenvolvimento (sem acesso aos sites gov.br).

## Fontes monitoradas (`fontes-monitoradas.json`)

| Fonte | Endereço |
|---|---|
| LC 214/2025, EC 132/2023, LC 116/2003, LC 123/2006, Lei 10.833/2003, Decreto 9.580/2018 | Textos compilados no Planalto |
| Calculadora RTC — Regime Regular e Simples Nacional | Último commit da branch principal (API do GitHub) |
| Portal da NFS-e e portal da Reforma Tributária | gov.br |

## Regras de conferência

Regras cadastradas pela equipe (`regras.json`, catálogo 1.0.0) citam a norma e o dispositivo
(artigo/§/inciso) com link. **Todas nascem "pendente de validação"** e precisam ser validadas por especialista
tributário na área de revisão. Onde o dispositivo não pôde ser confirmado, a ferramenta diz
"Fundamentação não confirmada" em vez de citar um artigo.
