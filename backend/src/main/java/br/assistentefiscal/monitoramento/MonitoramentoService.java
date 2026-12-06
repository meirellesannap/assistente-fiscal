package br.assistentefiscal.monitoramento;

import java.io.IOException;
import java.io.InputStream;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import br.assistentefiscal.comum.ErroNegocio;
import br.assistentefiscal.config.AppProperties;
import br.assistentefiscal.monitoramento.Modelos.EstadoFonte;
import br.assistentefiscal.monitoramento.Modelos.Evento;
import br.assistentefiscal.monitoramento.Modelos.FonteMonitorada;
import br.assistentefiscal.monitoramento.Modelos.Publicacao;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Monitora fontes oficiais. Quando uma fonte muda, registra a publicação detectada com um resumo das diferenças e a
 * coloca na fila de revisão técnica. Nenhuma regra de cálculo é alterada automaticamente.
 *
 * <p>Arquivos técnicos guardados (diretório configurável): estado das fontes, fila de revisão e o último texto de cada
 * fonte pública (para comparação). Nenhum dado de consultas de usuários é gravado.
 */
@Service
public class MonitoramentoService {

    private static final Logger LOG = LoggerFactory.getLogger(MonitoramentoService.class);
    static final List<String> FLUXO = List.of("DETECTADA", "EM_ANALISE", "VALIDADA", "PUBLICADA");
    static final Set<String> STATUS = Set.of("DETECTADA", "EM_ANALISE", "VALIDADA", "PUBLICADA", "DESCARTADA");
    private static final int MAX_TRECHOS = 25;

    private final List<FonteMonitorada> fontes;
    private final Path dir;
    private final ObjectMapper json;
    private final boolean habilitado;
    private final HttpClient http;
    private final Duration timeout;
    private final Map<String, EstadoFonte> estados = new LinkedHashMap<>();
    private final List<Publicacao> publicacoes = new ArrayList<>();

    @org.springframework.beans.factory.annotation.Autowired
    public MonitoramentoService(AppProperties props, ObjectMapper json) throws IOException {
        this(props, json, carregarFontes(json));
    }

    MonitoramentoService(AppProperties props, ObjectMapper json, List<FonteMonitorada> fontes) {
        this.json = json;
        this.fontes = fontes;
        this.dir = Path.of(props.monitoramento().diretorio());
        this.habilitado = props.monitoramento().habilitado();
        this.timeout = Duration.ofSeconds(props.monitoramento().timeoutSegundos());
        this.http = HttpClient.newBuilder().connectTimeout(timeout).proxy(ProxySelector.getDefault())
                .followRedirects(HttpClient.Redirect.NORMAL).build();
        carregarEstado();
    }

    static List<FonteMonitorada> carregarFontes(ObjectMapper json) throws IOException {
        try (InputStream in = new ClassPathResource("basenormativa/fontes-monitoradas.json").getInputStream()) {
            JsonNode raiz = json.readTree(in);
            var lista = new ArrayList<FonteMonitorada>();
            for (JsonNode n : raiz.path("fontes")) {
                lista.add(json.treeToValue(n, FonteMonitorada.class));
            }
            return List.copyOf(lista);
        }
    }

    private synchronized void carregarEstado() {
        Path arq = dir.resolve("monitoramento.json");
        if (Files.exists(arq)) {
            try {
                var e = json.readValue(arq.toFile(), Modelos.Estado.class);
                e.fontes().forEach(f -> estados.put(f.fonteId(), f));
                publicacoes.addAll(e.publicacoes());
            } catch (RuntimeException ex) {
                LOG.warn("Estado do monitoramento ilegível; iniciando vazio.");
            }
        }
    }

    private synchronized void salvarEstado() {
        try {
            Files.createDirectories(dir);
            Path tmp = dir.resolve("monitoramento.json.tmp");
            json.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(),
                    new Modelos.Estado(List.copyOf(estados.values()), List.copyOf(publicacoes)));
            Files.move(tmp, dir.resolve("monitoramento.json"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            LOG.error("Não foi possível gravar o estado do monitoramento: {}", e.getClass().getSimpleName());
        }
    }

    public boolean habilitado() {
        return habilitado;
    }

    public List<FonteMonitorada> fontes() {
        return fontes;
    }

    public synchronized Map<String, EstadoFonte> estados() {
        return Map.copyOf(estados);
    }

    public synchronized List<Publicacao> publicacoes() {
        return publicacoes.stream().sorted((a, b) -> b.detectadaEm().compareTo(a.detectadaEm())).toList();
    }

    @Scheduled(cron = "${app.monitoramento.cron}")
    public void verificacaoAgendada() {
        if (habilitado) {
            verificarTodas();
        }
    }

    public List<EstadoFonte> verificarTodas() {
        var r = new ArrayList<EstadoFonte>();
        for (var f : fontes) {
            r.add(verificar(f));
        }
        return r;
    }

    EstadoFonte verificar(FonteMonitorada f) {
        String agora = OffsetDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        EstadoFonte anterior;
        synchronized (this) {
            anterior = estados.get(f.id());
        }
        String sucessoAnterior = anterior == null ? null : anterior.ultimaVerificacaoComSucesso();
        try {
            var req = HttpRequest.newBuilder(URI.create(f.url())).timeout(timeout)
                    .header("User-Agent", "assistente-fiscal-monitoramento/1.0")
                    .header("Accept", "GITHUB".equals(f.tipo()) ? "application/vnd.github+json" : "text/html,*/*").GET().build();
            var res = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (res.statusCode() != 200) {
                return registrar(new EstadoFonte(f.id(), agora, sucessoAnterior, anterior == null ? null : anterior.ultimoHash(),
                        "INDISPONIVEL", "A fonte respondeu com HTTP " + res.statusCode() + ".",
                        anterior == null ? null : anterior.referencia()));
            }
            String texto;
            String referencia;
            if ("GITHUB".equals(f.tipo())) {
                JsonNode c = json.readTree(res.body());
                String sha = c.path("sha").asString("");
                String msg = c.path("commit").path("message").asString("");
                String dataCommit = c.path("commit").path("committer").path("date").asString("");
                texto = "commit " + sha + "\n" + dataCommit + "\n" + msg;
                referencia = sha.length() >= 12 ? sha.substring(0, 12) + " (" + dataCommit + ")" : sha;
            } else {
                var cs = ExtratorTexto.detectarCharset(res.headers().firstValue("content-type").orElse(null), res.body());
                texto = ExtratorTexto.htmlParaTexto(new String(res.body(), cs));
                referencia = null;
            }
            String hash = ExtratorTexto.sha256(texto);
            if (anterior == null || anterior.ultimoHash() == null) {
                salvarTexto(f.id(), texto);
                return registrar(new EstadoFonte(f.id(), agora, agora, hash, "OK",
                        "Linha de base registrada. Alterações futuras serão comparadas com esta versão.", referencia));
            }
            if (!hash.equals(anterior.ultimoHash())) {
                String textoAnterior = lerTexto(f.id());
                registrarPublicacao(f, agora, anterior, referencia, textoAnterior, texto);
                salvarTexto(f.id(), texto);
                return registrar(new EstadoFonte(f.id(), agora, agora, hash, "ALTERADA",
                        "Alteração detectada e enviada para revisão técnica.", referencia));
            }
            return registrar(new EstadoFonte(f.id(), agora, agora, hash, "OK", "Sem alterações desde a última verificação.",
                    referencia != null ? referencia : anterior.referencia()));
        } catch (IOException | RuntimeException e) {
            return registrar(new EstadoFonte(f.id(), agora, sucessoAnterior, anterior == null ? null : anterior.ultimoHash(),
                    "INDISPONIVEL", "A fonte não respondeu (" + e.getClass().getSimpleName() + ").",
                    anterior == null ? null : anterior.referencia()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return anterior;
        }
    }

    private void registrarPublicacao(FonteMonitorada f, String agora, EstadoFonte anterior, String referencia,
            String textoAnterior, String texto) {
        var dif = textoAnterior == null ? new ExtratorTexto.Diferenca(List.of(), List.of())
                : ExtratorTexto.diferenca(textoAnterior, texto);
        var todas = Stream.concat(dif.incluidas().stream(), dif.removidas().stream()).toList();
        String resumo = textoAnterior == null ? "Conteúdo da fonte mudou (texto anterior indisponível para comparação)."
                : dif.incluidas().size() + " trecho(s) incluído(s) e " + dif.removidas().size()
                        + " removido(s) em relação à versão anterior. Revise o texto oficial antes de qualquer ajuste de regra.";
        var pub = new Publicacao(UUID.randomUUID().toString(), f.id(), f.nome(), f.link(), agora,
                anterior.referencia() != null ? anterior.referencia() : anterior.ultimoHash().substring(0, 12),
                referencia != null ? referencia : ExtratorTexto.sha256(texto).substring(0, 12), dif.incluidas().size(),
                dif.removidas().size(), cortar(dif.incluidas()), cortar(dif.removidas()),
                ExtratorTexto.tributosCitados(todas), ExtratorTexto.datasCitadas(dif.incluidas()), resumo, "DETECTADA",
                List.of(new Evento(agora, "DETECTADA", "Monitoramento automático", "Publicação detectada")));
        synchronized (this) {
            publicacoes.add(pub);
        }
    }

    private static List<String> cortar(List<String> linhas) {
        return linhas.stream().limit(MAX_TRECHOS).map(l -> l.length() > 400 ? l.substring(0, 400) + "…" : l).toList();
    }

    private EstadoFonte registrar(EstadoFonte e) {
        synchronized (this) {
            estados.put(e.fonteId(), e);
        }
        salvarEstado();
        return e;
    }

    private void salvarTexto(String id, String texto) {
        try {
            Path p = dir.resolve("fontes").resolve(id + ".txt");
            Files.createDirectories(p.getParent());
            Files.writeString(p, texto, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.warn("Não foi possível gravar o texto da fonte {}", id);
        }
    }

    private String lerTexto(String id) {
        try {
            Path p = dir.resolve("fontes").resolve(id + ".txt");
            return Files.exists(p) ? Files.readString(p, StandardCharsets.UTF_8) : null;
        } catch (IOException e) {
            return null;
        }
    }

    /** Avança a publicação no fluxo de revisão (DETECTADA → EM_ANALISE → VALIDADA → PUBLICADA) ou a descarta. */
    public synchronized Publicacao alterarStatus(String id, String novo, String responsavel, String observacao) {
        if (!STATUS.contains(novo)) {
            throw new ErroNegocio(HttpStatus.BAD_REQUEST, "Status inválido.");
        }
        if (responsavel == null || responsavel.isBlank()) {
            throw new ErroNegocio(HttpStatus.BAD_REQUEST, "Informe o responsável pela revisão.");
        }
        int idx = -1;
        for (int i = 0; i < publicacoes.size(); i++) {
            if (publicacoes.get(i).id().equals(id)) {
                idx = i;
            }
        }
        if (idx < 0) {
            throw new ErroNegocio(HttpStatus.NOT_FOUND, "Publicação não encontrada.");
        }
        var p = publicacoes.get(idx);
        if ("DESCARTADA".equals(p.status()) || "PUBLICADA".equals(p.status())) {
            throw new ErroNegocio(HttpStatus.CONFLICT, "Esta publicação já foi encerrada (" + p.status() + ").");
        }
        if (!"DESCARTADA".equals(novo)) {
            int atual = FLUXO.indexOf(p.status());
            int alvo = FLUXO.indexOf(novo);
            if (alvo != atual + 1) {
                throw new ErroNegocio(HttpStatus.CONFLICT, "Transição não permitida: de " + p.status() + " só é possível "
                        + "avançar para " + FLUXO.get(Math.min(atual + 1, FLUXO.size() - 1)) + " ou descartar.");
            }
        }
        var hist = new ArrayList<>(p.historico());
        hist.add(new Evento(OffsetDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME), novo,
                responsavel.trim(), observacao));
        var nova = new Publicacao(p.id(), p.fonteId(), p.fonteNome(), p.link(), p.detectadaEm(), p.referenciaAnterior(),
                p.referenciaNova(), p.linhasIncluidas(), p.linhasRemovidas(), p.trechosIncluidos(), p.trechosRemovidos(),
                p.tributosPotenciais(), p.datasCitadas(), p.resumo(), novo, List.copyOf(hist));
        publicacoes.set(idx, nova);
        salvarEstado();
        return nova;
    }
}
