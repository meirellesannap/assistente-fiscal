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
import java.util.Set;

import org.springframework.stereotype.Component;

import br.assistentefiscal.basenormativa.BaseOficialRepository;
import br.assistentefiscal.basenormativa.BaseOficialRepository.ServicoLc116;
import br.assistentefiscal.basenormativa.CatalogoRegras;
import br.assistentefiscal.basenormativa.Regra.Fundamentacao;
import br.assistentefiscal.basenormativa.TabelaLocalIss;
import br.assistentefiscal.comum.Fonte;
import br.assistentefiscal.motor.MunicipiosService;

/**
 * Conferência do ISS (LC 116/2003): enquadramento do serviço, local de incidência, base de cálculo, alíquota, valor e
 * retenção. A alíquota municipal não existe em base nacional: deve ser informada pelo analista.
 */
@Component
public class AnaliseIss {

    static final String GRUPO = "ISS";
    static final BigDecimal DOIS = new BigDecimal("2");
    static final BigDecimal CINCO = new BigDecimal("5");
    /** Subitens ressalvados no art. 8º-A, § 1º, da LC 116/2003 (cadastro da equipe, pendente de validação). */
    static final Set<String> RESSALVA_ALIQUOTA_MINIMA = Set.of("7.02", "7.05", "16.01");

    private final BaseOficialRepository base;
    private final CatalogoRegras regras;
    private final TabelaLocalIss localIss;
    private final MunicipiosService municipios;

    public AnaliseIss(BaseOficialRepository base, CatalogoRegras regras, TabelaLocalIss localIss,
            MunicipiosService municipios) {
        this.base = base;
        this.regras = regras;
        this.localIss = localIss;
        this.municipios = municipios;
    }

    public List<ItemConferencia> analisar(Contexto ctx) {
        var itens = new ArrayList<ItemConferencia>();
        var n = ctx.nota();
        LocalDate data = ctx.data();

        if (!data.isBefore(LocalDate.of(2033, 1, 1))) {
            var r = regras.get("ISS-TRANSICAO");
            itens.add(ItemConferencia.de(GRUPO, "Incidência do ISS").regra(r)
                    .apresentado(reais(n.issDestacado())).esperado("ISS substituído pelo IBS a partir de 2033")
                    .status(nz(n.issDestacado()).signum() > 0 ? Status.ATENCAO : Status.NAO_APLICAVEL)
                    .divergencia(nz(n.issDestacado()).signum() > 0 ? "Há ISS destacado em operação de 2033 ou posterior." : null)
                    .porque("A data de referência é posterior ao fim da transição.").confrontada("ISS destacado").build());
            return itens;
        }

        // 1. Enquadramento na lista
        Optional<ServicoLc116> servico = Optional.empty();
        var rLista = regras.get("ISS-LISTA");
        if (n.codigoServico() == null || n.codigoServico().isBlank()) {
            itens.add(ItemConferencia.de(GRUPO, "Código do serviço (LC 116/2003)").regra(rLista)
                    .apresentado("Não informado").esperado("Subitem vigente da lista anexa à LC 116/2003")
                    .status(Status.INFORMACAO_INSUFICIENTE).porque("O subitem define local de incidência, retenção e alíquota.")
                    .confrontada("Código do serviço").faltando("Código do serviço (subitem da LC 116/2003)").build());
        } else {
            servico = base.buscarServico(n.codigoServico(), data);
            var b = ItemConferencia.de(GRUPO, "Código do serviço (LC 116/2003)").regra(rLista)
                    .apresentado(n.codigoServico()).confrontada("Código do serviço informado × lista oficial vigente")
                    .porque("O ISS só incide sobre serviços da lista anexa à LC 116/2003.")
                    .fonte(Fonte.baseOficial(null));
            if (servico.isPresent()) {
                b.esperado(servico.get().codigo() + " — " + servico.get().descricao()).status(Status.CORRETO);
            } else {
                b.esperado("Subitem existente na lista vigente em " + br(data)).status(Status.DIVERGENTE)
                        .divergencia("O subitem " + n.codigoServico() + " não existe na lista oficial vigente na data.");
            }
            itens.add(b.build());
        }

        // 2. Local de incidência
        servico.ifPresent(s -> itens.add(localIncidencia(ctx, s)));

        // 3. Base de cálculo
        itens.add(baseCalculo(ctx));

        // 4. Alíquota
        BigDecimal aliqUsada = itemAliquota(ctx, servico.map(ServicoLc116::codigo).orElse(null), itens);

        // 5. Valor do ISS
        itens.add(valorIss(ctx, aliqUsada));

        // 6. Retenção
        servico.ifPresent(s -> itens.add(retencao(ctx, s)));

        // 7. Transição 2029-2032
        if (!data.isBefore(LocalDate.of(2029, 1, 1))) {
            var r = regras.get("ISS-TRANSICAO");
            itens.add(ItemConferencia.de(GRUPO, "Transição ISS → IBS").regra(r).apresentado(pct(n.aliquotaIss()))
                    .esperado("Alíquota municipal ajustada pela redução de transição do ano").status(Status.ATENCAO)
                    .divergencia("Entre 2029 e 2032 as alíquotas do ISS são reduzidas gradualmente. Confirme a alíquota "
                            + "aplicável ao ano na legislação vigente.")
                    .porque("A data de referência está no período de redução gradual do ISS.")
                    .confrontada("Alíquota do ISS").build());
        }
        return itens;
    }

    private BigDecimal baseEsperada(ConferenciaRequest.Nota n) {
        return n.valorBruto().subtract(nz(n.descontos())).subtract(nz(n.deducoes()));
    }

    private ItemConferencia baseCalculo(Contexto ctx) {
        var n = ctx.nota();
        var r = regras.get("ISS-VALOR");
        BigDecimal esperada = baseEsperada(n);
        var b = ItemConferencia.de(GRUPO, "Base de cálculo do ISS").regra(r).fundamentacao(r.fundamentacao().get(0))
                .esperado(reais(esperada) + " (valor bruto − descontos incondicionais − deduções informadas)")
                .confrontada("Base de cálculo informada × valor bruto, descontos e deduções")
                .porque("A base do ISS é o preço do serviço; descontos incondicionais e deduções previstas em lei a reduzem.");
        if (n.baseCalculo() == null) {
            return b.apresentado("Não informada").status(Status.INFORMACAO_INSUFICIENTE)
                    .faltando("Base de cálculo da nota").build();
        }
        b.apresentado(reais(n.baseCalculo()));
        if (iguais(n.baseCalculo(), esperada)) {
            return b.status(Status.CORRETO).build();
        }
        return b.status(Status.ATENCAO).divergencia("A base informada difere de " + reais(esperada)
                + ". Pode haver dedução não informada (ex.: materiais em obras) ou erro na nota. Verifique.").build();
    }

    private BigDecimal itemAliquota(Contexto ctx, String subitem, List<ItemConferencia> itens) {
        var n = ctx.nota();
        BigDecimal informadaNota = n.aliquotaIss();
        BigDecimal municipal = ctx.retencoes().aliquotaIssMunicipal();
        boolean simples = ctx.simplesOuMei();

        if (simples) {
            var r = regras.get("ISS-SIMPLES");
            itens.add(ItemConferencia.de(GRUPO, "Alíquota do ISS (Simples Nacional)").regra(r)
                    .apresentado(pct(informadaNota))
                    .esperado("Alíquota efetiva do Simples Nacional informada no documento")
                    .status(informadaNota == null ? Status.INFORMACAO_INSUFICIENTE : Status.ATENCAO)
                    .divergencia(informadaNota == null ? null
                            : "A alíquota efetiva depende da receita bruta do prestador e não pode ser confirmada pela "
                                    + "ferramenta. Confira com a informação do prestador no documento.")
                    .porque("O prestador é optante do Simples Nacional; a alíquota mínima de 2% da LC 116/2003 não se aplica.")
                    .confrontada("Alíquota do ISS na nota").faltando(informadaNota == null ? "Alíquota do ISS da nota" : null)
                    .build());
            return informadaNota;
        }

        var rMin = regras.get("ISS-ALIQUOTA-MINIMA");
        var rMax = regras.get("ISS-ALIQUOTA-MAXIMA");
        if (informadaNota == null && municipal == null) {
            itens.add(ItemConferencia.de(GRUPO, "Alíquota do ISS").regra(rMin).fundamentacao(rMax.fundamentacao().get(0))
                    .apresentado("Não informada").esperado("Alíquota da lei do município, entre 2% e 5%")
                    .status(Status.INFORMACAO_INSUFICIENTE).porque("Sem a alíquota não é possível conferir o valor do ISS.")
                    .confrontada("Alíquota do ISS").faltando("Alíquota do ISS da nota")
                    .faltando("Alíquota prevista na legislação do município de incidência").build());
            return null;
        }
        if (informadaNota != null) {
            var b = ItemConferencia.de(GRUPO, "Alíquota do ISS — limites legais").regra(rMin)
                    .fundamentacao(rMax.fundamentacao().get(0)).apresentado(pct(informadaNota))
                    .esperado("Entre 2% e 5%").confrontada("Alíquota do ISS na nota × limites da LC 116/2003")
                    .porque("O prestador não é optante do Simples Nacional; valem os limites mínimo e máximo do ISS.");
            if (informadaNota.compareTo(CINCO) > 0) {
                b.status(Status.DIVERGENTE).divergencia("Alíquota acima do máximo de 5%.");
            } else if (informadaNota.compareTo(DOIS) < 0) {
                if (subitem != null && RESSALVA_ALIQUOTA_MINIMA.contains(subitem)) {
                    b.status(Status.ATENCAO).divergencia("Alíquota abaixo de 2%, mas o subitem " + subitem
                            + " está entre as ressalvas do art. 8º-A, § 1º. Verifique a legislação municipal.");
                } else if (!ctx.regimeConhecido()) {
                    b.status(Status.ATENCAO).divergencia("Alíquota abaixo de 2%. Se o prestador for optante do Simples "
                            + "Nacional isso é possível; o regime não foi identificado.");
                } else {
                    b.status(Status.DIVERGENTE).divergencia("Alíquota abaixo do mínimo de 2%.");
                }
            } else {
                b.status(Status.CORRETO);
            }
            itens.add(b.build());
        }
        if (municipal != null) {
            var r = regras.get("ISS-VALOR");
            var b = ItemConferencia.de(GRUPO, "Alíquota do ISS × legislação municipal").regra(r)
                    .apresentado(pct(informadaNota)).esperado(pct(municipal) + " (informada pelo analista conforme lei municipal)")
                    .confrontada("Alíquota da nota × alíquota da lei municipal")
                    .porque("A alíquota do ISS é fixada pela lei do município de incidência.");
            if (informadaNota == null) {
                b.status(Status.INFORMACAO_INSUFICIENTE).faltando("Alíquota do ISS da nota");
            } else if (informadaNota.compareTo(municipal) == 0) {
                b.status(Status.CORRETO);
            } else {
                b.status(Status.DIVERGENTE).divergencia("A alíquota da nota difere da alíquota municipal informada.");
            }
            itens.add(b.build());
            return municipal;
        }
        return informadaNota;
    }

    private ItemConferencia valorIss(Contexto ctx, BigDecimal aliquota) {
        var n = ctx.nota();
        var r = regras.get("ISS-VALOR");
        BigDecimal base = n.baseCalculo() != null ? n.baseCalculo() : baseEsperada(n);
        var b = ItemConferencia.de(GRUPO, "Valor do ISS").regra(r).apresentado(reais(n.issDestacado()))
                .confrontada("ISS destacado × base de cálculo × alíquota")
                .porque("O valor do ISS resulta da base de cálculo multiplicada pela alíquota aplicável.");
        if (aliquota == null) {
            return b.esperado("Depende da alíquota").status(Status.INFORMACAO_INSUFICIENTE)
                    .faltando("Alíquota do ISS").build();
        }
        BigDecimal esperado = percentual(base, aliquota);
        b.esperado(reais(esperado) + " (" + reais(base) + " × " + pct(aliquota) + ")");
        if (n.issDestacado() == null) {
            return b.status(Status.INFORMACAO_INSUFICIENTE).faltando("Valor do ISS destacado na nota").build();
        }
        if (iguais(n.issDestacado(), esperado)) {
            return b.status(Status.CORRETO).build();
        }
        return b.status(Status.DIVERGENTE).divergencia("Diferença de "
                + reais(n.issDestacado().subtract(esperado).abs()) + " entre o ISS destacado e o valor esperado.").build();
    }

    private ItemConferencia localIncidencia(Contexto ctx, ServicoLc116 s) {
        var n = ctx.nota();
        var excecao = localIss.excecaoPara(s.codigo());
        Integer esperado;
        String descricaoEsperada;
        var b = ItemConferencia.de(GRUPO, "Local de incidência do ISS").confrontada(
                "Município de incidência informado × regra do art. 3º da LC 116/2003 para o subitem " + s.codigo());
        if (excecao.isPresent()) {
            var e = excecao.get();
            b.regra(regras.get("ISS-LOCAL-EXCECAO"))
                    .porque("O subitem " + s.codigo() + " está no inciso " + e.inciso() + " do art. 3º: o ISS é devido no "
                            + e.local() + ".");
            b.fundamentacao(new Fundamentacao("LC 116/2003", "art. 3º, inciso " + e.inciso(),
                    "https://www.planalto.gov.br/ccivil_03/leis/lcp/lcp116.htm"));
            if (e.questionado()) {
                return b.apresentado(municipios.descrever(n.municipioIncidenciaIss()))
                        .esperado("Domicílio do tomador (inciso questionado no STF)").status(Status.ATENCAO)
                        .divergencia("Este inciso foi questionado no STF (ADI 5835). Confirme a regra aplicável antes de concluir.")
                        .build();
            }
            if ("TOMADOR".equals(e.referencia())) {
                esperado = ctx.req().tomador() != null ? ctx.req().tomador().municipio() : null;
                descricaoEsperada = "Município do estabelecimento do tomador";
                if (esperado == null) {
                    b.faltando("Município do tomador");
                }
            } else {
                esperado = n.municipioPrestacao();
                descricaoEsperada = "Município da prestação (" + e.local() + ")";
                if (esperado == null) {
                    b.faltando("Município da prestação do serviço");
                }
            }
        } else {
            b.regra(regras.get("ISS-LOCAL-GERAL")).porque("O subitem " + s.codigo()
                    + " não está entre as exceções do art. 3º: vale a regra geral do estabelecimento prestador.");
            esperado = n.municipioPrestador();
            descricaoEsperada = "Município do estabelecimento prestador";
            if (esperado == null) {
                b.faltando("Município do prestador");
            }
        }
        b.esperado(esperado == null ? descricaoEsperada : descricaoEsperada + ": " + municipios.descrever(esperado));
        if (n.municipioIncidenciaIss() == null) {
            return b.apresentado("Não informado").status(Status.INFORMACAO_INSUFICIENTE)
                    .faltando("Município de incidência do ISS indicado na nota").build();
        }
        b.apresentado(municipios.descrever(n.municipioIncidenciaIss()));
        if (esperado == null) {
            return b.status(Status.INFORMACAO_INSUFICIENTE).build();
        }
        if (esperado.equals(n.municipioIncidenciaIss())) {
            return b.status(Status.CORRETO).build();
        }
        return b.status(Status.DIVERGENTE).divergencia("A nota indica incidência em " + municipios.descrever(
                n.municipioIncidenciaIss()) + ", mas a regra aplicável aponta " + municipios.descrever(esperado) + ".")
                .build();
    }

    private ItemConferencia retencao(Contexto ctx, ServicoLc116 s) {
        var n = ctx.nota();
        var r = regras.get("ISS-RESPONSABILIDADE-TOMADOR");
        boolean exigidaLc = ctx.tomadorPessoaJuridica() && localIss.tomadorResponsavel(s.codigo());
        var b = ItemConferencia.de(GRUPO, "Retenção do ISS pelo tomador").regra(r)
                .apresentado(n.issRetido() == null ? "Não informado" : n.issRetido() ? "ISS retido" : "ISS não retido")
                .confrontada("Indicação de ISS retido × hipóteses de responsabilidade do tomador");
        if (ctx.simplesOuMei()) {
            b.fundamentacao(regras.get("ISS-SIMPLES").fundamentacao().get(0));
        }
        if (exigidaLc) {
            b.porque("O subitem " + s.codigo() + " está no " + localIss.dispositivoResponsabilidade()
                    + " da LC 116/2003 e o tomador é pessoa jurídica.").esperado("ISS retido pelo tomador");
            if (n.issRetido() == null) {
                return b.status(Status.INFORMACAO_INSUFICIENTE).faltando("Indicação de ISS retido na nota").build();
            }
            return n.issRetido() ? b.status(Status.CORRETO).build()
                    : b.status(Status.DIVERGENTE).divergencia("A LC 116/2003 atribui ao tomador a responsabilidade pelo "
                            + "ISS deste subitem, mas a nota indica ISS não retido.").build();
        }
        b.porque(ctx.tomadorPessoaJuridica()
                ? "O subitem " + s.codigo() + " não está entre os casos de responsabilidade do tomador previstos na própria LC 116/2003."
                : "O tomador não é pessoa jurídica.")
                .esperado("Sem retenção exigida pela LC 116/2003 (a lei municipal pode prever outras hipóteses)");
        if (Boolean.TRUE.equals(n.issRetido())) {
            return b.status(Status.ATENCAO).divergencia("Há retenção do ISS sem hipótese na LC 116/2003. Confirme se a "
                    + "legislação do município de incidência prevê a retenção.").build();
        }
        return b.status(Status.NAO_APLICAVEL).build();
    }

    private static String br(LocalDate d) {
        return br.assistentefiscal.basenormativa.Datas.br(d);
    }
}
