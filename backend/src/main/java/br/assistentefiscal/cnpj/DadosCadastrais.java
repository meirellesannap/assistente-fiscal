package br.assistentefiscal.cnpj;

import java.util.List;

import br.assistentefiscal.comum.Fonte;

/**
 * Dados cadastrais de um CNPJ, exatamente como devolvidos pela fonte consultada. Campos ausentes na fonte ficam
 * nulos: nada é presumido.
 *
 * @param opcaoSimples true/false conforme a fonte; null quando a fonte não informa
 */
public record DadosCadastrais(String cnpj, String razaoSocial, String nomeFantasia, String situacaoCadastral,
        String dataSituacaoCadastral, Cnae cnaePrincipal, List<Cnae> cnaesSecundarios, String naturezaJuridica,
        String porte, String municipio, String uf, Integer codigoMunicipioIbge, Boolean opcaoSimples,
        String dataOpcaoSimples, String dataExclusaoSimples, Boolean opcaoMei, Fonte fonte, String aviso) {

    public record Cnae(String codigo, String descricao) {
    }
}
