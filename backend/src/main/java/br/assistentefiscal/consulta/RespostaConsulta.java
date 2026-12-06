package br.assistentefiscal.consulta;

import java.util.List;

import br.assistentefiscal.comum.Fonte;

/**
 * Resposta de consulta, sempre identificando o tipo de informação.
 *
 * @param tipoInformacao CADASTRAL (dados de cadastro), NORMATIVA (tabelas e regras oficiais) ou CONCLUSAO (resultado
 *                       de análise ou cálculo)
 */
public record RespostaConsulta(String tipoInformacao, Object dados, List<Fonte> fontes, String dataReferencia,
        List<String> avisos) {

    public static RespostaConsulta normativa(Object dados, Fonte fonte, String data, List<String> avisos) {
        return new RespostaConsulta("NORMATIVA", dados, List.of(fonte), data, avisos == null ? List.of() : avisos);
    }
}
