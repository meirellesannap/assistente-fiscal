package br.assistentefiscal.cnpj;

import java.math.BigDecimal;
import java.util.List;

import br.assistentefiscal.comum.Fonte;

/**
 * Dados cadastrais de um CNPJ, exatamente como devolvidos pela fonte consultada. Campos ausentes na fonte ficam
 * nulos: nada é presumido.
 *
 * @param opcaoSimples true/false conforme a fonte; null quando a fonte não informa
 * @param regimesTributarios forma de tributação declarada por ano (Lucro Real, Presumido, Arbitrado, Imune/Isenta),
 *        publicada pela Receita com defasagem; não indica, sozinha, o regime atual
 */
public record DadosCadastrais(String cnpj, String razaoSocial, String nomeFantasia, String situacaoCadastral,
        String dataSituacaoCadastral, Cnae cnaePrincipal, List<Cnae> cnaesSecundarios, String naturezaJuridica,
        String porte, String municipio, String uf, Integer codigoMunicipioIbge, Boolean opcaoSimples,
        String dataOpcaoSimples, String dataExclusaoSimples, Boolean opcaoMei, Fonte fonte, String aviso,
        String dataInicioAtividade, String matrizFilial, String motivoSituacaoCadastral, String situacaoEspecial,
        String dataSituacaoEspecial, BigDecimal capitalSocial, String endereco, String cep, String dataOpcaoMei,
        String dataExclusaoMei, List<RegimeAno> regimesTributarios, List<Socio> socios) {

    public record Cnae(String codigo, String descricao) {
    }

    public record RegimeAno(Integer ano, String formaTributacao) {
    }

    public record Socio(String nome, String qualificacao, String dataEntrada) {
    }
}
