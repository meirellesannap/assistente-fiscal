package br.assistentefiscal.conferencia;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import br.assistentefiscal.basenormativa.Regra.Fundamentacao;
import br.assistentefiscal.cnpj.CnpjService;
import br.assistentefiscal.cnpj.DadosCadastrais;
import br.assistentefiscal.conferencia.ConferenciaRequest.Regime;

/** Identificação do fornecedor: validade do CNPJ, situação cadastral, regime e município. */
@Component
public class AnaliseFornecedor {

    static final String GRUPO = "Fornecedor";

    public List<ItemConferencia> analisar(Contexto ctx) {
        var itens = new ArrayList<ItemConferencia>();
        var cad = ctx.cadastro();
        String informado = ctx.req().fornecedor().cnpj();

        if (cad.situacao() == CnpjService.Situacao.CNPJ_INVALIDO) {
            itens.add(ItemConferencia.de(GRUPO, "CNPJ do fornecedor").apresentado(informado)
                    .esperado("CNPJ com 14 caracteres e dígitos verificadores válidos").status(Status.DIVERGENTE)
                    .divergencia("Os dígitos verificadores não conferem: o CNPJ informado não é válido.")
                    .regraTexto("Validação do CNPJ (módulo 11, inclusive CNPJ alfanumérico).")
                    .porque("Toda nota fiscal deve identificar o prestador por um CNPJ válido.")
                    .confrontada("CNPJ informado na nota").build());
            return itens;
        }
        itens.add(ItemConferencia.de(GRUPO, "CNPJ do fornecedor").apresentado(cad.cnpjFormatado())
                .esperado("CNPJ válido").status(Status.CORRETO)
                .regraTexto("Validação do CNPJ (módulo 11, inclusive CNPJ alfanumérico).")
                .porque("Toda nota fiscal deve identificar o prestador por um CNPJ válido.")
                .confrontada("Dígitos verificadores do CNPJ informado").build());

        DadosCadastrais d = cad.dados();
        if (d == null) {
            var b = ItemConferencia.de(GRUPO, "Situação cadastral").apresentado("Não consultada")
                    .esperado("Situação cadastral ATIVA").status(Status.INFORMACAO_INSUFICIENTE)
                    .divergencia(cad.mensagem())
                    .porque("A situação cadastral indica se o fornecedor pode emitir documentos fiscais regularmente.")
                    .confrontada("Cadastro do CNPJ").faltando("Consulta cadastral do CNPJ (fonte indisponível ou desabilitada)");
            itens.add(b.build());
        } else {
            String sit = d.situacaoCadastral() == null ? "Não informada pela fonte" : d.situacaoCadastral();
            boolean ativa = "ATIVA".equalsIgnoreCase(sit);
            itens.add(ItemConferencia.de(GRUPO, "Situação cadastral").apresentado(sit)
                    .esperado("ATIVA").status(d.situacaoCadastral() == null ? Status.INFORMACAO_INSUFICIENTE
                            : ativa ? Status.CORRETO : Status.ATENCAO)
                    .divergencia(ativa ? null : "O fornecedor não consta como ATIVO na fonte cadastral. Verifique a "
                            + "regularidade antes de aceitar o documento.")
                    .porque("A situação cadastral indica se o fornecedor pode emitir documentos fiscais regularmente.")
                    .confrontada("Situação cadastral na fonte consultada").fonte(d.fonte()).build());

            if (d.codigoMunicipioIbge() != null && ctx.nota().municipioPrestador() != null
                    && !d.codigoMunicipioIbge().equals(ctx.nota().municipioPrestador())) {
                itens.add(ItemConferencia.de(GRUPO, "Município do prestador").apresentado(
                        String.valueOf(ctx.nota().municipioPrestador()))
                        .esperado(d.municipio() + "/" + d.uf() + " (código IBGE " + d.codigoMunicipioIbge() + "), conforme cadastro")
                        .status(Status.ATENCAO)
                        .divergencia("O município do prestador informado é diferente do endereço cadastral deste CNPJ.")
                        .porque("Cada estabelecimento (matriz ou filial) tem CNPJ e endereço próprios; o município do "
                                + "prestador influencia o local de incidência do ISS.")
                        .confrontada("Município do prestador × endereço do CNPJ").fonte(d.fonte()).build());
            }
        }

        itens.add(analisarRegime(ctx, d));
        return itens;
    }

    private ItemConferencia analisarRegime(Contexto ctx, DadosCadastrais d) {
        Regime declarado = ctx.req().fornecedor().regime();
        var b = ItemConferencia.de(GRUPO, "Regime tributário do fornecedor")
                .porque("O regime define se há retenções federais, como o ISS é tratado e qual motor oficial calcula a "
                        + "CBS e o IBS.")
                .confrontada("Regime informado × opção pelo Simples Nacional na fonte cadastral")
                .fundamentacao(new Fundamentacao("LC 123/2006", "Simples Nacional",
                        "https://www.planalto.gov.br/ccivil_03/leis/lcp/lcp123.htm"));
        if (d != null && d.opcaoSimples() != null) {
            Regime fonte = Boolean.TRUE.equals(d.opcaoMei()) ? Regime.MEI
                    : d.opcaoSimples() ? Regime.SIMPLES_NACIONAL : Regime.REGIME_REGULAR;
            b.fonte(d.fonte()).esperado(ctx.descricaoRegime());
            boolean conflito = declarado != null && declarado != Regime.NAO_INFORMADO && !compativel(declarado, fonte);
            if (conflito) {
                return b.apresentado(rotulo(declarado) + " (informado)").status(Status.DIVERGENTE)
                        .divergencia("O regime informado difere da opção registrada na fonte cadastral. A análise usou o "
                                + "regime da fonte; confirme a situação no Portal do Simples Nacional.")
                        .build();
            }
            return b.apresentado(declarado == null || declarado == Regime.NAO_INFORMADO ? "Não informado" : rotulo(declarado))
                    .status(Status.CORRETO).build();
        }
        if (declarado != null && declarado != Regime.NAO_INFORMADO) {
            return b.apresentado(rotulo(declarado)).esperado(ctx.descricaoRegime()).status(Status.ATENCAO)
                    .divergencia("Regime não confirmado em fonte cadastral: a análise usa o regime informado pelo analista.")
                    .build();
        }
        return b.apresentado("Não informado").esperado("Regime confirmado do fornecedor")
                .status(Status.INFORMACAO_INSUFICIENTE)
                .divergencia("Sem o regime não é possível concluir sobre retenções federais nem escolher o motor de cálculo.")
                .faltando("Regime tributário do fornecedor (Simples Nacional, MEI ou regime regular)").build();
    }

    static boolean compativel(Regime declarado, Regime fonte) {
        if (declarado == fonte) {
            return true;
        }
        // MEI é optante do Simples: aceita "Simples" quando a fonte diz MEI.
        return declarado == Regime.SIMPLES_NACIONAL && fonte == Regime.MEI;
    }

    static String rotulo(Regime r) {
        return switch (r) {
            case SIMPLES_NACIONAL -> "Simples Nacional";
            case MEI -> "MEI";
            case REGIME_REGULAR -> "Regime regular (não optante)";
            case NAO_INFORMADO -> "Não informado";
        };
    }
}
