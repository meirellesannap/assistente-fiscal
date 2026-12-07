# Limitações conhecidas

Esta lista é parte da entrega: o que a ferramenta **não** faz, ou faz com ressalvas, e qual alternativa foi adotada.

## Regras e conteúdo tributário

| Limitação | Alternativa adotada |
|---|---|
| **As regras cadastradas pela equipe ainda não foram validadas** por especialista tributário (ISS, IRRF, CSRF, INSS, cronograma de transição). | Cada uma aparece como "Regra pendente de validação" nos resultados; a área de revisão registra a validação com responsável, data e histórico. |
| **Não existe base nacional oficial de alíquotas de ISS** por município e subitem. | A ferramenta confere os limites legais (2% a 5%, LC 116, arts. 8º e 8º-A) e o cálculo base × alíquota. A alíquota municipal pode ser informada pelo analista. |
| Legislação municipal (local de incidência especial, responsabilidade do tomador além da LC 116, benefícios) não é consultada. | A ferramenta aplica a LC 116 e avisa quando a lei municipal pode prever outras hipóteses. |
| Dispositivos do art. 3º da LC 116 questionados no STF (ADI 5835: incisos XXIII a XXV) | Resultado ATENÇÃO, com a observação. |
| Ajustes da apuração de IBS/CBS (créditos, devoluções, regimes específicos e diferenciados além da cClassTrib) não são conferidos. | Fora do escopo dos motores usados na nota; a ferramenta confere o débito destacado. |
| Benefícios fiscais específicos não presentes na cClassTrib não são identificados. | O analista informa a cClassTrib; a ferramenta valida o enquadramento pela base oficial. |
| A conferência é de **serviços (NFS-e)**; não há fluxo de mercadorias (NF-e/NCM) na conferência. | NCM pode ser consultado em "Consulta tributária" e no simulador. |
| Imposto Seletivo não se aplica aos serviços da conferência. | Indicado na consulta de NBS. |
| Retenções de IRRF com natureza fora das três hipóteses cadastradas (arts. 714, 716 e 718 do RIR/2018). | O analista escolhe "Não sujeito" ou "Não sei" (resultado INFORMAÇÃO INSUFICIENTE). |

- A ligação entre o código de serviço (LC 116/2003) e a natureza do rendimento da EFD-Reinf é uma **sugestão** da
  equipe, pendente de validação: a natureza correta depende do serviço efetivamente contratado. Naturezas sem
  alíquota de IRRF cadastrada geram "Atenção" na conferência.

- A importação do XML lê só a NFS-e do **padrão nacional** (leiaute 1.01, gov.br/nfse). XML no padrão próprio da
  prefeitura (ABRASF e outros) é recusado com aviso. A leitura é feita no navegador; a assinatura digital não é
  verificada. PIS/COFINS só são preenchidos como retidos quando `tpRetPisCofins` indica retenção.

## Motores oficiais

| Limitação | Alternativa |
|---|---|
| A partir de 2027 a base oficial ainda não traz alíquotas de referência de CBS/IBS. | A ferramenta pede as alíquotas nominais; o motor marca o cálculo como **simulado** e a ferramenta classifica a comparação como ATENÇÃO. |
| O motor do Simples Nacional calcula CBS/IBS apenas a partir de 01/01/2027 (erro VSN-015 antes disso). | Resultado NÃO SUPORTADO PELO MOTOR com explicação. |
| As alíquotas efetivas do Simples (pCBSSN/pIBSSN) vêm do PGDAS-D e não são calculadas pela ferramenta. | O analista informa; sem elas, INFORMAÇÃO INSUFICIENTE. |
| Atualizar os motores exige recompilar (versões fixadas por segurança). | `motores/versoes.env` + `scripts/preparar-motores.sh`; o monitoramento avisa quando há commit novo nos repositórios oficiais. |

## Dados cadastrais

| Limitação | Alternativa |
|---|---|
| Não há consulta **oficial e em tempo real** ao CNPJ sem convênio com a Receita (decisão e contratação da empresa). | Uso de dados abertos do CNPJ redistribuídos (BrasilAPI/Minha Receita), sempre com fonte, data e aviso de defasagem; entrada manual marcada como "não confirmado". |
| O CNAE não determina o tratamento tributário de um serviço específico. | Exibido apenas como informação cadastral, com aviso. |

## Ambiente em que o projeto foi desenvolvido e testado

| Limitação | Consequência |
|---|---|
| O ambiente de desenvolvimento bloqueava planalto.gov.br, gov.br, brasilapi.com.br, minhareceita.org, IBGE e api.github.com. | **Consulta de CNPJ, CNAE e monitoramento das fontes não puderam ser testados contra os serviços reais.** Foram testados com servidores simulados (formato documentado dos serviços) e o comportamento de indisponibilidade foi testado de verdade. Teste-os no servidor da empresa. |
| Docker não estava disponível. | `implantacao/Dockerfile.*` e `docker-compose.yml` **não foram executados**. A implantação testada é a nativa (`./iniciar.sh`). |
| Testado em Linux com Chromium. | Outros navegadores modernos devem funcionar (sem recursos experimentais), mas não foram testados. |

## Publicação aberta (sem login)

| Limitação | Alternativa |
|---|---|
| Qualquer pessoa com o endereço pode usar a ferramenta. | Decisão da responsável pelo projeto. Nada fica armazenado, então um usuário não vê dados de outro; o limite por IP reduz abuso. Para restringir depois, basta definir `APP_USUARIO` e `APP_SENHA` no `.env` e reiniciar o serviço. |
| A consulta de CNPJ pela BrasilAPI tem limite de uso do próprio serviço. | Em caso de excesso, a ferramenta mostra "fonte indisponível" e permite a entrada manual. |

## Monitoramento

| Limitação | Alternativa |
|---|---|
| A detecção é por mudança no texto da página: alterações de formatação também geram aviso, e mudanças em atos não monitorados não são vistas. | Toda alteração passa por revisão humana; a lista de fontes pode ser ampliada em `fontes-monitoradas.json`. |
| A ferramenta não interpreta a alteração nem atualiza regras. | Intencional: nenhuma regra muda sem validação (exigência do projeto). |
| Consulta ao DOU, CONFAZ e atos infralegais (INs) não é automática. | Links na central de legislação; podem ser incluídos como fontes monitoradas. |
