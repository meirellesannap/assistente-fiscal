package br.assistentefiscal.basenormativa;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Regra tributária usada na conferência, com fonte, vigência, versão e status de validação.
 *
 * @param origem          OFICIAL_MOTOR (vem dos motores/base da Receita) ou CADASTRO_EQUIPE
 * @param statusValidacao OFICIAL, PENDENTE_VALIDACAO, EM_ANALISE, VALIDADA ou REPROVADA
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record Regra(String id, String tributo, String titulo, String descricao, List<Fundamentacao> fundamentacao,
        String vigenciaInicio, String vigenciaFim, String origem, String statusValidacao, String observacao,
        BigDecimal aliquota, Map<String, BigDecimal> aliquotas, BigDecimal limite, String versao, String dataCadastro,
        String responsavelAprovacao, String dataAprovacao, List<HistoricoRegra> historico) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Fundamentacao(String norma, String dispositivo, String link) {
    }

    public record HistoricoRegra(String data, String versao, String statusValidacao, String responsavel, String observacao) {
    }

    public boolean validada() {
        return "OFICIAL".equals(statusValidacao) || "VALIDADA".equals(statusValidacao);
    }

    public String vigenciaTexto() {
        if (vigenciaInicio == null) {
            return "Não informada";
        }
        return "A partir de " + Datas.br(vigenciaInicio) + (vigenciaFim != null ? " até " + Datas.br(vigenciaFim) : "");
    }

    Regra comCadastro(String data) {
        return new Regra(id, tributo, titulo, descricao, fundamentacao, vigenciaInicio, vigenciaFim, origem,
                statusValidacao, observacao, aliquota, aliquotas, limite, versao, data, responsavelAprovacao,
                dataAprovacao, historico);
    }

    Regra comEstado(String status, String responsavel, String dataAprovacao, String versao, List<HistoricoRegra> historico) {
        return new Regra(id, tributo, titulo, descricao, fundamentacao, vigenciaInicio, vigenciaFim, origem, status,
                observacao, aliquota, aliquotas, limite, versao, dataCadastro, responsavel, dataAprovacao, historico);
    }
}
