package br.assistentefiscal.conferencia;

import static br.assistentefiscal.conferencia.Valores.iguais;
import static br.assistentefiscal.conferencia.Valores.nz;
import static br.assistentefiscal.conferencia.Valores.reais;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import br.assistentefiscal.basenormativa.BaseOficialRepository;
import br.assistentefiscal.basenormativa.CatalogoRegras;
import br.assistentefiscal.basenormativa.Datas;
import br.assistentefiscal.basenormativa.Regra.Fundamentacao;
import br.assistentefiscal.comum.Fonte;
import br.assistentefiscal.conferencia.ConferenciaRequest.Regime;
import br.assistentefiscal.motor.MotorIndisponivelException;
import br.assistentefiscal.motor.MotoresService;
import br.assistentefiscal.motor.MunicipiosService;
import br.assistentefiscal.motor.RespostaMotor;
import tools.jackson.databind.JsonNode;

/**
 * Conferência da Reforma Tributária do Consumo na NFS-e: NBS, correlação com a LC 116/2003, CST/cClassTrib e cálculo
 * da CBS e do IBS. Toda conclusão vem dos motores e da base oficial da Receita Federal; nenhuma alíquota é inventada.
 */
@Component
public class AnaliseReforma {

    static final String GRUPO = "Reforma Tributária (CBS/IBS)";
    static final int TP_DOC_NFSE = 91;
    static final LocalDate INICIO_ALIQUOTAS_NOMINAIS = LocalDate.of(2027, 1, 1);
    static final String LINK_LC214 = "https://www.planalto.gov.br/ccivil_03/leis/lcp/lcp214.htm";

    private final MotoresService motores;
    private final BaseOficialRepository base;
    private final CatalogoRegras regras;
    private final MunicipiosService municipios;

    public AnaliseReforma(MotoresService motores, BaseOficialRepository base, CatalogoRegras regras,
            MunicipiosService municipios) {
        this.motores = motores;
        this.base = base;
        this.regras = regras;
        this.municipios = municipios;
    }

    public record Resultado(List<ItemConferencia> itens, CalculoReforma calculo) {
    }

    public Resultado analisar(Contexto ctx) {
        var itens = new ArrayList<ItemConferencia>();
        var rf = ctx.reforma();
        LocalDate data = ctx.data();
        String nbs = rf.nbs() == null ? "" : rf.nbs().replace(".", "");
        Fonte fonteMotor = Fonte.motorRegimeRegular(motores.versaoAppRr());

        // Fundamentação oficial vinculada à cClassTrib (base oficial)
        Fundamentacao fundClass = fundamentacaoDaClassificacao(rf.cClassTrib(), data);

        // 1. NBS
        if (nbs.isEmpty()) {
            itens.add(ItemConferencia.de(GRUPO, "NBS do serviço").regra(regras.get("RTC-NBS-CCLASSTRIB"))
                    .apresentado("Não informada").esperado("Código NBS vigente (9 dígitos)").status(Status.INFORMACAO_INSUFICIENTE)
                    .porque("Na NFS-e, a NBS identifica o serviço para a CBS e o IBS e determina as classificações admitidas.")
                    .confrontada("NBS").faltando("NBS do serviço").build());
        } else {
            var r = motores.nbs(nbs, data);
            var b = ItemConferencia.de(GRUPO, "NBS do serviço").regra(regras.get("RTC-NBS-CCLASSTRIB"))
                    .apresentado(formatarNbs(nbs)).fonte(fonteMotor).confrontada("NBS informada × tabela oficial vigente")
                    .porque("A NBS deve existir e estar vigente na data do fato gerador.");
            if (r.sucesso()) {
                itens.add(b.esperado(formatarNbs(nbs) + " — " + r.corpo().path("item").asString(""))
                        .status(Status.CORRETO).build());
            } else if (r.naoEncontrado()) {
                itens.add(b.esperado("NBS existente na tabela oficial em " + Datas.br(data)).status(Status.DIVERGENTE)
                        .divergencia("NBS não encontrada ou fora de vigência na data.").build());
                nbs = "";
            } else {
                itens.add(b.esperado("—").status(Status.ATENCAO).divergencia("O motor oficial não confirmou a NBS.").build());
            }
        }

        // 2. Correlação LC 116 × NBS
        String servico = ctx.nota().codigoServico();
        if (!nbs.isEmpty() && servico != null && !servico.isBlank()) {
            var relacionadas = base.nbsDoServico(servico, data);
            final String nbsF = nbs;
            boolean ok = relacionadas.stream().anyMatch(x -> x.nbs().equals(nbsF));
            var b = ItemConferencia.de(GRUPO, "Correlação código de serviço × NBS").regra(regras.get("RTC-LC116-NBS"))
                    .apresentado("Subitem " + servico + " com NBS " + formatarNbs(nbs)).fonte(Fonte.baseOficial(null))
                    .confrontada("Par subitem LC 116 × NBS no cruzamento oficial")
                    .porque("Na NFS-e, o código de tributação nacional (LC 116) e a NBS precisam formar um par admitido.");
            if (ok) {
                itens.add(b.esperado("Par previsto no cruzamento oficial").status(Status.CORRETO).build());
            } else if (relacionadas.isEmpty()) {
                itens.add(b.esperado("Subitem com NBS relacionadas na tabela oficial").status(Status.ATENCAO)
                        .divergencia("O cruzamento oficial não tem NBS associadas ao subitem " + servico + " nesta data.").build());
            } else {
                String sugestoes = relacionadas.stream().limit(6).map(x -> formatarNbs(x.nbs()) + " (" + x.descricao() + ")")
                        .reduce((a, c) -> a + "; " + c).orElse("");
                itens.add(b.esperado("Uma das NBS associadas ao subitem: " + sugestoes + (relacionadas.size() > 6 ? "; …" : ""))
                        .status(Status.DIVERGENTE).divergencia("A NBS informada não está associada ao subitem " + servico
                                + " no cruzamento oficial.").build());
            }
        }

        // 3. cClassTrib admitida para a NBS
        List<String> admitidas = new ArrayList<>();
        if (!nbs.isEmpty()) {
            var r = motores.classificacoesNfsePorNbs(nbs, data);
            if (r.sucesso() && r.corpo() != null) {
                for (JsonNode c : r.corpo()) {
                    admitidas.add(c.path("codigoClassificacaoTributaria").asString() + " (CST "
                            + c.path("codigoSituacaoTributaria").asString() + " — " + c.path("descricaoClassificacaoTributaria").asString() + ")");
                }
            }
            var b = ItemConferencia.de(GRUPO, "Classificação tributária (cClassTrib)").regra(regras.get("RTC-NBS-CCLASSTRIB"))
                    .fonte(fonteMotor).confrontada("cClassTrib informada × classificações que a tabela oficial associa à NBS")
                    .porque("Cada NBS admite um conjunto definido de classificações tributárias na NFS-e.")
                    .esperado(admitidas.isEmpty() ? "Sem classificações retornadas pelo motor para a NBS" : String.join("; ", admitidas));
            if (fundClass != null) {
                b.fundamentacao(fundClass);
            }
            if (rf.cClassTrib() == null || rf.cClassTrib().isBlank()) {
                itens.add(b.apresentado("Não informada").status(Status.INFORMACAO_INSUFICIENTE).faltando("cClassTrib da nota").build());
            } else if (admitidas.isEmpty()) {
                itens.add(b.apresentado(rf.cClassTrib()).status(Status.ATENCAO)
                        .divergencia("O motor não retornou classificações para esta NBS; não foi possível confirmar.").build());
            } else if (admitidas.stream().anyMatch(a -> a.startsWith(rf.cClassTrib() + " "))) {
                itens.add(b.apresentado(rf.cClassTrib()).status(Status.CORRETO).build());
            } else {
                itens.add(b.apresentado(rf.cClassTrib()).status(Status.DIVERGENTE)
                        .divergencia("A cClassTrib " + rf.cClassTrib() + " não está entre as admitidas para a NBS " + formatarNbs(nbs) + ".").build());
            }
        }

        // 4. CST × cClassTrib
        if (rf.cClassTrib() != null && !rf.cClassTrib().isBlank()) {
            itens.add(cstCompativel(ctx, fonteMotor, fundClass));
        }

        // 5. Cálculo pelo motor oficial
        CalculoReforma calculo = calcular(ctx, nbs, itens, fundClass);
        return new Resultado(itens, calculo);
    }

    private ItemConferencia cstCompativel(Contexto ctx, Fonte fonte, Fundamentacao fundClass) {
        var rf = ctx.reforma();
        var b = ItemConferencia.de(GRUPO, "CST × cClassTrib").regra(regras.get("RTC-CST-CCLASSTRIB")).fonte(fonte)
                .apresentado("CST " + (rf.cst() == null || rf.cst().isBlank() ? "não informado" : rf.cst()) + " / cClassTrib " + rf.cClassTrib())
                .confrontada("CST informado × CST da cClassTrib na tabela oficial")
                .porque("Os três primeiros dígitos da classificação pertencem a um único CST na tabela oficial.");
        if (fundClass != null) {
            b.fundamentacao(fundClass);
        }
        String cstOficial = null;
        String descricao = null;
        var r = motores.situacoesTributarias(ctx.data(), null);
        if (r.sucesso() && r.corpo() != null) {
            for (JsonNode s : r.corpo()) {
                for (JsonNode c : s.path("classificacoesTributarias")) {
                    if (rf.cClassTrib().equals(c.path("codigo").asString())) {
                        cstOficial = s.path("codigo").asString();
                        descricao = s.path("descricao").asString();
                    }
                }
            }
        }
        if (cstOficial == null) {
            return b.esperado("cClassTrib vigente na data").status(Status.DIVERGENTE)
                    .divergencia("A cClassTrib " + rf.cClassTrib() + " não existe ou não está vigente em " + Datas.br(ctx.data()) + ".").build();
        }
        b.esperado("CST " + cstOficial + " — " + descricao);
        if (rf.cst() == null || rf.cst().isBlank()) {
            return b.status(Status.INFORMACAO_INSUFICIENTE).faltando("CST da nota").build();
        }
        return cstOficial.equals(rf.cst()) ? b.status(Status.CORRETO).build()
                : b.status(Status.DIVERGENTE).divergencia("O CST informado não corresponde ao CST da cClassTrib.").build();
    }

    // ======================= Cálculo =======================

    private CalculoReforma calcular(Contexto ctx, String nbs, List<ItemConferencia> itens, Fundamentacao fundClass) {
        var rf = ctx.reforma();
        var faltantes = new ArrayList<String>();
        if (nbs.isEmpty()) {
            faltantes.add("NBS válida");
        }
        if (rf.cst() == null || rf.cst().isBlank()) {
            faltantes.add("CST");
        }
        if (rf.cClassTrib() == null || rf.cClassTrib().isBlank()) {
            faltantes.add("cClassTrib");
        }
        if (!ctx.regimeConhecido()) {
            faltantes.add("Regime tributário do fornecedor (define o motor oficial usado)");
        }
        if (!faltantes.isEmpty()) {
            itens.add(ItemConferencia.de(GRUPO, "Cálculo da CBS e do IBS").regra(regras.get("RTC-CALCULO"))
                    .apresentado(valoresDestacados(rf)).esperado("Cálculo pelo motor oficial").status(Status.INFORMACAO_INSUFICIENTE)
                    .porque("O motor oficial exige estes dados para calcular.").confrontada("Valores destacados de CBS e IBS")
                    .build().comFaltantes(faltantes));
            return naoExecutado("Dados insuficientes para o cálculo: " + String.join(", ", faltantes) + ".");
        }
        try {
            return ctx.simplesOuMei() ? calcularSimples(ctx, nbs, itens) : calcularRegimeRegular(ctx, nbs, itens, fundClass);
        } catch (MotorIndisponivelException e) {
            itens.add(ItemConferencia.de(GRUPO, "Cálculo da CBS e do IBS").regra(regras.get("RTC-CALCULO"))
                    .apresentado(valoresDestacados(rf)).esperado("Cálculo pelo motor oficial").status(Status.ATENCAO)
                    .divergencia(e.getMessage() + " O cálculo não foi realizado.").porque("O cálculo depende do motor oficial.")
                    .confrontada("Valores destacados de CBS e IBS").build());
            return naoExecutado(e.getMessage());
        }
    }

    private CalculoReforma calcularRegimeRegular(Contexto ctx, String nbs, List<ItemConferencia> itens, Fundamentacao fundClass) {
        var rf = ctx.reforma();
        var n = ctx.nota();
        LocalDate data = ctx.data();
        var fonte = Fonte.motorRegimeRegular(motores.versaoAppRr());
        var avisos = new ArrayList<String>();

        // Base de cálculo pelo endpoint oficial da NFS-e
        var corpoBase = new LinkedHashMap<String, Object>();
        corpoBase.put("anoFatoGerador", data.getYear());
        corpoBase.put("opSimpNac", "1");
        corpoBase.put("situacao", "comum");
        corpoBase.put("vServ", n.valorBruto());
        corpoBase.put("vDescIncond", nz(n.descontos()));
        corpoBase.put("vISSQN", nz(n.issDestacado()));
        corpoBase.put("vPIS", nz(rf.pisOperacao()));
        corpoBase.put("vCOFINS", nz(rf.cofinsOperacao()));
        RespostaMotor rb = motores.regimeRegular().post("/calculadora/base-calculo/base-calculo-unificada-nfse", corpoBase);
        BigDecimal baseCalc;
        String origemBase;
        if (rb.sucesso() && rb.corpo() != null && rb.corpo().path("baseRG").isNumber()) {
            baseCalc = rb.corpo().path("baseRG").decimalValue();
            origemBase = "Base calculada pelo motor oficial (base unificada da NFS-e): valor do serviço − desconto "
                    + "incondicional − ISS" + (data.getYear() <= 2026 ? " − PIS/COFINS da operação" : "") + " = " + reais(baseCalc);
            rb.corpo().path("avisos").forEach(a -> avisos.add(a.asString()));
        } else {
            return naoExecutadoComItem(itens, rf, "O motor oficial não calculou a base de cálculo da NFS-e.", Status.ATENCAO);
        }
        if (nz(n.deducoes()).signum() > 0) {
            avisos.add("Deduções e reduções específicas da base da CBS/IBS (documentos de ajuste) não foram consideradas; "
                    + "a dedução informada refere-se ao ISS.");
        }

        Integer munIncidencia = municipioIncidenciaIbs(ctx, avisos);
        if (munIncidencia == null) {
            return naoExecutadoComItem(itens, rf, "Informe o município da prestação ou do prestador.", Status.INFORMACAO_INSUFICIENTE);
        }
        var uf = municipios.siglaUf(munIncidencia).orElse(null);

        var item = new LinkedHashMap<String, Object>();
        item.put("numero", 1);
        item.put("nbs", nbs);
        item.put("cst", rf.cst());
        item.put("cClassTrib", rf.cClassTrib());
        item.put("baseCalculo", baseCalc);
        if (!data.isBefore(INICIO_ALIQUOTAS_NOMINAIS)) {
            var a = rf.aliquotasNominais();
            if (a == null || a.cbs() == null || a.ibsEstadual() == null || a.ibsMunicipal() == null) {
                return naoExecutadoComItem(itens, rf, "A partir de 2027 o motor oficial exige as alíquotas nominais de CBS, "
                        + "IBS estadual e IBS municipal, que ainda não constam da base oficial. Informe-as conforme a publicação oficial.",
                        Status.INFORMACAO_INSUFICIENTE);
            }
            item.put("aliquotasNominais", Map.of("cbs", a.cbs(), "ibsEstadual", a.ibsEstadual(), "ibsMunicipal", a.ibsMunicipal()));
        }
        var op = new LinkedHashMap<String, Object>();
        op.put("id", UUID.randomUUID().toString().replace("-", ""));
        op.put("versao", "1.0.0");
        op.put("dhFatoGerador", data + "T12:00:00-03:00");
        op.put("municipio", munIncidencia);
        if (uf != null) {
            op.put("uf", uf);
        }
        op.put("tpDoc", TP_DOC_NFSE);
        op.put("itens", List.of(item));

        RespostaMotor r = motores.calcularRegimeRegular(op);
        if (r.avisoDadosSimulados() != null) {
            avisos.add("O motor marcou o cálculo como SIMULADO porque usou alíquotas informadas pelo usuário (código "
                    + r.avisoDadosSimulados() + ").");
        }
        if (!r.sucesso()) {
            return errosOperacao(itens, rf, r, fonte, avisos);
        }
        JsonNode obj = r.corpo().path("objetos").path(0);
        String estado = obj.path("estadoItem").asString("");
        var erros = errosDoObjeto(obj);
        if (!estado.startsWith("CALCULO") && !estado.equals("CALCULADO")) {
            return resultadoSemCalculo(itens, rf, estado, erros, fonte, avisos);
        }
        JsonNode g = obj.path("tribCalc").path("IBSCBS").path("gIBSCBS");
        var valores = new LinkedHashMap<String, String>();
        valores.put("Base de cálculo", g.path("vBC").asString());
        valores.put("Alíquota CBS (%)", g.path("gCBS").path("pCBS").asString());
        putSe(valores, "Redução CBS (%)", g.path("gCBS").path("gRed").path("pRedAliq"));
        putSe(valores, "Alíquota efetiva CBS (%)", g.path("gCBS").path("gRed").path("pAliqEfet"));
        valores.put("CBS", g.path("gCBS").path("vCBS").asString());
        valores.put("Alíquota IBS estadual (%)", g.path("gIBSUF").path("pIBSUF").asString());
        putSe(valores, "Alíquota efetiva IBS estadual (%)", g.path("gIBSUF").path("gRed").path("pAliqEfet"));
        valores.put("IBS estadual", g.path("gIBSUF").path("vIBSUF").asString());
        valores.put("Alíquota IBS municipal (%)", g.path("gIBSMun").path("pIBSMun").asString());
        putSe(valores, "Alíquota efetiva IBS municipal (%)", g.path("gIBSMun").path("gRed").path("pAliqEfet"));
        valores.put("IBS municipal", g.path("gIBSMun").path("vIBSMun").asString());
        valores.put("IBS total", g.path("vIBS").asString());
        var memoria = new LinkedHashMap<String, String>();
        obj.path("tribCalc").path("IBSCBS").path("memoriaCalculo").properties()
                .forEach(e -> memoria.put(e.getKey(), e.getValue().asString()));

        var rCalc = regras.get("RTC-CALCULO");
        compararValor(itens, rCalc, "CBS", rf.cbsDestacada(), dec(g.path("gCBS").path("vCBS")), fonte, fundClass, estado);
        compararValor(itens, rCalc, "IBS estadual", rf.ibsUfDestacado(), dec(g.path("gIBSUF").path("vIBSUF")), fonte, fundClass, estado);
        compararValor(itens, rCalc, "IBS municipal", rf.ibsMunDestacado(), dec(g.path("gIBSMun").path("vIBSMun")), fonte, fundClass, estado);
        if (data.getYear() == 2026) {
            avisos.add("Em 2026 a CBS (0,9%) e o IBS (0,1%) são cobrados em caráter de teste, conforme regras de transição.");
        }
        return new CalculoReforma(rRotulo(fonte), estado, null, valores, memoria, erros, avisos, fonte, origemBase);
    }

    private CalculoReforma calcularSimples(Contexto ctx, String nbs, List<ItemConferencia> itens) {
        var rf = ctx.reforma();
        var n = ctx.nota();
        var s = rf.simples();
        LocalDate data = ctx.data();
        var fonte = Fonte.motorSimplesNacional(motores.versaoAppSn());
        var avisos = new ArrayList<String>();
        var faltantes = new ArrayList<String>();
        String opSimpNac = s != null && s.opSimpNac() != null && !s.opSimpNac().isBlank() ? s.opSimpNac()
                : ctx.regime() == Regime.MEI ? "2" : "3";
        if (s == null || vazio(s.cAtivSN())) {
            faltantes.add("Atividade do Simples Nacional (cAtivSN)");
        }
        if (!"2".equals(opSimpNac) && (s == null || vazio(s.regApIBSCBSSN()))) {
            faltantes.add("Regime de apuração do IBS/CBS no Simples (regApIBSCBSSN)");
        }
        if (!"2".equals(opSimpNac) && (s == null || vazio(s.regApTribSN()))) {
            faltantes.add("Regime de apuração dos tributos federais e ISS (regApTribSN)");
        }
        if (!"2".equals(opSimpNac) && (s == null || vazio(s.pCBSSN()) || vazio(s.pIBSSN()))) {
            faltantes.add("Alíquotas efetivas de CBS e IBS do Simples Nacional do período");
        }
        if (!data.isBefore(INICIO_ALIQUOTAS_NOMINAIS) && !faltantes.isEmpty()) {
            itens.add(ItemConferencia.de(GRUPO, "Cálculo da CBS e do IBS (Simples Nacional)").regra(regras.get("RTC-SIMPLES"))
                    .apresentado(valoresDestacados(rf)).esperado("Cálculo pelo motor oficial do Simples Nacional")
                    .status(Status.INFORMACAO_INSUFICIENTE).porque("O motor oficial do Simples Nacional exige estes dados.")
                    .confrontada("Valores destacados de CBS e IBS").build().comFaltantes(faltantes));
            return naoExecutado("Dados insuficientes para o cálculo do Simples Nacional.");
        }

        // Base pelo endpoint oficial da NFS-e
        var corpoBase = new LinkedHashMap<String, Object>();
        corpoBase.put("anoFatoGerador", data.getYear());
        corpoBase.put("opSimpNac", opSimpNac);
        if (s != null && !vazio(s.regApIBSCBSSN())) {
            corpoBase.put("regApIBSCBSSN", s.regApIBSCBSSN());
        }
        corpoBase.put("situacao", "comum");
        corpoBase.put("vServ", n.valorBruto());
        corpoBase.put("vDescIncond", nz(n.descontos()));
        corpoBase.put("vISSQN", nz(n.issDestacado()));
        RespostaMotor rb = motores.regimeRegular().post("/calculadora/base-calculo/base-calculo-unificada-nfse", corpoBase);
        BigDecimal baseSn = rb.sucesso() && rb.corpo() != null && rb.corpo().path("baseSN").isNumber()
                ? rb.corpo().path("baseSN").decimalValue()
                : n.valorBruto().subtract(nz(n.descontos()));
        String origemBase = rb.sucesso() && rb.corpo() != null && rb.corpo().path("baseSN").isNumber()
                ? "Base do Simples Nacional calculada pelo motor oficial (base unificada da NFS-e) = " + reais(baseSn)
                : "Valor do serviço − desconto incondicional = " + reais(baseSn);

        // Alíquotas efetivas no anexo da atividade
        var aliquotas = new LinkedHashMap<String, Object>();
        String anexo = null;
        if (s != null && !vazio(s.cAtivSN())) {
            var at = motores.atividadeSimples(s.cAtivSN(), data);
            if (at.sucesso() && at.corpo() != null) {
                boolean sujeita = at.corpo().path("sujeitaFatorR").asBoolean(false);
                anexo = sujeita && Boolean.TRUE.equals(s.fatorR()) ? at.corpo().path("anexoComFatorR").asString(null)
                        : at.corpo().path("anexoSemFatorR").asString(null);
                if (sujeita) {
                    aliquotas.put("fatorR", Boolean.TRUE.equals(s.fatorR()));
                }
            }
        }
        aliquotas.put("impedimentoSublimite", false);
        if (anexo != null && s != null && !vazio(s.pCBSSN())) {
            aliquotas.put("anexo" + anexo, Map.of("pCBSSN", s.pCBSSN(), "pIBSSN", s.pIBSSN()));
        }

        var item = new LinkedHashMap<String, Object>();
        item.put("numero", 1);
        item.put("cAtivSN", s == null ? null : s.cAtivSN());
        item.put("cClassTrib", rf.cClassTrib());
        item.put("nbs", nbs);
        item.put("baseCalculo", baseSn.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString());
        item.put("tribISSQN", s != null && !vazio(s.tribISSQN()) ? s.tribISSQN() : "1");
        item.put("tpRetISSQN", s != null && !vazio(s.tpRetISSQN()) ? s.tpRetISSQN() : Boolean.TRUE.equals(n.issRetido()) ? "2" : "1");
        var op = new LinkedHashMap<String, Object>();
        op.put("id", UUID.randomUUID().toString().replace("-", ""));
        op.put("versao", "3.0.0");
        op.put("data", data.toString());
        op.put("tpDoc", String.valueOf(TP_DOC_NFSE));
        op.put("opSimpNac", opSimpNac);
        if (s != null && !vazio(s.regApIBSCBSSN())) {
            op.put("regApIBSCBSSN", s.regApIBSCBSSN());
        }
        if (s != null && !vazio(s.regApTribSN())) {
            op.put("regApTribSN", s.regApTribSN());
        }
        op.put("aliquotasEfetivas", aliquotas);
        op.put("itens", List.of(item));

        RespostaMotor r = motores.calcularSimplesNacional(op);
        if (!r.sucesso()) {
            if (data.isBefore(INICIO_ALIQUOTAS_NOMINAIS)) {
                avisos.add("O motor oficial do Simples Nacional só possui regras de cálculo vigentes a partir de 01/01/2027; "
                        + "para fatos geradores anteriores ele recusa o documento. A ferramenta não calcula CBS/IBS do "
                        + "Simples Nacional para esta data.");
            }
            return errosOperacao(itens, rf, r, fonte, avisos);
        }
        JsonNode obj = r.corpo().path("objetos").path(0);
        String estado = obj.path("estadoItem").asString("");
        var erros = errosDoObjeto(obj);
        if (!estado.equals("CALCULADO") && !estado.startsWith("CALCULO")) {
            return resultadoSemCalculo(itens, rf, estado, erros, fonte, avisos);
        }
        JsonNode t = obj.path("tribCalc");
        var valores = new LinkedHashMap<String, String>();
        valores.put("Regime de apuração", r.corpo().path("oper").path("regimeApuracao").asString(""));
        valores.put("Base de cálculo", t.path("vBC").asString());
        valores.put("Alíquota efetiva CBS (%)", t.path("pCBSSN").asString());
        valores.put("CBS", t.path("vCBSSN").asString());
        valores.put("Alíquota efetiva IBS (%)", t.path("pIBSSN").asString());
        valores.put("IBS", t.path("vIBSSN").asString());
        putSe(valores, "CBS pendente/suspensa", t.path("vCBSPendSusp"));
        putSe(valores, "IBS pendente/suspenso", t.path("vIBSPendSusp"));
        var memoria = new LinkedHashMap<String, String>();
        t.path("memoriaCalculo").properties().forEach(e -> memoria.put(e.getKey(), e.getValue().asString()));
        r.corpo().path("resolucaoAliquotas").path("avisos").forEach(a -> avisos.add(a.asString()));

        var rSn = regras.get("RTC-SIMPLES");
        compararValor(itens, rSn, "CBS", rf.cbsDestacada(), dec(t.path("vCBSSN")), fonte, null, estado);
        BigDecimal ibsInformado = rf.ibsUfDestacado() == null && rf.ibsMunDestacado() == null ? null
                : nz(rf.ibsUfDestacado()).add(nz(rf.ibsMunDestacado()));
        compararValor(itens, rSn, "IBS", ibsInformado, dec(t.path("vIBSSN")), fonte, null, estado);
        return new CalculoReforma(rRotulo(fonte), estado, null, valores, memoria, erros, avisos, fonte, origemBase);
    }

    // ======================= Auxiliares =======================

    private Integer municipioIncidenciaIbs(Contexto ctx, List<String> avisos) {
        var n = ctx.nota();
        var rf = ctx.reforma();
        Integer tomador = ctx.req().tomador() != null ? ctx.req().tomador().municipio() : null;
        Integer padrao = n.municipioPrestacao() != null ? n.municipioPrestacao() : n.municipioPrestador();
        if (rf.indicadorOperacao() != null && !rf.indicadorOperacao().isBlank() && rf.nbs() != null) {
            var r = motores.indicadoresOperacao(rf.nbs().replace(".", ""), ctx.data());
            if (r.sucesso() && r.corpo() != null) {
                for (JsonNode i : r.corpo()) {
                    if (rf.indicadorOperacao().equals(i.path("cIndOp").asString())) {
                        int cod = i.path("codigoLocalIncidencia").asInt();
                        Integer escolhido = switch (cod) {
                            case 2 -> tomador;
                            case 3 -> n.municipioPrestador();
                            default -> padrao;
                        };
                        avisos.add("Local de incidência do IBS conforme indicador de operação " + rf.indicadorOperacao()
                                + ": " + i.path("localIncidencia").asString() + ".");
                        if (escolhido != null) {
                            return escolhido;
                        }
                    }
                }
            }
        }
        if (padrao != null) {
            avisos.add("Município usado no cálculo do IBS: " + municipios.descrever(padrao)
                    + (n.municipioPrestacao() != null ? " (local da prestação)." : " (município do prestador)."));
        }
        return padrao;
    }

    private void compararValor(List<ItemConferencia> itens, br.assistentefiscal.basenormativa.Regra regra, String tributo,
            BigDecimal informado, BigDecimal calculado, Fonte fonte, Fundamentacao fundClass, String estado) {
        var b = ItemConferencia.de(GRUPO, tributo + " destacado(a)").regra(regra).fonte(fonte)
                .apresentado(reais(informado)).esperado(reais(calculado) + " (calculado pelo motor oficial"
                        + ("CALCULO_SIMULADO".equals(estado) ? " com alíquotas informadas — cálculo simulado" : "") + ")")
                .confrontada(tributo + " destacado na nota × valor calculado pelo motor oficial")
                .porque("O valor do tributo na nota deve corresponder ao calculado para a classificação e a data informadas.");
        if (fundClass != null) {
            b.fundamentacao(fundClass);
        }
        if (calculado == null) {
            itens.add(b.status(Status.ATENCAO).divergencia("O motor não devolveu este valor.").build());
        } else if (informado == null) {
            itens.add(b.status(Status.INFORMACAO_INSUFICIENTE).faltando(tributo + " destacado(a) na nota").build());
        } else if (iguais(informado, calculado)) {
            itens.add(b.status("CALCULO_SIMULADO".equals(estado) ? Status.ATENCAO : Status.CORRETO)
                    .divergencia("CALCULO_SIMULADO".equals(estado) ? "Valores coincidem, mas o cálculo usou alíquotas informadas (simulado)." : null)
                    .build());
        } else {
            itens.add(b.status(Status.DIVERGENTE).divergencia("Diferença de " + reais(informado.subtract(calculado).abs())
                    + " entre o valor da nota e o calculado pelo motor oficial.").build());
        }
    }

    private CalculoReforma errosOperacao(List<ItemConferencia> itens, ConferenciaRequest.Reforma rf, RespostaMotor r,
            Fonte fonte, List<String> avisos) {
        var erros = new ArrayList<Map<String, String>>();
        if (r.corpo() != null) {
            for (JsonNode e : r.corpo().path("errors")) {
                erros.add(Map.of("codigo", e.path("code").asString(""), "titulo", e.path("title").asString(""), "detalhe",
                        e.path("detail").asString("")));
            }
        }
        boolean naoSuportado = erros.stream().anyMatch(e -> e.get("codigo").equals("VSN-015") || e.get("codigo").equals("REG-028"));
        String detalhe = erros.isEmpty() ? "O motor recusou a operação (HTTP " + r.status() + ")."
                : erros.stream().map(e -> e.get("codigo") + ": " + e.get("detalhe")).reduce((a, b) -> a + " | " + b).orElse("");
        itens.add(ItemConferencia.de(GRUPO, "Cálculo da CBS e do IBS").regra(regras.get("RTC-CALCULO")).fonte(fonte)
                .apresentado(valoresDestacados(rf)).esperado("Cálculo pelo motor oficial")
                .status(naoSuportado ? Status.NAO_SUPORTADO_PELO_MOTOR : r.status() == 422 ? Status.DIVERGENTE : Status.ATENCAO)
                .divergencia("Resposta do motor oficial: " + detalhe)
                .porque("O motor oficial valida os dados da operação antes de calcular.")
                .confrontada("Dados da operação enviados ao motor").build());
        return new CalculoReforma(rRotulo(fonte), naoSuportado ? "NAO_SUPORTADO" : "RECUSADO_PELO_MOTOR", detalhe, Map.of(),
                Map.of(), erros, avisos, fonte, null);
    }

    private CalculoReforma resultadoSemCalculo(List<ItemConferencia> itens, ConferenciaRequest.Reforma rf, String estado,
            List<Map<String, String>> erros, Fonte fonte, List<String> avisos) {
        Status st = switch (estado) {
            case "INCONSISTENCIA_ENTRADA" -> Status.DIVERGENTE;
            case "NAO_IMPLEMENTADO" -> Status.NAO_SUPORTADO_PELO_MOTOR;
            default -> Status.ATENCAO;
        };
        String detalhe = erros.stream().map(e -> e.get("codigo") + ": " + e.get("detalhe")).reduce((a, b) -> a + " | " + b)
                .orElse("Estado devolvido pelo motor: " + estado);
        itens.add(ItemConferencia.de(GRUPO, "Cálculo da CBS e do IBS").regra(regras.get("RTC-CALCULO")).fonte(fonte)
                .apresentado(valoresDestacados(rf)).esperado("Cálculo pelo motor oficial").status(st)
                .divergencia("Resposta do motor oficial: " + detalhe)
                .porque("O motor oficial valida a combinação de NBS, CST, cClassTrib e data antes de calcular.")
                .confrontada("Dados da operação enviados ao motor").build());
        return new CalculoReforma(rRotulo(fonte), estado, detalhe, Map.of(), Map.of(), erros, avisos, fonte, null);
    }

    private CalculoReforma naoExecutadoComItem(List<ItemConferencia> itens, ConferenciaRequest.Reforma rf, String motivo, Status st) {
        itens.add(ItemConferencia.de(GRUPO, "Cálculo da CBS e do IBS").regra(regras.get("RTC-CALCULO"))
                .apresentado(valoresDestacados(rf)).esperado("Cálculo pelo motor oficial").status(st).divergencia(motivo)
                .porque("O cálculo depende do motor oficial e dos dados exigidos por ele.")
                .confrontada("Valores destacados de CBS e IBS").build());
        return naoExecutado(motivo);
    }

    private static CalculoReforma naoExecutado(String motivo) {
        return new CalculoReforma(null, "NAO_EXECUTADO", motivo, Map.of(), Map.of(), List.of(), List.of(), null, null);
    }

    private static List<Map<String, String>> errosDoObjeto(JsonNode obj) {
        var erros = new ArrayList<Map<String, String>>();
        for (JsonNode e : obj.path("erros")) {
            erros.add(Map.of("codigo", e.path("code").asString(""), "titulo", e.path("title").asString(""), "detalhe",
                    e.path("detail").asString("")));
        }
        return erros;
    }

    private Fundamentacao fundamentacaoDaClassificacao(String cClassTrib, LocalDate data) {
        if (cClassTrib == null || cClassTrib.isBlank()) {
            return null;
        }
        try {
            var r = motores.fundamentacoes(data);
            if (r.sucesso() && r.corpo() != null) {
                for (JsonNode f : r.corpo()) {
                    if (cClassTrib.equals(f.path("codigoClassificacaoTributaria").asString())) {
                        return new Fundamentacao("LC 214/2025", f.path("textoCurto").asString("")
                                + " — " + f.path("descricaoClassificacaoTributaria").asString(""), LINK_LC214);
                    }
                }
            }
        } catch (MotorIndisponivelException e) {
            return null;
        }
        return null;
    }

    private static String valoresDestacados(ConferenciaRequest.Reforma rf) {
        if (rf.cbsDestacada() == null && rf.ibsUfDestacado() == null && rf.ibsMunDestacado() == null) {
            return "Valores de CBS/IBS não informados";
        }
        return "CBS " + reais(rf.cbsDestacada()) + " · IBS UF " + reais(rf.ibsUfDestacado()) + " · IBS Mun " + reais(rf.ibsMunDestacado());
    }

    private static void putSe(Map<String, String> m, String k, JsonNode v) {
        if (!v.isMissingNode() && !v.isNull()) {
            m.put(k, v.asString());
        }
    }

    private static BigDecimal dec(JsonNode v) {
        if (v.isMissingNode() || v.isNull()) {
            return null;
        }
        try {
            return new BigDecimal(v.asString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean vazio(String s) {
        return s == null || s.isBlank();
    }

    private static String rRotulo(Fonte f) {
        return f.nome();
    }

    static String formatarNbs(String nbs) {
        if (nbs == null || nbs.length() != 9) {
            return nbs;
        }
        return nbs.charAt(0) + "." + nbs.substring(1, 5) + "." + nbs.substring(5, 7) + "." + nbs.substring(7);
    }
}
