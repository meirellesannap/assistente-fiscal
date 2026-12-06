package br.assistentefiscal.basenormativa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import br.assistentefiscal.comum.ErroNegocio;
import br.assistentefiscal.config.AppProperties;
import tools.jackson.databind.json.JsonMapper;

class CatalogoRegrasTest {

    @TempDir
    Path dir;

    private CatalogoRegras novo() throws Exception {
        var props = new AppProperties(null, null, null, new AppProperties.Monitoramento(false, dir.toString(), "-", 5));
        return new CatalogoRegras(JsonMapper.builder().build(), props);
    }

    @Test
    void todasAsRegrasTemFundamentacaoVigenciaEStatus() throws Exception {
        var c = novo();
        assertFalse(c.todas().isEmpty());
        for (var r : c.todas()) {
            assertNotNull(r.vigenciaInicio(), r.id());
            assertFalse(r.fundamentacao().isEmpty(), r.id());
            r.fundamentacao().forEach(f -> assertNotNull(f.norma(), r.id()));
            assertNotNull(r.statusValidacao(), r.id());
            assertEquals("1", r.versao());
            assertEquals(1, r.historico().size());
            if ("CADASTRO_EQUIPE".equals(r.origem())) {
                assertEquals("PENDENTE_VALIDACAO", r.statusValidacao(), "regras da equipe começam pendentes: " + r.id());
                assertFalse(r.validada());
            } else {
                assertEquals("OFICIAL", r.statusValidacao());
            }
        }
    }

    @Test
    void vigenciaDasRegras() throws Exception {
        var c = novo();
        assertFalse(c.vigente("PIS-COFINS-EXTINCAO", LocalDate.of(2026, 12, 31)));
        assertTrue(c.vigente("PIS-COFINS-EXTINCAO", LocalDate.of(2027, 1, 1)));
        assertFalse(c.vigente("ISS-TRANSICAO", LocalDate.of(2028, 12, 31)));
    }

    @Test
    void validacaoTecnicaComHistoricoEPersistencia() throws Exception {
        var c = novo();
        var r = c.registrarValidacao("IRRF-PROFISSIONAL", "VALIDADA", "Especialista Tributário", "Conferido com o RIR/2018");
        assertEquals("VALIDADA", r.statusValidacao());
        assertEquals("2", r.versao());
        assertEquals(2, r.historico().size());
        assertTrue(r.validada());
        // Recarrega do disco
        var c2 = novo();
        assertEquals("VALIDADA", c2.get("IRRF-PROFISSIONAL").statusValidacao());
        assertEquals("Especialista Tributário", c2.get("IRRF-PROFISSIONAL").responsavelAprovacao());
    }

    @Test
    void regrasOficiaisNaoPassamPelaValidacaoEStatusInvalidoERecusado() throws Exception {
        var c = novo();
        assertThrows(ErroNegocio.class, () -> c.registrarValidacao("RTC-CALCULO", "VALIDADA", "X", null));
        assertThrows(ErroNegocio.class, () -> c.registrarValidacao("ISS-LISTA", "QUALQUER", "X", null));
        assertThrows(ErroNegocio.class, () -> c.registrarValidacao("ISS-LISTA", "VALIDADA", "", null));
        assertThrows(ErroNegocio.class, () -> c.registrarValidacao("NAO-EXISTE", "VALIDADA", "X", null));
    }
}
