# Assistente Fiscal Inteligente

**Central de consulta, interpretação e conferência tributária** de notas fiscais de serviço (NFS-e), com cálculo de
CBS e IBS feito pelas **calculadoras oficiais da Receita Federal**, executadas na infraestrutura da própria empresa.

Ferramenta independente: não se integra a ERP, sistemas financeiros, emissores de documentos ou sistemas internos, não
usa serviços de inteligência artificial e **não armazena os dados das notas**.

## O que a ferramenta faz

| Módulo | O que oferece |
|---|---|
| **Conferência fiscal** | Formulário em etapas (fornecedor → nota → tomador/retenções → Reforma). Confere ISS (LC 116/2003), IRRF, PIS/COFINS/CSLL retidos, INSS e CBS/IBS. Resultado em tabela com: informação analisada, valor na nota, valor esperado, resultado, divergência, fundamentação, fonte e vigência, mais uma explicação de cada conclusão. |
| **Consulta tributária** | CNPJ, CNAE, código de serviço, NBS, NCM, CST/cClassTrib, alíquotas por município, atividades do Simples e regras por tributo. Cada resposta indica se a informação é **cadastral**, **normativa** ou uma **conclusão**, com fonte e data. |
| **Reforma Tributária** | Cronograma de transição 2026–2033 e simulação de CBS/IBS na calculadora oficial. |
| **Legislação e fundamentos** | Catálogo de normas (com link oficial, vigência e situação), pesquisável por palavra e número, mais as fundamentações legais do IBS/CBS da base oficial. |
| **Atualizações tributárias** | Monitoramento das fontes oficiais, detecção de alterações, fila de revisão (detectada → em análise → validada → publicada) e situação de validação de cada regra. |
| **Sobre a ferramenta** | Versões dos motores, política de privacidade e aviso de uso. |

Resultados possíveis de cada verificação: **CORRETO**, **DIVERGENTE**, **ATENÇÃO**, **NÃO APLICÁVEL**,
**INFORMAÇÃO INSUFICIENTE** e **NÃO SUPORTADO PELO MOTOR**.

## Início rápido

Requisitos: Java 25, Maven 3.9+, Node.js 22+, git e acesso à internet na primeira preparação.

```bash
scripts/preparar-motores.sh   # 1ª vez: baixa e compila as calculadoras oficiais e gera a base oficial
cp .env.exemplo .env          # opcional: ajuste a configuração
./iniciar.sh                  # sobe os dois motores e a aplicação → http://localhost:8090
scripts/testar.sh             # em outro terminal: roda todos os testes
```

Detalhes em [docs/INSTALACAO.md](docs/INSTALACAO.md).

## Estrutura

```
backend/        API Java 25 / Spring Boot 4: conferência, consultas, legislação, monitoramento, segurança
frontend/       Interface React + TypeScript (compilada para dentro do backend)
motores/        Versões fixadas e licenças das calculadoras oficiais (o código é baixado pelo script)
scripts/        preparar-motores.sh, compilar.sh, iniciar.sh, testar.sh
implantacao/    Dockerfiles e docker-compose (ver ressalvas em IMPLANTACAO.md)
docs/           Documentação
```

## Documentação

- [ARQUITETURA.md](docs/ARQUITETURA.md) — componentes, fluxo de dados e decisões técnicas
- [INSTALACAO.md](docs/INSTALACAO.md) — instalação e execução local
- [IMPLANTACAO.md](docs/IMPLANTACAO.md) — implantação em servidor, HTTPS, controle de acesso
- [FONTES_OFICIAIS.md](docs/FONTES_OFICIAIS.md) — motores, versões, licenças e fontes consultadas
- [INTEGRACAO_RECEITA.md](docs/INTEGRACAO_RECEITA.md) — como a ferramenta usa as calculadoras oficiais
- [SEGURANCA_E_PRIVACIDADE.md](docs/SEGURANCA_E_PRIVACIDADE.md) — medidas de segurança e tratamento de dados
- [LIMITACOES.md](docs/LIMITACOES.md) — o que a ferramenta não faz ou faz com ressalvas

## Aviso de uso

A ferramenta é um apoio à análise. As regras cadastradas pela equipe aparecem como **pendentes de validação** até que
um especialista tributário as valide na área de revisão. O resultado não substitui a análise de profissional habilitado.

## Licenças

As calculadoras oficiais são © 2026 Receita Federal do Brasil, licença MIT
([motores/licencas](motores/licencas)). Elas não são modificadas por este projeto.
