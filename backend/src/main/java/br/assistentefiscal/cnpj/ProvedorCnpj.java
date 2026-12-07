package br.assistentefiscal.cnpj;

import java.io.IOException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import br.assistentefiscal.comum.Fonte;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Provedor de dados cadastrais que redistribui os Dados Abertos do CNPJ publicados pela Receita Federal (BrasilAPI ou
 * Minha Receita, que usam o mesmo formato). Não é uma consulta direta ao cadastro da Receita: os dados podem ter
 * defasagem em relação à base oficial, e isso é informado ao usuário.
 */
public class ProvedorCnpj {

    public enum Resultado {
        ENCONTRADO, NAO_ENCONTRADO, INDISPONIVEL
    }

    public record Resposta(Resultado resultado, Optional<DadosCadastrais> dados) {
    }

    private final String nome;
    private final String urlBase;
    private final String urlPublica;
    private final HttpClient http;
    private final Duration timeout;
    private final ObjectMapper json;

    public ProvedorCnpj(String nome, String urlBase, String urlPublica, int timeoutSegundos, ObjectMapper json) {
        this.nome = nome;
        this.urlBase = urlBase.endsWith("/") ? urlBase.substring(0, urlBase.length() - 1) : urlBase;
        this.urlPublica = urlPublica;
        this.timeout = Duration.ofSeconds(timeoutSegundos);
        this.json = json;
        this.http = HttpClient.newBuilder().connectTimeout(timeout).proxy(ProxySelector.getDefault())
                .followRedirects(HttpClient.Redirect.NORMAL).build();
    }

    public String nome() {
        return nome;
    }

    public Resposta consultar(String cnpjLimpo) {
        try {
            var req = HttpRequest.newBuilder(URI.create(urlBase + "/" + cnpjLimpo)).timeout(timeout)
                    .header("Accept", "application/json").header("User-Agent", "assistente-fiscal/1.0").GET().build();
            var res = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (res.statusCode() == 404 || res.statusCode() == 400) {
                return new Resposta(Resultado.NAO_ENCONTRADO, Optional.empty());
            }
            if (res.statusCode() != 200) {
                return new Resposta(Resultado.INDISPONIVEL, Optional.empty());
            }
            return new Resposta(Resultado.ENCONTRADO, Optional.of(converter(cnpjLimpo, json.readTree(res.body()))));
        } catch (IOException | RuntimeException e) {
            return new Resposta(Resultado.INDISPONIVEL, Optional.empty());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new Resposta(Resultado.INDISPONIVEL, Optional.empty());
        }
    }

    DadosCadastrais converter(String cnpj, JsonNode n) {
        var secundarios = new ArrayList<DadosCadastrais.Cnae>();
        for (JsonNode c : n.path("cnaes_secundarios")) {
            String cod = texto(c, "codigo");
            if (cod != null && !"0".equals(cod)) {
                secundarios.add(new DadosCadastrais.Cnae(formatarCnae(cod), texto(c, "descricao")));
            }
        }
        String cnae = texto(n, "cnae_fiscal");
        Boolean simples = booleano(n.path("opcao_pelo_simples"));
        Boolean mei = booleano(n.path("opcao_pelo_mei"));
        var regimes = regimes(n.path("regime_tributario"));
        var apurado = RegimeCadastral.apurar(simples, mei, regimes, java.time.Year.now().getValue());
        var fonte = new Fonte(nome + " — Dados Abertos do CNPJ (Receita Federal)", urlPublica, OffsetDateTime.now(), false);
        return new DadosCadastrais(cnpj, texto(n, "razao_social"), texto(n, "nome_fantasia"),
                texto(n, "descricao_situacao_cadastral"), texto(n, "data_situacao_cadastral"),
                cnae == null ? null : new DadosCadastrais.Cnae(formatarCnae(cnae), texto(n, "cnae_fiscal_descricao")),
                List.copyOf(secundarios), texto(n, "natureza_juridica"), texto(n, "porte"), texto(n, "municipio"),
                texto(n, "uf"), n.path("codigo_municipio_ibge").isNumber() ? Integer.valueOf(n.path("codigo_municipio_ibge").asInt()) : inteiro(texto(n, "codigo_municipio_ibge")),
                simples, texto(n, "data_opcao_pelo_simples"), texto(n, "data_exclusao_do_simples"), mei, fonte,
                "Dados obtidos de redistribuição dos Dados Abertos do CNPJ da Receita Federal. Podem existir defasagens: "
                        + "confirme a situação cadastral e a opção pelo Simples Nacional nos portais oficiais quando a "
                        + "conclusão depender delas.",
                texto(n, "data_inicio_atividade"), texto(n, "descricao_identificador_matriz_filial"),
                semMotivo(texto(n, "descricao_motivo_situacao_cadastral")), texto(n, "situacao_especial"),
                texto(n, "data_situacao_especial"), texto(n, "data_opcao_pelo_mei"), texto(n, "data_exclusao_do_mei"),
                regimes, apurado == null ? null : apurado.regime(), apurado == null ? null : apurado.base());
    }

    private static String semMotivo(String motivo) {
        return motivo == null || motivo.equalsIgnoreCase("SEM MOTIVO") ? null : motivo;
    }

    private static List<DadosCadastrais.RegimeAno> regimes(JsonNode lista) {
        var r = new ArrayList<DadosCadastrais.RegimeAno>();
        for (JsonNode item : lista) {
            if (item.isObject()) {
                if (texto(item, "cnpj_da_scp") != null) {
                    continue; // escrituração de sociedade em conta de participação, não da própria empresa
                }
                String forma = texto(item, "forma_de_tributacao");
                if (forma != null) {
                    r.add(new DadosCadastrais.RegimeAno(item.path("ano").isNumber() ? Integer.valueOf(item.path("ano").asInt())
                            : inteiro(texto(item, "ano")), forma));
                }
            } else if (item.isString()) { // formato alternativo: "LUCRO PRESUMIDO (2023)"
                var m = java.util.regex.Pattern.compile("^(.*?)\\s*\\((\\d{4})\\)$").matcher(item.asString().trim());
                r.add(m.matches() ? new DadosCadastrais.RegimeAno(Integer.valueOf(m.group(2)), m.group(1))
                        : new DadosCadastrais.RegimeAno(null, item.asString().trim()));
            }
        }
        r.sort(java.util.Comparator.comparing(DadosCadastrais.RegimeAno::ano,
                java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder())));
        return List.copyOf(r);
    }

    private static String texto(JsonNode n, String campo) {
        JsonNode v = n.path(campo);
        if (v.isMissingNode() || v.isNull()) {
            return null;
        }
        String s = v.asString().trim();
        return s.isEmpty() ? null : s;
    }

    private static Boolean booleano(JsonNode v) {
        if (v.isBoolean()) {
            return v.asBoolean();
        }
        if (v.isString()) {
            String s = v.asString().trim().toUpperCase();
            if (s.equals("S") || s.equals("SIM") || s.equals("TRUE")) {
                return true;
            }
            if (s.equals("N") || s.equals("NAO") || s.equals("NÃO") || s.equals("FALSE")) {
                return false;
            }
        }
        return null;
    }

    private static Integer inteiro(String s) {
        try {
            return s == null ? null : Integer.valueOf(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static String formatarCnae(String cod) {
        String d = cod.replaceAll("\\D", "");
        if (d.length() == 6) {
            d = "0" + d;
        }
        if (d.length() != 7) {
            return cod;
        }
        return d.substring(0, 4) + "-" + d.charAt(4) + "/" + d.substring(5);
    }
}
