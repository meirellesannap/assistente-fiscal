package br.assistentefiscal.conferencia;

import static br.assistentefiscal.conferencia.Cenarios.contextoNatureza;
import static br.assistentefiscal.conferencia.Cenarios.nota;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import br.assistentefiscal.basenormativa.CatalogoNaturezasRendimento;
import br.assistentefiscal.conferencia.ConferenciaRequest.Regime;
import tools.jackson.databind.json.JsonMapper;

/** Natureza do rendimento da EFD-Reinf define sozinha a sujeição ao IRRF e à CSRF (dados fictícios). */
class NaturezaRendimentoTest {

    static final LocalDate D2026 = LocalDate.of(2026, 11, 10);

    @TempDir
    Path dir;
    CatalogoNaturezasRendimento catalogo;
    AnaliseRetencoesFederais a;

    @BeforeEach
    void iniciar() throws Exception {
        catalogo = new CatalogoNaturezasRendimento(JsonMapper.builder().build());
        a = new AnaliseRetencoesFederais(Cenarios.regras(dir), catalogo);
    }

    @Test
    void tabelaOficialCarregada() {
        assertEquals(53, catalogo.listar().size());
        var contabilidade = catalogo.buscar("15015").orElseThrow();
        assertEquals("Remuneração de serviços de contabilidade", contabilidade.descricao());
        assertTrue(contabilidade.retem("IR") && contabilidade.retem("CSLL") && contabilidade.retem("PIS/Pasep"));
        assertEquals("PROFISSIONAL", contabilidade.categoriaIrrf());
        assertFalse(catalogo.buscar("15001").orElseThrow().retem("CSLL"), "cooperativa de trabalho: só IR na Tabela 01");
        assertEquals("15015", catalogo.sugestoes("17.19").get(0).codigo());
        assertTrue(catalogo.sugestoes("4.03").isEmpty(), "hospital não tem natureza sugerida automaticamente");
        assertTrue(catalogo.observacaoServico("4.03").isPresent());
    }

    @Test
    void naturezaProfissionalDefineIrrfECsrf() {
        var ctx = contextoNatureza(Regime.REGIME_REGULAR, nota(D2026, "15.00", "6.50", "30.00", "10.00"), "15015");
        var irrf = a.irrf(ctx).get(0);
        assertEquals(Status.CORRETO, irrf.status());
        assertEquals("IRRF-PROFISSIONAL", irrf.regraId());
        assertTrue(irrf.explicacao().porQueSeAplica().contains("15015"));
        assertTrue(a.csrf(ctx).stream().allMatch(i -> i.status() == Status.CORRETO));
    }

    @Test
    void naturezaLimpezaUsaUmPorCento() {
        var ctx = contextoNatureza(Regime.REGIME_REGULAR, nota(D2026, "15.00", null, null, null), "15043");
        var irrf = a.irrf(ctx).get(0);
        assertEquals("IRRF-LIMPEZA-MAO-DE-OBRA", irrf.regraId());
        // 1% de R$ 1.000,00 = R$ 10,00: dentro do limite de dispensa, por isso ATENÇÃO (e não a conta de 1,5%)
        assertEquals(Status.ATENCAO, irrf.status());
    }

    @Test
    void naturezaSemCsrfNaoExigeRetencaoDeContribuicoes() {
        var ctx = contextoNatureza(Regime.REGIME_REGULAR, nota(D2026, null, null, null, null), "15052");
        assertTrue(a.csrf(ctx).stream().allMatch(i -> i.status() == Status.CORRETO), "comissões: só IR na Tabela 01");
        assertEquals("IRRF-COMISSOES", a.irrf(ctx).get(0).regraId());
    }

    @Test
    void naturezaComIrSemAliquotaCadastradaPedeAtencao() {
        var ctx = contextoNatureza(Regime.REGIME_REGULAR, nota(D2026, "15.00", null, null, null), "15099");
        assertEquals(Status.ATENCAO, a.irrf(ctx).get(0).status());
    }
}
