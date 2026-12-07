package br.assistentefiscal.conferencia;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import br.assistentefiscal.basenormativa.CatalogoRegras;
import br.assistentefiscal.cnpj.CnpjService;
import br.assistentefiscal.conferencia.ConferenciaRequest.NaturezaIrrf;
import br.assistentefiscal.conferencia.ConferenciaRequest.Regime;
import br.assistentefiscal.conferencia.ConferenciaRequest.Resposta;
import br.assistentefiscal.config.AppProperties;
import tools.jackson.databind.json.JsonMapper;

/** Montagem de cenários fictícios para os testes da conferência (nenhum dado real). */
final class Cenarios {

    static final String CNPJ_FICTICIO = "11222333000181";

    private Cenarios() {
    }

    static CatalogoRegras regras(Path dir) throws Exception {
        var props = new AppProperties(null, null, null, new AppProperties.Monitoramento(false, dir.toString(), "-", 5));
        return new CatalogoRegras(JsonMapper.builder().build(), props);
    }

    static BigDecimal v(String s) {
        return s == null ? null : new BigDecimal(s);
    }

    /** Nota de R$ 1.000,00 de serviço 4.03, em Vitória/ES, com retenções informadas. */
    static ConferenciaRequest.Nota nota(LocalDate data, String irrf, String pis, String cofins, String csll) {
        return new ConferenciaRequest.Nota("1", data, null, 3205309, "ES", 3205309, "ES", 3205309, "4.03", "Consulta",
                v("1000.00"), null, null, v("1000.00"), v("50.00"), false, v("5"), v(irrf), v(pis), v(cofins), v(csll),
                null, null, null);
    }

    static Contexto contexto(Regime regime, ConferenciaRequest.Nota nota, NaturezaIrrf irrf, Resposta csrf,
            Resposta cessao, boolean tomadorPj) {
        var req = new ConferenciaRequest(new ConferenciaRequest.Fornecedor(CNPJ_FICTICIO, null, regime, false), nota,
                new ConferenciaRequest.Tomador(tomadorPj, null),
                new ConferenciaRequest.Retencoes(irrf, csrf, cessao, null), null);
        var cad = new CnpjService.ResultadoConsulta(CNPJ_FICTICIO, "11.222.333/0001-81",
                CnpjService.Situacao.CONSULTA_DESABILITADA, "", null, OffsetDateTime.now(), null);
        return new Contexto(req, nota.dataReferencia(), regime, regime == Regime.NAO_INFORMADO ? "DESCONHECIDO" : "MANUAL",
                cad, tomadorPj);
    }

    /** Contexto em que só a natureza do rendimento (EFD-Reinf) foi informada. */
    static Contexto contextoNatureza(Regime regime, ConferenciaRequest.Nota nota, String naturezaRendimento) {
        var req = new ConferenciaRequest(new ConferenciaRequest.Fornecedor(CNPJ_FICTICIO, null, regime, false), nota,
                new ConferenciaRequest.Tomador(true, null),
                new ConferenciaRequest.Retencoes(null, null, null, null, naturezaRendimento), null);
        var cad = new CnpjService.ResultadoConsulta(CNPJ_FICTICIO, "11.222.333/0001-81",
                CnpjService.Situacao.CONSULTA_DESABILITADA, "", null, OffsetDateTime.now(), null);
        return new Contexto(req, nota.dataReferencia(), regime, "MANUAL", cad, true);
    }

    static Contexto contexto(Regime regime, ConferenciaRequest.Nota nota) {
        return contexto(regime, nota, NaturezaIrrf.PROFISSIONAL, Resposta.SIM, null, true);
    }
}
