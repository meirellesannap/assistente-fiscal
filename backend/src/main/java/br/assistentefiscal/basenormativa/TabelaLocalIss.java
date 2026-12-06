package br.assistentefiscal.basenormativa;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Exceções de local de incidência do ISS (LC 116/2003, art. 3º) e responsabilidade do tomador (art. 6º, § 2º, II). */
@Component
public class TabelaLocalIss {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Excecao(String inciso, List<String> subitens, List<String> itens, List<String> excetoSubitens,
            String local, String referencia, @com.fasterxml.jackson.annotation.JsonProperty("questionado") Boolean questionadoStf) {

        /** Inciso questionado judicialmente: não é aplicado automaticamente. */
        public boolean questionado() {
            return Boolean.TRUE.equals(questionadoStf);
        }

        boolean abrange(String subitem) {
            if (subitens != null && subitens.contains(subitem)) {
                return true;
            }
            if (itens != null) {
                String item = subitem.contains(".") ? subitem.substring(0, subitem.indexOf('.')) : subitem;
                return itens.contains(item) && (excetoSubitens == null || !excetoSubitens.contains(subitem));
            }
            return false;
        }
    }

    private final List<Excecao> excecoes = new ArrayList<>();
    private final List<String> responsabilidadeTomador = new ArrayList<>();
    private final String dispositivoResponsabilidade;

    public TabelaLocalIss(ObjectMapper json) throws IOException {
        try (InputStream in = new ClassPathResource("basenormativa/iss-local-incidencia.json").getInputStream()) {
            JsonNode raiz = json.readTree(in);
            for (JsonNode n : raiz.path("excecoes")) {
                excecoes.add(json.treeToValue(n, Excecao.class));
            }
            raiz.path("responsabilidadeTomador").path("subitens").forEach(n -> responsabilidadeTomador.add(n.asString()));
            dispositivoResponsabilidade = raiz.path("responsabilidadeTomador").path("dispositivo").asString();
        }
    }

    public Optional<Excecao> excecaoPara(String subitem) {
        return excecoes.stream().filter(e -> e.abrange(subitem)).findFirst();
    }

    public boolean tomadorResponsavel(String subitem) {
        return responsabilidadeTomador.contains(subitem);
    }

    public String dispositivoResponsabilidade() {
        return dispositivoResponsabilidade;
    }
}
