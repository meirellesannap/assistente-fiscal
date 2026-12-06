package br.assistentefiscal.conferencia;

import static br.assistentefiscal.conferencia.Cenarios.contexto;
import static br.assistentefiscal.conferencia.Cenarios.nota;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import br.assistentefiscal.conferencia.ConferenciaRequest.NaturezaIrrf;
import br.assistentefiscal.conferencia.ConferenciaRequest.Regime;
import br.assistentefiscal.conferencia.ConferenciaRequest.Resposta;

class AnaliseRetencoesFederaisTest {

    static final LocalDate D2026 = LocalDate.of(2026, 11, 10);
    static final LocalDate D2027 = LocalDate.of(2027, 3, 10);

    @TempDir
    Path dir;
    AnaliseRetencoesFederais a;

    @BeforeEach
    void iniciar() throws Exception {
        a = new AnaliseRetencoesFederais(Cenarios.regras(dir));
    }

    private static Status unico(List<ItemConferencia> itens) {
        assertEquals(1, itens.size());
        return itens.get(0).status();
    }

    // ---------- IRRF ----------

    @Test
    void irrfServicoProfissionalCorreto() {
        var itens = a.irrf(contexto(Regime.REGIME_REGULAR, nota(D2026, "15.00", null, null, null)));
        assertEquals(Status.CORRETO, unico(itens));
        assertEquals("IRRF-PROFISSIONAL", itens.get(0).regraId());
        assertTrue(itens.get(0).fundamentacao().get(0).dispositivo().contains("714"));
        assertEquals("PENDENTE_VALIDACAO", itens.get(0).statusValidacaoRegra());
    }

    @Test
    void irrfValorDivergente() {
        var itens = a.irrf(contexto(Regime.REGIME_REGULAR, nota(D2026, "10.00", null, null, null)));
        assertEquals(Status.DIVERGENTE, unico(itens));
        assertTrue(itens.get(0).divergencia().contains("R$ 5,00"));
    }

    @Test
    void irrfLimpezaUmPorCento() {
        var n = new ConferenciaRequest.Nota("1", D2026, null, 3205309, "ES", 3205309, "ES", 3205309, "7.10", null,
                Cenarios.v("2000.00"), null, null, null, null, null, null, Cenarios.v("20.00"), null, null, null, null, null, null);
        var ctx = contexto(Regime.REGIME_REGULAR, n, NaturezaIrrf.LIMPEZA_MAO_DE_OBRA, Resposta.NAO, null, true);
        assertEquals(Status.CORRETO, unico(a.irrf(ctx)));
        // 1% de R$ 1.000,00 = R$ 10,00: valor igual ou inferior a R$ 10,00 tem retenção dispensada (Lei 9.430, art. 67)
        var ctxDispensa = contexto(Regime.REGIME_REGULAR, nota(D2026, "10.00", null, null, null),
                NaturezaIrrf.LIMPEZA_MAO_DE_OBRA, Resposta.NAO, null, true);
        assertEquals(Status.ATENCAO, unico(a.irrf(ctxDispensa)));
    }

    @Test
    void irrfDeOptanteDoSimplesEDivergente() {
        var itens = a.irrf(contexto(Regime.SIMPLES_NACIONAL, nota(D2026, "15.00", null, null, null)));
        assertEquals(Status.DIVERGENTE, unico(itens));
        assertEquals("IRRF-SIMPLES", itens.get(0).regraId());
        assertEquals(Status.CORRETO, unico(a.irrf(contexto(Regime.MEI, nota(D2026, null, null, null, null)))));
    }

    @Test
    void irrfSemNaturezaOuSemRegimeEInformacaoInsuficiente() {
        var semNatureza = contexto(Regime.REGIME_REGULAR, nota(D2026, "15.00", null, null, null), NaturezaIrrf.NAO_SEI,
                Resposta.SIM, null, true);
        var itens = a.irrf(semNatureza);
        assertEquals(Status.INFORMACAO_INSUFICIENTE, unico(itens));
        assertTrue(itens.get(0).informacoesFaltantes().get(0).contains("Natureza"));
        assertEquals(Status.INFORMACAO_INSUFICIENTE, unico(a.irrf(contexto(Regime.NAO_INFORMADO, nota(D2026, "15.00", null, null, null)))));
    }

    @Test
    void irrfDispensadoAbaixoDeDezReais() {
        var n = new ConferenciaRequest.Nota("1", D2026, null, 3205309, "ES", 3205309, "ES", 3205309, "4.03", null,
                Cenarios.v("500.00"), null, null, null, null, null, null, null, null, null, null, null, null, null);
        var itens = a.irrf(contexto(Regime.REGIME_REGULAR, n)); // 1,5% de 500 = 7,50
        assertEquals(Status.CORRETO, unico(itens));
        assertTrue(itens.get(0).tratamentoEsperado().contains("dispensa"));
    }

    @Test
    void irrfTomadorPessoaFisicaNaoAplicavel() {
        var ctx = contexto(Regime.REGIME_REGULAR, nota(D2026, null, null, null, null), NaturezaIrrf.PROFISSIONAL,
                Resposta.SIM, null, false);
        assertEquals(Status.NAO_APLICAVEL, unico(a.irrf(ctx)));
    }

    // ---------- CSRF ----------

    @Test
    void csrfRegimeRegular2026Correta() {
        var itens = a.csrf(contexto(Regime.REGIME_REGULAR, nota(D2026, null, "6.50", "30.00", "10.00")));
        assertEquals(3, itens.size());
        itens.forEach(i -> assertEquals(Status.CORRETO, i.status(), i.informacao()));
    }

    @Test
    void csrfComponenteDivergente() {
        var itens = a.csrf(contexto(Regime.REGIME_REGULAR, nota(D2026, null, "6.50", "20.00", "10.00")));
        assertEquals(Status.DIVERGENTE, itens.get(1).status());
    }

    @Test
    void csrfDeOptanteDoSimplesEDivergente() {
        var itens = a.csrf(contexto(Regime.SIMPLES_NACIONAL, nota(D2026, null, "6.50", "30.00", "10.00")));
        itens.forEach(i -> {
            assertEquals(Status.DIVERGENTE, i.status());
            assertEquals("CSRF-SIMPLES", i.regraId());
        });
    }

    @Test
    void pisCofinsAposExtincaoEm2027() {
        var itens = a.csrf(contexto(Regime.REGIME_REGULAR, nota(D2027, null, "6.50", "30.00", "10.00")));
        assertEquals(3, itens.size());
        assertEquals(Status.DIVERGENTE, itens.get(0).status(), "PIS em 2027");
        assertEquals("PIS-COFINS-EXTINCAO", itens.get(0).regraId());
        assertEquals(Status.DIVERGENTE, itens.get(1).status(), "COFINS em 2027");
        // CSLL sozinha: 1% de 1.000 = 10,00 → dentro da dispensa
        assertEquals(Status.ATENCAO, itens.get(2).status());
    }

    @Test
    void csrfServicoNaoListado() {
        var ctx = contexto(Regime.REGIME_REGULAR, nota(D2026, null, null, null, null), NaturezaIrrf.NAO_SUJEITO,
                Resposta.NAO, null, true);
        a.csrf(ctx).forEach(i -> assertEquals(Status.CORRETO, i.status()));
    }

    // ---------- INSS ----------

    @Test
    void inssSomenteQuandoHaInformacao() {
        assertTrue(a.inss(contexto(Regime.REGIME_REGULAR, nota(D2026, null, null, null, null))).isEmpty());
        var n = new ConferenciaRequest.Nota("1", D2026, null, 3205309, "ES", 3205309, "ES", 3205309, "17.05", null,
                Cenarios.v("1000.00"), null, null, null, null, null, null, null, null, null, null, Cenarios.v("110.00"), null, null);
        var ctx = contexto(Regime.REGIME_REGULAR, n, NaturezaIrrf.LIMPEZA_MAO_DE_OBRA, Resposta.SIM, Resposta.SIM, true);
        assertEquals(Status.CORRETO, unico(a.inss(ctx)));
        var ctxMenor = contexto(Regime.REGIME_REGULAR, new ConferenciaRequest.Nota("1", D2026, null, null, null, null, null, null,
                "17.05", null, Cenarios.v("1000.00"), null, null, null, null, null, null, null, null, null, null,
                Cenarios.v("80.00"), null, null), NaturezaIrrf.LIMPEZA_MAO_DE_OBRA, Resposta.SIM, Resposta.SIM, true);
        assertEquals(Status.ATENCAO, unico(a.inss(ctxMenor)), "valor menor pode decorrer de deduções admitidas");
    }
}
