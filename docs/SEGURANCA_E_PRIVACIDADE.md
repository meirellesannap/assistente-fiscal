# Segurança e privacidade

## Tratamento dos dados das notas

| Requisito | Como é atendido | Verificação |
|---|---|---|
| Não persistir informações fiscais | Não há banco de dados de aplicação; a conferência é processada em memória e descartada. O único diretório gravável (`dados-tecnicos/`) guarda apenas o estado do monitoramento e a validação de regras. | `ApiTest`: o diretório não ganha arquivos após uma conferência |
| Não registrar dados das notas em logs | Erros registram somente o tipo da exceção e o local no código; log web em nível WARN; sem log de acesso. | `ApiTest`: CNPJ, valores e texto da nota ausentes da saída |
| Sem histórico nem consultas salvas | Nenhuma funcionalidade de histórico, exportação ou anotação. Respostas da API com `Cache-Control: no-store`. | Teste de cabeçalhos |
| Nada guardado no navegador | Sem `localStorage`, `sessionStorage` nem cookies; dados só no estado da página. A chave de revisão também fica só na memória. | Teste de interface e E2E |
| Não enviar dados a serviços de IA | Nenhuma integração com IA; cálculo determinístico. | Revisão de código: os únicos destinos externos são os listados abaixo |
| Sem dados reais nos testes | Todos os cenários usam CNPJ fictício (11.222.333/0001-81) ou o exemplo oficial da Receita (12.ABC.345/01DE-35). | — |

### Para onde os dados vão

| Destino | O que é enviado | Quando |
|---|---|---|
| Calculadoras oficiais (rede interna) | Data, município, NBS, CST, cClassTrib, valores para cálculo | Conferência e simulação |
| Provedor de CNPJ (BrasilAPI ou Minha Receita) | **Somente o número do CNPJ** do fornecedor | Se a consulta cadastral estiver ativa |
| IBGE | Somente o código CNAE | Consulta de CNAE |
| Fontes monitoradas | Nada (apenas leitura de páginas públicas) | Diariamente |

> **Sobre terceiros:** a BrasilAPI e o Minha Receita público são serviços de terceiros com políticas próprias. Para que
> nem o CNPJ saia da empresa, use `CNPJ_PROVEDOR=desabilitado` ou uma instalação interna do Minha Receita. Também não é
> possível afirmar que os dados "nunca" passam por terceiros sem avaliar a **hospedagem** escolhida (provedor de nuvem,
> rede, proxy, ferramentas de monitoramento da empresa): essa avaliação cabe à empresa na implantação.

## Medidas de segurança da aplicação

| Ameaça | Medida |
|---|---|
| Abuso quando publicada sem login | Limite de requisições por IP por minuto (contadores só em memória, sem registrar o IP); corpo das requisições limitado a 64 KB no proxy; motores e aplicação aceitam conexões apenas da própria máquina |
| Interceptação | HTTPS no proxy reverso (ver IMPLANTACAO.md); motores sem exposição externa |
| Acesso indevido | Controle de acesso opcional (credencial única via `APP_USUARIO`/`APP_SENHA`, senha guardada com BCrypt em memória) ou SSO/VPN da empresa; área de revisão com chave própria (`APP_ADMIN_TOKEN`), comparada em tempo constante; sem chave configurada, a área responde 403 |
| Injeção de SQL | Base oficial aberta somente leitura; consultas sempre com parâmetros (`JdbcTemplate` com `?`) |
| XSS | React escapa todo conteúdo; CSP `default-src 'self'; script-src 'self'`, sem scripts embutidos; `X-Content-Type-Options: nosniff` |
| Clickjacking | `X-Frame-Options: DENY` e `frame-ancestors 'none'` |
| Vazamento por referência | `Referrer-Policy: no-referrer`; links externos com `rel="noopener noreferrer"` |
| CORS | Desativado por padrão (só a própria origem); origens extras apenas via `APP_CORS_ORIGENS` |
| CSRF | API sem sessão nem cookies (stateless); aceita somente JSON (`415` para formulários) |
| Entradas maliciosas | Validação em todos os campos (tamanho, formato, faixa de valores, datas), no navegador e no servidor; mensagens claras sem detalhes internos |
| Exposição de detalhes internos | Sem stack trace nas respostas; Actuator expõe apenas `health`; `server.error.include-*` desligados |
| Segredos | Somente em variáveis de ambiente (`.env`, fora do versionamento); nenhuma chave no frontend; `.env.exemplo` sem valores reais |
| Indexação | `noindex, nofollow` na página |

## Política de privacidade e aviso de uso

Exibidos na página **Sobre a ferramenta** (seções "Política de privacidade" e "Aviso de uso"), e um resumo aparece em
cada resultado de conferência.

## Recomendações para a empresa

1. Publicar somente na rede interna ou VPN, atrás de HTTPS.
2. Definir controle de acesso (credencial única ou SSO).
3. Desligar o log de acesso do proxy, ou não registrar a URL (as consultas de CNPJ ficam no caminho da URL).
4. Restringir a saída de rede aos destinos da tabela acima.
5. Guardar a `APP_ADMIN_TOKEN` com os responsáveis pela validação e trocá-la periodicamente.
