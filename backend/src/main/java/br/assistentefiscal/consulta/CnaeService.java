package br.assistentefiscal.consulta;

import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import br.assistentefiscal.comum.Fonte;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Consulta da descrição oficial de uma subclasse CNAE na API de serviços de dados do IBGE (CONCLA). A CNAE é
 * informação cadastral: a ferramenta não conclui tratamento tributário a partir dela.
 */
@Service
public class CnaeService {

    public record ResultadoCnae(String codigo, boolean encontrado, String descricao, String classe, String secao,
            List<String> atividades, Fonte fonte, String mensagem) {
    }

    private final String urlBase;
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8))
            .proxy(ProxySelector.getDefault()).build();

    public CnaeService(@Value("${app.cnae.ibge-url:https://servicodados.ibge.gov.br/api/v2/cnae/subclasses}") String urlBase,
            ObjectMapper json) {
        this.urlBase = urlBase;
        this.json = json;
    }

    static final String AVISO = "A CNAE descreve a atividade econômica cadastrada. Ela não determina sozinha o regime "
            + "tributário nem as retenções: a conferência considera a natureza real do serviço prestado.";

    public ResultadoCnae consultar(String entrada) {
        String codigo = entrada.replaceAll("\\D", "");
        var fonte = new Fonte("IBGE — Classificação Nacional de Atividades Econômicas (CONCLA)",
                "https://concla.ibge.gov.br/", OffsetDateTime.now(), true);
        if (codigo.length() != 7) {
            return new ResultadoCnae(codigo, false, null, null, null, List.of(), fonte,
                    "Informe a subclasse CNAE com 7 dígitos (por exemplo 8630-5/03).");
        }
        try {
            var req = HttpRequest.newBuilder(URI.create(urlBase + "/" + codigo)).timeout(Duration.ofSeconds(10))
                    .header("Accept", "application/json").GET().build();
            var res = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (res.statusCode() != 200) {
                return indisponivel(codigo, fonte);
            }
            JsonNode n = json.readTree(res.body());
            if (n.isArray()) {
                n = n.size() > 0 ? n.get(0) : null;
            }
            if (n == null || n.path("descricao").isMissingNode()) {
                return new ResultadoCnae(codigo, false, null, null, null, List.of(), fonte,
                        "Subclasse CNAE não encontrada na base do IBGE.");
            }
            var atividades = new ArrayList<String>();
            n.path("atividades").forEach(a -> atividades.add(a.asString()));
            return new ResultadoCnae(codigo, true, n.path("descricao").asString(),
                    n.path("classe").path("descricao").asString(null),
                    n.path("classe").path("grupo").path("divisao").path("secao").path("descricao").asString(null),
                    atividades, fonte, AVISO);
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return indisponivel(codigo, fonte);
        }
    }

    private static ResultadoCnae indisponivel(String codigo, Fonte fonte) {
        return new ResultadoCnae(codigo, false, null, null, null, List.of(), fonte,
                "A base de CNAE do IBGE não respondeu. A descrição da atividade não pôde ser confirmada.");
    }
}
