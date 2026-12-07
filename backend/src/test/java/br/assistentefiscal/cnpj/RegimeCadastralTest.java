package br.assistentefiscal.cnpj;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class RegimeCadastralTest {

    private static List<DadosCadastrais.RegimeAno> declarado(int ano, String forma) {
        return List.of(new DadosCadastrais.RegimeAno(ano, forma));
    }

    @Test
    void opcaoRegistradaNaFonteTemPrioridade() {
        assertEquals("MEI", RegimeCadastral.apurar(true, true, List.of(), 2026).regime());
        assertEquals("SIMPLES_NACIONAL", RegimeCadastral.apurar(true, false, declarado(2024, "LUCRO REAL"), 2026).regime());
        assertEquals("REGIME_REGULAR", RegimeCadastral.apurar(false, null, List.of(), 2026).regime());
    }

    @Test
    void semOpcaoNaFonteUsaRegimeDeclaradoRecente() {
        var a = RegimeCadastral.apurar(null, null, declarado(2024, "LUCRO REAL"), 2026);
        assertEquals("REGIME_REGULAR", a.regime());
        assertTrue(a.base().contains("lucro real declarado à Receita em 2024"));
        assertEquals("REGIME_REGULAR", RegimeCadastral.apurar(null, null, declarado(2023, "IMUNE DO IRPJ"), 2026).regime());
    }

    @Test
    void naoPresumeComDeclaracaoAntigaOuSemDados() {
        assertNull(RegimeCadastral.apurar(null, null, declarado(2019, "LUCRO PRESUMIDO"), 2026));
        assertNull(RegimeCadastral.apurar(null, null, List.of(), 2026));
        assertNull(RegimeCadastral.apurar(null, null, null, 2026));
    }
}
