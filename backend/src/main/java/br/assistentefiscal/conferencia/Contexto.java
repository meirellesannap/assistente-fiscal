package br.assistentefiscal.conferencia;

import java.math.BigDecimal;
import java.time.LocalDate;

import br.assistentefiscal.cnpj.CnpjService;
import br.assistentefiscal.conferencia.ConferenciaRequest.Regime;

/**
 * Informações consolidadas da conferência, compartilhadas entre os analisadores. Existe apenas durante o
 * processamento de uma requisição.
 *
 * @param regime       regime do fornecedor usado na análise
 * @param origemRegime CONSULTA (fonte cadastral), MANUAL (informado pelo analista, não confirmado) ou DESCONHECIDO
 */
public record Contexto(ConferenciaRequest req, LocalDate data, Regime regime, String origemRegime,
        CnpjService.ResultadoConsulta cadastro, boolean tomadorPessoaJuridica) {

    public ConferenciaRequest.Nota nota() {
        return req.nota();
    }

    public boolean simplesOuMei() {
        return regime == Regime.SIMPLES_NACIONAL || regime == Regime.MEI;
    }

    public boolean regimeConhecido() {
        return regime != null && regime != Regime.NAO_INFORMADO;
    }

    public ConferenciaRequest.Retencoes retencoes() {
        return req.retencoes() != null ? req.retencoes() : new ConferenciaRequest.Retencoes(null, null, null, null);
    }

    public ConferenciaRequest.Reforma reforma() {
        return req.reforma() != null ? req.reforma()
                : new ConferenciaRequest.Reforma(null, null, null, null, null, null, null, null, null, null, null);
    }

    /** Base usada para as retenções federais: valor bruto dos serviços. */
    public BigDecimal baseRetencoes() {
        return nota().valorBruto();
    }

    public String descricaoRegime() {
        String r = switch (regime == null ? Regime.NAO_INFORMADO : regime) {
            case SIMPLES_NACIONAL -> "Optante pelo Simples Nacional";
            case MEI -> "MEI (optante pelo SIMEI)";
            case REGIME_REGULAR -> "Não optante pelo Simples Nacional (regime regular)";
            case NAO_INFORMADO -> "Regime não identificado";
        };
        return switch (origemRegime) {
            case "CONSULTA" -> r + " — conforme fonte cadastral";
            case "MANUAL" -> r + " — informado pelo analista, não confirmado em fonte cadastral";
            default -> r;
        };
    }
}
