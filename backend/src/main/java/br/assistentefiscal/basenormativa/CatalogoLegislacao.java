package br.assistentefiscal.basenormativa;

import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Catálogo de atos normativos e fontes oficiais, organizado por assunto, com pesquisa por palavra-chave e número. */
@Component
public class CatalogoLegislacao {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Ato(String id, String tipo, String nome, String numero, String data, String orgao, String assunto,
            String link, String linkObservacao, String vigenciaInicio, String vigenciaFim, String situacao,
            List<String> tributos, List<String> assuntos) {
    }

    private final List<Ato> atos;
    private final String observacao;
    private final String versao;

    public CatalogoLegislacao(ObjectMapper json) throws IOException {
        try (InputStream in = new ClassPathResource("basenormativa/legislacao.json").getInputStream()) {
            JsonNode raiz = json.readTree(in);
            this.observacao = raiz.path("observacao").asString();
            this.versao = raiz.path("versaoCatalogo").asString();
            this.atos = json.treeToValue(raiz.path("atos"),
                    json.getTypeFactory().constructCollectionType(List.class, Ato.class));
        }
    }

    public String observacao() {
        return observacao;
    }

    public String versao() {
        return versao;
    }

    public List<Ato> pesquisar(String termo, String tributo, String assunto) {
        String t = normalizar(termo);
        return atos.stream().filter(a -> t.isEmpty() || normalizar(String.join(" ", a.nome(), a.numero(),
                a.assunto(), a.tipo(), a.orgao(), String.join(" ", a.tributos()), String.join(" ", a.assuntos())))
                .contains(t) || normalizar(a.numero()).replace(".", "").contains(t.replace(".", "")))
                .filter(a -> tributo == null || tributo.isBlank() || a.tributos().stream().anyMatch(x -> x.equalsIgnoreCase(tributo)))
                .filter(a -> assunto == null || assunto.isBlank() || a.assuntos().stream().anyMatch(x -> x.equalsIgnoreCase(assunto)))
                .toList();
    }

    public List<Ato> todos() {
        return atos;
    }

    static String normalizar(String s) {
        if (s == null) {
            return "";
        }
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }
}
