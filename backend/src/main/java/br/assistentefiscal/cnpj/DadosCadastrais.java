package br.assistentefiscal.cnpj;

import java.util.List;

import br.assistentefiscal.comum.Fonte;

/**
 * Dados cadastrais de um CNPJ, exatamente como devolvidos pela fonte consultada. Campos ausentes na fonte ficam
 * nulos: nada é presumido.
 *
 * @param opcaoSimples true/false conforme a fonte; null quando a fonte não informa
 * @param regimesTributarios forma de tributação declarada por ano (Lucro Real, Presumido, Arbitrado, Imune/Isenta),
 *        publicada pela Receita com defasagem; não indica, sozinha, o regime atual
 * @param regimeApurado MEI, SIMPLES_NACIONAL ou REGIME_REGULAR, apurado por {@link RegimeCadastral}; null quando a
 *        fonte não permite concluir
 * @param baseRegimeApurado em que informação da fonte o regime apurado se baseia
 */
public record DadosCadastrais(String cnpj, String razaoSocial, String nomeFantasia, String situacaoCadastral,
        String dataSituacaoCadastral, Cnae cnaePrincipal, List<Cnae> cnaesSecundarios, String naturezaJuridica,
        String porte, String municipio, String uf, Integer codigoMunicipioIbge, Boolean opcaoSimples,
        String dataOpcaoSimples, String dataExclusaoSimples, Boolean opcaoMei, Fonte fonte, String aviso,
        String dataInicioAtividade, String matrizFilial, String motivoSituacaoCadastral, String situacaoEspecial,
        String dataSituacaoEspecial, String dataOpcaoMei, String dataExclusaoMei, List<RegimeAno> regimesTributarios,
        String regimeApurado, String baseRegimeApurado) {

    public record Cnae(String codigo, String descricao) {
    }

    public record RegimeAno(Integer ano, String formaTributacao) {
    }
}
