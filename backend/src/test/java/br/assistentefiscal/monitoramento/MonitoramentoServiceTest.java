package br.assistentefiscal.monitoramento;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import br.assistentefiscal.TestesHttp;
import br.assistentefiscal.TestesHttp.Resposta;
import br.assistentefiscal.comum.ErroNegocio;
import br.assistentefiscal.config.AppProperties;
import br.assistentefiscal.monitoramento.Modelos.FonteMonitorada;
import tools.jackson.databind.json.JsonMapper;

/** Monitoramento contra uma "fonte oficial" simulada localmente. */
class MonitoramentoServiceTest {

    @TempDir
    Path dir;
    private TestesHttp http;
    private FonteMonitorada fonte;

    @BeforeEach
    void iniciar() throws Exception {
        http = new TestesHttp();
        fonte = new FonteMonitorada("teste", "Lei de teste", "PAGINA", http.url() + "/lei.htm", null, List.of("CBS"), "Teste");
    }

    @AfterEach
    void encerrar() {
        http.close();
    }

    private MonitoramentoService novo() {
        var props = new AppProperties(null, null, null, new AppProperties.Monitoramento(true, dir.toString(), "-", 5));
        return new MonitoramentoService(props, JsonMapper.builder().build(), List.of(fonte));
    }

    @Test
    void linhaDeBaseDeteccaoERevisao() {
        var s = novo();
        http.responder(Resposta.html("<html><body><p>Art. 1º Texto original.</p><p>Art. 2º Mantido.</p></body></html>", "ISO-8859-1"));
        var e1 = s.verificar(fonte);
        assertEquals("OK", e1.situacao());
        assertTrue(e1.mensagem().contains("Linha de base"));
        assertTrue(s.publicacoes().isEmpty());

        // Sem mudança
        assertEquals("OK", s.verificar(fonte).situacao());
        assertTrue(s.publicacoes().isEmpty());

        // Mudança no texto oficial
        http.responder(Resposta.html("<html><body><p>Art. 1º Nova alíquota da CBS em 1º de janeiro de 2027.</p>"
                + "<p>Art. 2º Mantido.</p></body></html>", "ISO-8859-1"));
        var e3 = s.verificar(fonte);
        assertEquals("ALTERADA", e3.situacao());
        var pubs = s.publicacoes();
        assertEquals(1, pubs.size());
        var p = pubs.get(0);
        assertEquals("DETECTADA", p.status());
        assertEquals(1, p.linhasIncluidas());
        assertEquals(1, p.linhasRemovidas());
        assertTrue(p.tributosPotenciais().contains("CBS"));
        assertTrue(p.datasCitadas().contains("1º de janeiro de 2027"));

        // Fluxo de revisão: não pula etapas
        assertThrows(ErroNegocio.class, () -> s.alterarStatus(p.id(), "PUBLICADA", "Analista", null));
        assertThrows(ErroNegocio.class, () -> s.alterarStatus(p.id(), "EM_ANALISE", " ", null));
        s.alterarStatus(p.id(), "EM_ANALISE", "Especialista A", "Lendo o texto");
        s.alterarStatus(p.id(), "VALIDADA", "Especialista A", "Confere");
        var fim = s.alterarStatus(p.id(), "PUBLICADA", "Especialista B", "Regra atualizada na versão 1.1");
        assertEquals(4, fim.historico().size());
        assertThrows(ErroNegocio.class, () -> s.alterarStatus(p.id(), "DESCARTADA", "X", null));

        // Estado persiste (somente dados técnicos)
        var recarregado = novo();
        assertEquals("PUBLICADA", recarregado.publicacoes().get(0).status());
        assertTrue(Files.exists(dir.resolve("monitoramento.json")));
    }

    @Test
    void fonteIndisponivelMantemDataDaUltimaVerificacaoComSucesso() {
        var s = novo();
        http.responder(Resposta.html("<p>Texto</p>", "UTF-8"));
        var ok = s.verificar(fonte);
        assertNotNull(ok.ultimaVerificacaoComSucesso());

        http.responder(Resposta.json(500, "{}"));
        var falha = s.verificar(fonte);
        assertEquals("INDISPONIVEL", falha.situacao());
        assertEquals(ok.ultimaVerificacaoComSucesso(), falha.ultimaVerificacaoComSucesso());
        assertTrue(s.publicacoes().isEmpty(), "indisponibilidade não gera publicação");
    }

    @Test
    void fonteQueNuncaRespondeu() {
        var s = novo();
        http.close();
        var e = s.verificar(fonte);
        assertEquals("INDISPONIVEL", e.situacao());
        assertNull(e.ultimaVerificacaoComSucesso());
    }
}
