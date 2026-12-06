package br.assistentefiscal.basenormativa;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import br.assistentefiscal.comum.ErroNegocio;
import br.assistentefiscal.config.AppProperties;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Catálogo versionado das regras de conferência.
 *
 * <p>As regras-base ficam no código (basenormativa/regras.json, sob controle de versão). O status de validação de
 * cada regra (aprovação por especialista) e seu histórico ficam em um arquivo técnico no diretório de dados, sem
 * nenhum dado fiscal de consultas.
 */
@Component
public class CatalogoRegras {

    private static final Logger LOG = LoggerFactory.getLogger(CatalogoRegras.class);
    static final Set<String> STATUS_PERMITIDOS = Set.of("PENDENTE_VALIDACAO", "EM_ANALISE", "VALIDADA", "REPROVADA");

    private final ObjectMapper json;
    private final Path arquivoEstado;
    private final Map<String, Regra> regras = new LinkedHashMap<>();
    private String versaoCatalogo;

    public record EstadoRegra(String statusValidacao, String responsavel, String dataAprovacao, String versao,
            List<Regra.HistoricoRegra> historico) {
    }

    public CatalogoRegras(ObjectMapper json, AppProperties props) throws IOException {
        this.json = json;
        this.arquivoEstado = Path.of(props.monitoramento().diretorio(), "regras-estado.json");
        carregar();
    }

    private void carregar() throws IOException {
        try (InputStream in = new ClassPathResource("basenormativa/regras.json").getInputStream()) {
            JsonNode raiz = json.readTree(in);
            versaoCatalogo = raiz.path("versaoCatalogo").asString();
            String dataCadastro = raiz.path("dataCadastro").asString();
            for (JsonNode n : raiz.path("regras")) {
                Regra r = json.treeToValue(n, Regra.class);
                var hist = new ArrayList<Regra.HistoricoRegra>();
                hist.add(new Regra.HistoricoRegra(dataCadastro, "1", r.statusValidacao(), "Equipe de desenvolvimento",
                        "Cadastro inicial da regra"));
                regras.put(r.id(), r.comEstado(r.statusValidacao(), null, null, "1", hist).comCadastro(dataCadastro));
            }
        }
        if (Files.exists(arquivoEstado)) {
            try {
                Map<String, EstadoRegra> estados = json.readValue(arquivoEstado.toFile(),
                        new TypeReference<Map<String, EstadoRegra>>() {
                        });
                estados.forEach((id, e) -> {
                    var r = regras.get(id);
                    if (r != null && !"OFICIAL_MOTOR".equals(r.origem())) {
                        regras.put(id, r.comEstado(e.statusValidacao(), e.responsavel(), e.dataAprovacao(), e.versao(),
                                e.historico()));
                    }
                });
            } catch (RuntimeException ex) {
                LOG.warn("Arquivo de estado das regras ilegível; usando status do catálogo-base.");
            }
        }
    }

    public String versaoCatalogo() {
        return versaoCatalogo;
    }

    public Collection<Regra> todas() {
        return List.copyOf(regras.values());
    }

    public Regra get(String id) {
        var r = regras.get(id);
        if (r == null) {
            throw new IllegalStateException("Regra não cadastrada: " + id);
        }
        return r;
    }

    public boolean vigente(String id, LocalDate data) {
        var r = get(id);
        return Datas.vigente(data, r.vigenciaInicio(), r.vigenciaFim());
    }

    /** Registra a decisão de revisão técnica sobre uma regra (nunca altera o conteúdo da regra). */
    public synchronized Regra registrarValidacao(String id, String status, String responsavel, String observacao) {
        var r = regras.get(id);
        if (r == null) {
            throw new ErroNegocio(HttpStatus.NOT_FOUND, "Regra não encontrada.");
        }
        if ("OFICIAL_MOTOR".equals(r.origem())) {
            throw new ErroNegocio(HttpStatus.BAD_REQUEST,
                    "Regras de origem oficial (motores da Receita) não passam por esta validação.");
        }
        if (!STATUS_PERMITIDOS.contains(status)) {
            throw new ErroNegocio(HttpStatus.BAD_REQUEST, "Status de validação inválido.");
        }
        if (responsavel == null || responsavel.isBlank()) {
            throw new ErroNegocio(HttpStatus.BAD_REQUEST, "Informe o responsável pela revisão.");
        }
        String hoje = LocalDate.now().toString();
        int versao = Integer.parseInt(r.versao() == null ? "1" : r.versao()) + 1;
        var hist = new ArrayList<>(r.historico() == null ? List.of() : r.historico());
        hist.add(new Regra.HistoricoRegra(hoje, String.valueOf(versao), status, responsavel.trim(), observacao));
        var nova = r.comEstado(status, responsavel.trim(), "VALIDADA".equals(status) ? hoje : r.dataAprovacao(),
                String.valueOf(versao), hist);
        regras.put(id, nova);
        salvarEstado();
        return nova;
    }

    private void salvarEstado() {
        var estados = new LinkedHashMap<String, EstadoRegra>();
        regras.values().stream().filter(r -> !"OFICIAL_MOTOR".equals(r.origem()))
                .forEach(r -> estados.put(r.id(), new EstadoRegra(r.statusValidacao(), r.responsavelAprovacao(),
                        r.dataAprovacao(), r.versao(), r.historico())));
        try {
            Files.createDirectories(arquivoEstado.getParent());
            Path tmp = arquivoEstado.resolveSibling("regras-estado.json.tmp");
            json.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), estados);
            Files.move(tmp, arquivoEstado, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            throw new ErroNegocio(HttpStatus.INTERNAL_SERVER_ERROR, "Não foi possível gravar o estado das regras.");
        }
    }
}
