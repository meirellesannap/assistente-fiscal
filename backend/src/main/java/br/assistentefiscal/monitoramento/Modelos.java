package br.assistentefiscal.monitoramento;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Modelos do monitoramento de publicações oficiais. */
public final class Modelos {

    private Modelos() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record FonteMonitorada(String id, String nome, String tipo, String url, String linkPublico,
            List<String> tributos, String assunto) {

        public String link() {
            return linkPublico != null ? linkPublico : url;
        }
    }

    /** Estado técnico de uma fonte (sem dados de usuários). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EstadoFonte(String fonteId, String ultimaVerificacao, String ultimaVerificacaoComSucesso,
            String ultimoHash, String situacao, String mensagem, String referencia) {
    }

    /**
     * Publicação/alteração detectada, com a etapa de revisão.
     *
     * @param status DETECTADA → EM_ANALISE → VALIDADA → PUBLICADA (ou DESCARTADA)
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Publicacao(String id, String fonteId, String fonteNome, String link, String detectadaEm,
            String referenciaAnterior, String referenciaNova, int linhasIncluidas, int linhasRemovidas,
            List<String> trechosIncluidos, List<String> trechosRemovidos, List<String> tributosPotenciais,
            List<String> datasCitadas, String resumo, String status, List<Evento> historico) {
    }

    public record Evento(String data, String status, String responsavel, String observacao) {
    }

    public record Estado(List<EstadoFonte> fontes, List<Publicacao> publicacoes) {
    }
}
