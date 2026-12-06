package br.assistentefiscal.conferencia;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

import br.assistentefiscal.cnpj.CnpjService;

/**
 * Resultado da conferência. Separa informação cadastral (fornecedor), conclusões (itens e cálculo) e pendências. É
 * devolvido ao navegador e não fica guardado no servidor.
 */
public record ResultadoConferencia(Resumo resumo, String dataReferencia, String dataReferenciaOrigem,
        CnpjService.ResultadoConsulta cadastroFornecedor, String regimeConsiderado, List<ItemConferencia> itens,
        CalculoReforma calculoReforma, List<String> informacoesFaltantes, List<String> avisos,
        OffsetDateTime processadoEm, String avisoPrivacidade) {

    public record Resumo(int totalVerificacoes, Map<Status, Long> porStatus, String conclusao) {
    }
}
