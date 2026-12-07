package br.assistentefiscal.basenormativa;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import br.assistentefiscal.comum.Fonte;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Natureza do rendimento da EFD-Reinf (Tabela 01, grupo 15 — rendimentos pagos a pessoa jurídica), com os tributos
 * retidos que a própria tabela oficial indica, e a sugestão de natureza por subitem da LC 116/2003 (cadastro da equipe).
 */
@Component
public class CatalogoNaturezasRendimento {

    /** categoriaIrrf: PROFISSIONAL, LIMPEZA_MAO_DE_OBRA, COMISSOES ou null (alíquota do IRRF não cadastrada). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Natureza(String codigo, String descricao, List<String> tributos, String categoriaIrrf, String observacao) {

        public boolean retem(String tributo) {
            return tributos != null && tributos.contains(tributo);
        }
    }

    private final Map<String, Natureza> naturezas = new LinkedHashMap<>();
    private final Map<String, List<String>> servicos = new LinkedHashMap<>();
    private final Map<String, String> observacoesServicos = new LinkedHashMap<>();
    private final Fonte fonte;
    private final String observacao;

    public CatalogoNaturezasRendimento(ObjectMapper json) throws IOException {
        try (InputStream in = new ClassPathResource("basenormativa/naturezas-rendimento.json").getInputStream()) {
            JsonNode raiz = json.readTree(in);
            for (JsonNode n : raiz.path("naturezas")) {
                var nat = json.treeToValue(n, Natureza.class);
                naturezas.put(nat.codigo(), nat);
            }
            raiz.path("servicos").properties().forEach(e -> {
                var cods = new ArrayList<String>();
                e.getValue().forEach(c -> cods.add(c.asString()));
                servicos.put(e.getKey(), List.copyOf(cods));
            });
            raiz.path("observacoesServicos").properties().forEach(e -> observacoesServicos.put(e.getKey(), e.getValue().asString()));
            fonte = new Fonte(raiz.path("fonte").path("nome").asString(), raiz.path("fonte").path("url").asString(), null, true);
            observacao = raiz.path("observacao").asString();
        }
    }

    public List<Natureza> listar() {
        return List.copyOf(naturezas.values());
    }

    public Optional<Natureza> buscar(String codigo) {
        return Optional.ofNullable(codigo == null ? null : naturezas.get(codigo.trim()));
    }

    /** Naturezas sugeridas para o subitem (podem ser várias: a escolha depende do serviço contratado). */
    public List<Natureza> sugestoes(String subitem) {
        return servicos.getOrDefault(subitem, List.of()).stream().map(naturezas::get).filter(java.util.Objects::nonNull).toList();
    }

    public Optional<String> observacaoServico(String subitem) {
        return Optional.ofNullable(observacoesServicos.get(subitem));
    }

    public Fonte fonte() {
        return fonte;
    }

    public String observacao() {
        return observacao;
    }
}
