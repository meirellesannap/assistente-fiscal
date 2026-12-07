package br.assistentefiscal.conferencia;

import static br.assistentefiscal.conferencia.Valores.iguais;
import static br.assistentefiscal.conferencia.Valores.nz;
import static br.assistentefiscal.conferencia.Valores.pct;
import static br.assistentefiscal.conferencia.Valores.percentual;
import static br.assistentefiscal.conferencia.Valores.reais;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Component;

import br.assistentefiscal.basenormativa.CatalogoNaturezasRendimento;
import br.assistentefiscal.basenormativa.CatalogoNaturezasRendimento.Natureza;
import br.assistentefiscal.basenormativa.CatalogoRegras;
import br.assistentefiscal.basenormativa.Regra;
import br.assistentefiscal.conferencia.ConferenciaRequest.NaturezaIrrf;
import br.assistentefiscal.conferencia.ConferenciaRequest.Resposta;

/**
 * Retenções federais na fonte: IRRF, CSLL/COFINS/PIS (CSRF) e contribuição previdenciária. A sujeição depende da
 * natureza real do serviço, informada pelo analista — nunca presumida pela CNAE.
 */
@Component
public class AnaliseRetencoesFederais {

    static final LocalDate EXTINCAO_PIS_COFINS = LocalDate.of(2027, 1, 1);

    private final CatalogoRegras regras;
    private final CatalogoNaturezasRendimento naturezas;

    @org.springframework.beans.factory.annotation.Autowired
    public AnaliseRetencoesFederais(CatalogoRegras regras, CatalogoNaturezasRendimento naturezas) {
        this.regras = regras;
        this.naturezas = naturezas;
    }

    AnaliseRetencoesFederais(CatalogoRegras regras) {
        this(regras, null);
    }

    private Optional<Natureza> naturezaRendimento(Contexto ctx) {
        return naturezas == null ? Optional.empty() : naturezas.buscar(ctx.retencoes().naturezaRendimento());
    }

    /** Natureza para o IRRF: a informada; senão, a deduzida da natureza do rendimento (Tabela 01 da EFD-Reinf). */
    NaturezaIrrf naturezaIrrf(Contexto ctx) {
        var informada = ctx.retencoes().naturezaIrrf();
        if (informada != null) {
            return informada;
        }
        return naturezaRendimento(ctx).map(nat -> !nat.retem("IR") ? NaturezaIrrf.NAO_SUJEITO
                : nat.categoriaIrrf() == null ? NaturezaIrrf.NAO_SEI : NaturezaIrrf.valueOf(nat.categoriaIrrf())).orElse(null);
    }

    /** Sujeição à CSRF: a informada; senão, a da natureza do rendimento (retém CSLL na Tabela 01). */
    Resposta sujeitoCsrf(Contexto ctx) {
        var informada = ctx.retencoes().sujeitoCsrf();
        if (informada != null) {
            return informada;
        }
        return naturezaRendimento(ctx).map(nat -> nat.retem("CSLL") ? Resposta.SIM : Resposta.NAO).orElse(null);
    }

    private String textoNatureza(Contexto ctx) {
        return naturezaRendimento(ctx).map(nat -> " Natureza do rendimento " + nat.codigo() + " (EFD-Reinf): " + nat.descricao() + ".")
                .orElse("");
    }

    // ===================== IRRF =====================

    public List<ItemConferencia> irrf(Contexto ctx) {
        var n = ctx.nota();
        String grupo = "IRRF";
        NaturezaIrrf natureza = naturezaIrrf(ctx);
        var b = ItemConferencia.de(grupo, "IRRF retido").apresentado(reais(n.irrf()))
                .confrontada("IRRF informado na nota × natureza do serviço, regime do prestador e tomador");

        if (!ctx.tomadorPessoaJuridica()) {
            return List.of(b.esperado("Sem retenção (tomador não é pessoa jurídica)").status(Status.NAO_APLICAVEL)
                    .porque("As hipóteses de retenção analisadas se aplicam a pagamentos feitos por pessoa jurídica.").build());
        }
        if (natureza == null || natureza == NaturezaIrrf.NAO_SEI) {
            if (naturezaRendimento(ctx).isPresent()) {
                return List.of(b.esperado("Retenção de IRRF prevista na Tabela 01 da EFD-Reinf; alíquota não cadastrada na ferramenta")
                        .status(Status.ATENCAO).porque("A natureza informada prevê retenção de IR." + textoNatureza(ctx))
                        .divergencia("Confira a alíquota do IRRF aplicável a esta natureza na legislação.").build());
            }
            return List.of(b.esperado("Depende da natureza do serviço").status(Status.INFORMACAO_INSUFICIENTE)
                    .porque("A retenção do IRRF depende da natureza do serviço, não da CNAE do prestador.")
                    .faltando("Natureza do rendimento (EFD-Reinf) ou natureza do serviço para o IRRF")
                    .build());
        }
        if (natureza == NaturezaIrrf.NAO_SUJEITO) {
            b.esperado("Sem retenção de IRRF").porque(naturezaRendimento(ctx).isPresent() && ctx.retencoes().naturezaIrrf() == null
                    ? "A natureza do rendimento informada não prevê retenção de IR." + textoNatureza(ctx)
                    : "O analista indicou que o serviço não está entre as hipóteses de retenção.")
                    .regraTexto("Sem hipótese de retenção identificada para a natureza informada.");
            return List.of(nz(n.irrf()).signum() > 0
                    ? b.status(Status.ATENCAO).divergencia("Há IRRF retido sem hipótese de retenção indicada. Confirme a natureza do serviço.").build()
                    : b.status(Status.CORRETO).build());
        }
        if (!ctx.regimeConhecido()) {
            return List.of(b.esperado("Depende do regime do prestador").status(Status.INFORMACAO_INSUFICIENTE)
                    .porque("Pagamentos a optantes do Simples Nacional são dispensados de retenção do IRRF.")
                    .faltando("Regime tributário do fornecedor").build());
        }
        if (ctx.simplesOuMei()) {
            var r = regras.get("IRRF-SIMPLES");
            b.regra(r).esperado("Sem retenção (prestador optante do Simples Nacional)")
                    .porque("O prestador é " + ctx.descricaoRegime().toLowerCase() + ".");
            return List.of(nz(n.irrf()).signum() > 0
                    ? b.status(Status.DIVERGENTE).divergencia("Há IRRF retido, mas pagamentos a optantes do Simples Nacional são dispensados de retenção.").build()
                    : b.status(Status.CORRETO).build());
        }

        Regra r = switch (natureza) {
            case PROFISSIONAL -> regras.get("IRRF-PROFISSIONAL");
            case LIMPEZA_MAO_DE_OBRA -> regras.get("IRRF-LIMPEZA-MAO-DE-OBRA");
            case COMISSOES -> regras.get("IRRF-COMISSOES");
            default -> throw new IllegalStateException();
        };
        BigDecimal calculado = percentual(ctx.baseRetencoes(), r.aliquota());
        var dispensa = regras.get("IRRF-DISPENSA-VALOR");
        b.regra(r).porque("Pagamento de pessoa jurídica a pessoa jurídica não optante do Simples por serviço da natureza indicada."
                + textoNatureza(ctx));
        if (calculado.compareTo(dispensa.limite()) <= 0) {
            b.fundamentacao(dispensa.fundamentacao().get(0))
                    .esperado("Sem retenção: " + reais(calculado) + " é igual ou inferior ao limite de dispensa de " + reais(dispensa.limite()));
            return List.of(nz(n.irrf()).signum() > 0
                    ? b.status(Status.ATENCAO).divergencia("O valor calculado está dentro do limite de dispensa; verifique se a retenção era devida (pagamentos acumulados no mês podem alterar o resultado).").build()
                    : b.status(Status.CORRETO).build());
        }
        b.esperado(reais(calculado) + " (" + reais(ctx.baseRetencoes()) + " × " + pct(r.aliquota()) + ")");
        if (n.irrf() == null) {
            return List.of(b.status(Status.INFORMACAO_INSUFICIENTE).faltando("Valor do IRRF informado na nota").build());
        }
        if (iguais(n.irrf(), calculado)) {
            return List.of(b.status(Status.CORRETO).build());
        }
        return List.of(b.status(Status.DIVERGENTE)
                .divergencia("Diferença de " + reais(n.irrf().subtract(calculado).abs()) + " em relação ao IRRF esperado.").build());
    }

    // ===================== CSLL / COFINS / PIS =====================

    public List<ItemConferencia> csrf(Contexto ctx) {
        var n = ctx.nota();
        String grupo = "PIS/COFINS/CSLL";
        var itens = new ArrayList<ItemConferencia>();
        Resposta sujeito = sujeitoCsrf(ctx);
        boolean posExtincao = !ctx.data().isBefore(EXTINCAO_PIS_COFINS);
        var rSuj = regras.get("CSRF-SUJEICAO");
        var aliq = rSuj.aliquotas();

        record Comp(String nome, BigDecimal informado, BigDecimal aliquota) {
        }
        var comps = List.of(new Comp("PIS/Pasep", n.pis(), aliq.get("pis")), new Comp("COFINS", n.cofins(), aliq.get("cofins")),
                new Comp("CSLL", n.csll(), aliq.get("csll")));

        if (posExtincao) {
            var rExt = regras.get("PIS-COFINS-EXTINCAO");
            for (var c : comps.subList(0, 2)) {
                var b = ItemConferencia.de(grupo, c.nome() + " retido").regra(rExt).apresentado(reais(c.informado()))
                        .esperado("Sem retenção: " + c.nome() + " extinto(a) a partir de 01/01/2027")
                        .confrontada(c.nome() + " retido × data do fato gerador")
                        .porque("A data de referência (" + br(ctx.data()) + ") é posterior à extinção do PIS e da COFINS.");
                itens.add(nz(c.informado()).signum() > 0
                        ? b.status(Status.DIVERGENTE).divergencia("Há retenção de " + c.nome() + " em fato gerador posterior à sua extinção.").build()
                        : b.status(Status.NAO_APLICAVEL).build());
            }
        }
        var aplicaveis = posExtincao ? comps.subList(2, 3) : comps;

        String motivoSemRetencao = null;
        Regra regraSemRetencao = null;
        Status statusFalta = null;
        String falta = null;
        if (!ctx.tomadorPessoaJuridica()) {
            motivoSemRetencao = "O tomador não é pessoa jurídica.";
        } else if (sujeito == null || sujeito == Resposta.NAO_SEI) {
            statusFalta = Status.INFORMACAO_INSUFICIENTE;
            falta = "Se o serviço está entre os listados no art. 30 da Lei 10.833/2003";
        } else if (sujeito == Resposta.NAO) {
            motivoSemRetencao = naturezaRendimento(ctx).isPresent() && ctx.retencoes().sujeitoCsrf() == null
                    ? "A natureza do rendimento informada não prevê retenção de CSLL, COFINS e PIS/Pasep." + textoNatureza(ctx)
                    : "O analista indicou que o serviço não está entre os listados no art. 30 da Lei 10.833/2003.";
        } else if (!ctx.regimeConhecido()) {
            statusFalta = Status.INFORMACAO_INSUFICIENTE;
            falta = "Regime tributário do fornecedor";
        } else if (ctx.simplesOuMei()) {
            regraSemRetencao = regras.get("CSRF-SIMPLES");
            motivoSemRetencao = "O prestador é optante do Simples Nacional.";
        }

        BigDecimal totalCalculado = aplicaveis.stream().map(c -> percentual(ctx.baseRetencoes(), c.aliquota()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        var dispensa = regras.get("CSRF-DISPENSA-VALOR");
        boolean dispensado = motivoSemRetencao == null && statusFalta == null && totalCalculado.compareTo(dispensa.limite()) <= 0;

        for (var c : aplicaveis) {
            var b = ItemConferencia.de(grupo, c.nome() + " retido").regra(rSuj).apresentado(reais(c.informado()))
                    .confrontada(c.nome() + " retido × sujeição do serviço, regime do prestador e tomador");
            if (statusFalta != null) {
                itens.add(b.esperado("Depende de informação adicional").status(statusFalta).faltando(falta)
                        .porque("A retenção depende do tipo de serviço e do regime do prestador.").build());
                continue;
            }
            if (motivoSemRetencao != null) {
                if (regraSemRetencao != null) {
                    b.regra(regraSemRetencao);
                }
                b.esperado("Sem retenção").porque(motivoSemRetencao);
                itens.add(nz(c.informado()).signum() > 0
                        ? b.status(regraSemRetencao != null ? Status.DIVERGENTE : Status.ATENCAO)
                                .divergencia("Há retenção de " + c.nome() + ", mas ela não é esperada: " + motivoSemRetencao).build()
                        : b.status(Status.CORRETO).build());
                continue;
            }
            b.porque("Serviço listado no art. 30 da Lei 10.833/2003, pago por pessoa jurídica a prestador não optante do Simples."
                    + textoNatureza(ctx));
            if (dispensado) {
                b.fundamentacao(dispensa.fundamentacao().get(0)).esperado("Sem retenção: total de " + reais(totalCalculado)
                        + " é igual ou inferior ao limite de dispensa de " + reais(dispensa.limite()));
                itens.add(nz(c.informado()).signum() > 0
                        ? b.status(Status.ATENCAO).divergencia("Valor dentro do limite de dispensa; pagamentos acumulados podem alterar o resultado.").build()
                        : b.status(Status.CORRETO).build());
                continue;
            }
            BigDecimal esperado = percentual(ctx.baseRetencoes(), c.aliquota());
            b.esperado(reais(esperado) + " (" + reais(ctx.baseRetencoes()) + " × " + pct(c.aliquota()) + ")");
            if (c.informado() == null) {
                itens.add(b.status(Status.INFORMACAO_INSUFICIENTE).faltando("Valor de " + c.nome() + " retido na nota").build());
            } else if (iguais(c.informado(), esperado)) {
                itens.add(b.status(Status.CORRETO).build());
            } else {
                itens.add(b.status(Status.DIVERGENTE).divergencia("Diferença de "
                        + reais(c.informado().subtract(esperado).abs()) + " em relação ao valor esperado.").build());
            }
        }
        return itens;
    }

    // ===================== INSS =====================

    public List<ItemConferencia> inss(Contexto ctx) {
        var n = ctx.nota();
        Resposta cessao = ctx.retencoes().cessaoMaoDeObra();
        if (cessao == null && n.inss() == null) {
            return List.of();
        }
        var r = regras.get("INSS-RETENCAO");
        var b = ItemConferencia.de("INSS", "Retenção previdenciária (11%)").regra(r).apresentado(reais(n.inss()))
                .confrontada("INSS retido × cessão de mão de obra/empreitada");
        if (cessao == null || cessao == Resposta.NAO_SEI) {
            return List.of(b.esperado("Depende de o serviço ser prestado mediante cessão de mão de obra ou empreitada")
                    .status(Status.INFORMACAO_INSUFICIENTE).faltando("Se o serviço é prestado mediante cessão de mão de obra ou empreitada")
                    .porque("A retenção de 11% se aplica a serviços executados mediante cessão de mão de obra ou empreitada.").build());
        }
        if (cessao == Resposta.NAO) {
            b.esperado("Sem retenção").porque("O analista indicou que não há cessão de mão de obra nem empreitada.");
            return List.of(nz(n.inss()).signum() > 0
                    ? b.status(Status.ATENCAO).divergencia("Há INSS retido sem cessão de mão de obra indicada. Verifique.").build()
                    : b.status(Status.CORRETO).build());
        }
        BigDecimal esperado = percentual(n.valorBruto(), r.aliquota());
        b.esperado("Até " + reais(esperado) + " (11% do valor bruto, antes de deduções admitidas na regulamentação)")
                .porque("O serviço é prestado mediante cessão de mão de obra ou empreitada.");
        if (n.inss() == null) {
            return List.of(b.status(Status.INFORMACAO_INSUFICIENTE).faltando("Valor do INSS retido na nota").build());
        }
        if (iguais(n.inss(), esperado)) {
            return List.of(b.status(Status.CORRETO).build());
        }
        if (n.inss().compareTo(esperado) < 0) {
            return List.of(b.status(Status.ATENCAO).divergencia("O valor é menor que 11% do bruto. Pode haver dedução de "
                    + "materiais/equipamentos ou hipótese de dispensa prevista na regulamentação; confira.").build());
        }
        return List.of(b.status(Status.DIVERGENTE).divergencia("O INSS retido supera 11% do valor bruto.").build());
    }

    private static String br(LocalDate d) {
        return br.assistentefiscal.basenormativa.Datas.br(d);
    }
}
