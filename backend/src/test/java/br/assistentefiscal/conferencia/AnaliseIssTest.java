package br.assistentefiscal.conferencia;

import static br.assistentefiscal.conferencia.Cenarios.contexto;
import static br.assistentefiscal.conferencia.Cenarios.v;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import br.assistentefiscal.basenormativa.BaseOficialRepository;
import br.assistentefiscal.basenormativa.BaseOficialRepository.ServicoLc116;
import br.assistentefiscal.basenormativa.TabelaLocalIss;
import br.assistentefiscal.conferencia.ConferenciaRequest.Nota;
import br.assistentefiscal.conferencia.ConferenciaRequest.Regime;
import br.assistentefiscal.motor.MunicipiosService;
import tools.jackson.databind.json.JsonMapper;

class AnaliseIssTest {

    static final LocalDate D = LocalDate.of(2026, 11, 10);
    static final int VITORIA = 3205309, VILA_VELHA = 3205200, CARIACICA = 3201308;

    @TempDir
    Path dir;
    AnaliseIss a;
    BaseOficialRepository base;

    @BeforeEach
    void iniciar() throws Exception {
        base = mock(BaseOficialRepository.class);
        when(base.buscarServico(any(), any())).thenReturn(Optional.empty());
        when(base.buscarServico(eq("4.03"), any())).thenReturn(Optional.of(new ServicoLc116("4.03", "Hospitais, clínicas...", "2026-01-01", null)));
        when(base.buscarServico(eq("7.02"), any())).thenReturn(Optional.of(new ServicoLc116("7.02", "Execução de obras...", "2026-01-01", null)));
        when(base.buscarServico(eq("17.05"), any())).thenReturn(Optional.of(new ServicoLc116("17.05", "Fornecimento de mão-de-obra...", "2026-01-01", null)));
        var mun = mock(MunicipiosService.class);
        when(mun.descrever(any())).thenAnswer(i -> "IBGE " + i.getArgument(0));
        when(mun.nome(anyInt())).thenReturn(Optional.empty());
        a = new AnaliseIss(base, Cenarios.regras(dir), new TabelaLocalIss(JsonMapper.builder().build()), mun);
    }

    static Nota nota(String servico, Integer prestador, Integer prestacao, Integer incidencia, String aliq, String iss,
            Boolean retido, String base) {
        return new Nota("1", D, null, prestador, "ES", prestacao, "ES", incidencia, servico, null, v("1000.00"), null, null,
                v(base), v(iss), retido, v(aliq), null, null, null, null, null, null, null);
    }

    private static ItemConferencia item(List<ItemConferencia> itens, String informacao) {
        return itens.stream().filter(i -> i.informacao().startsWith(informacao)).findFirst()
                .orElseThrow(() -> new AssertionError("Item ausente: " + informacao + " em " + itens.stream().map(ItemConferencia::informacao).toList()));
    }

    @Test
    void notaCorretaRegraGeral() {
        var itens = a.analisar(contexto(Regime.REGIME_REGULAR, nota("4.03", VITORIA, VITORIA, VITORIA, "5", "50.00", false, "1000.00")));
        for (String i : List.of("Código do serviço", "Local de incidência", "Base de cálculo", "Alíquota do ISS — limites", "Valor do ISS")) {
            assertEquals(Status.CORRETO, item(itens, i).status(), i);
        }
        assertEquals(Status.NAO_APLICAVEL, item(itens, "Retenção").status());
        assertEquals("ISS-LOCAL-GERAL", item(itens, "Local de incidência").regraId());
    }

    @Test
    void subitemInexistente() {
        var itens = a.analisar(contexto(Regime.REGIME_REGULAR, nota("99.99", VITORIA, VITORIA, VITORIA, "5", "50.00", false, "1000.00")));
        assertEquals(Status.DIVERGENTE, item(itens, "Código do serviço").status());
    }

    @Test
    void obraIncideNoLocalDaPrestacaoERetencaoPeloTomador() {
        var itens = a.analisar(contexto(Regime.REGIME_REGULAR, nota("7.02", VITORIA, CARIACICA, VILA_VELHA, "3", "30.00", false, "1000.00")));
        var local = item(itens, "Local de incidência");
        assertEquals(Status.DIVERGENTE, local.status());
        assertTrue(local.fundamentacao().stream().anyMatch(f -> f.dispositivo().contains("inciso III")));
        assertEquals(Status.DIVERGENTE, item(itens, "Retenção").status(), "art. 6º, § 2º, II: tomador PJ deve reter");
    }

    @Test
    void maoDeObraIncideNoTomador() {
        var n = nota("17.05", VITORIA, VITORIA, VITORIA, "5", "50.00", true, "1000.00");
        var req = new ConferenciaRequest(new ConferenciaRequest.Fornecedor(Cenarios.CNPJ_FICTICIO, null, Regime.REGIME_REGULAR, false),
                n, new ConferenciaRequest.Tomador(true, CARIACICA), null, null);
        var ctx = new Contexto(req, D, Regime.REGIME_REGULAR, "MANUAL", contexto(Regime.REGIME_REGULAR, n).cadastro(), true);
        var itens = a.analisar(ctx);
        assertEquals(Status.DIVERGENTE, item(itens, "Local de incidência").status(), "deveria ser o município do tomador");
        assertEquals(Status.CORRETO, item(itens, "Retenção").status());
    }

    @Test
    void aliquotaForaDosLimites() {
        assertEquals(Status.DIVERGENTE, item(a.analisar(contexto(Regime.REGIME_REGULAR,
                nota("4.03", VITORIA, VITORIA, VITORIA, "6", "60.00", false, "1000.00"))), "Alíquota do ISS — limites").status());
        assertEquals(Status.DIVERGENTE, item(a.analisar(contexto(Regime.REGIME_REGULAR,
                nota("4.03", VITORIA, VITORIA, VITORIA, "1.5", "15.00", false, "1000.00"))), "Alíquota do ISS — limites").status());
        // Ressalva legal do subitem 7.02 vira ATENÇÃO
        assertEquals(Status.ATENCAO, item(a.analisar(contexto(Regime.REGIME_REGULAR,
                nota("7.02", VITORIA, VITORIA, VITORIA, "1.5", "15.00", true, "1000.00"))), "Alíquota do ISS — limites").status());
    }

    @Test
    void simplesNacionalNaoAplicaAliquotaMinima() {
        var itens = a.analisar(contexto(Regime.SIMPLES_NACIONAL, nota("4.03", VITORIA, VITORIA, VITORIA, "1.2", "12.00", false, "1000.00")));
        assertEquals("ISS-SIMPLES", item(itens, "Alíquota do ISS (Simples").regraId());
        assertTrue(itens.stream().noneMatch(i -> i.informacao().startsWith("Alíquota do ISS — limites")));
        assertEquals(Status.CORRETO, item(itens, "Valor do ISS").status());
    }

    @Test
    void valorDoIssDivergenteESemAliquota() {
        assertEquals(Status.DIVERGENTE, item(a.analisar(contexto(Regime.REGIME_REGULAR,
                nota("4.03", VITORIA, VITORIA, VITORIA, "5", "40.00", false, "1000.00"))), "Valor do ISS").status());
        var semAliq = a.analisar(contexto(Regime.REGIME_REGULAR, nota("4.03", VITORIA, VITORIA, VITORIA, null, "40.00", false, "1000.00")));
        assertEquals(Status.INFORMACAO_INSUFICIENTE, item(semAliq, "Valor do ISS").status());
    }

    @Test
    void baseDiferenteDoBrutoEAtencao() {
        assertEquals(Status.ATENCAO, item(a.analisar(contexto(Regime.REGIME_REGULAR,
                nota("4.03", VITORIA, VITORIA, VITORIA, "5", "40.00", false, "800.00"))), "Base de cálculo").status());
    }

    @Test
    void transicaoAPartirDe2029() {
        var n = new Nota("1", LocalDate.of(2026, 12, 1), LocalDate.of(2029, 2, 1), VITORIA, "ES", VITORIA, "ES", VITORIA,
                "4.03", null, v("1000.00"), null, null, v("1000.00"), v("50.00"), false, v("5"), null, null, null, null,
                null, null, null);
        var itens = a.analisar(contexto(Regime.REGIME_REGULAR, n));
        assertEquals(Status.ATENCAO, item(itens, "Transição ISS").status());
        var n33 = new Nota("1", LocalDate.of(2026, 12, 1), LocalDate.of(2033, 2, 1), VITORIA, "ES", VITORIA, "ES", VITORIA,
                "4.03", null, v("1000.00"), null, null, v("1000.00"), BigDecimal.ZERO, false, null, null, null, null, null,
                null, null, null);
        var itens33 = a.analisar(contexto(Regime.REGIME_REGULAR, n33));
        assertEquals(1, itens33.size());
        assertEquals(Status.NAO_APLICAVEL, itens33.get(0).status());
    }
}
