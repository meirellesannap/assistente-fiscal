package br.assistentefiscal.consulta;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import br.assistentefiscal.basenormativa.BaseOficialRepository;
import br.assistentefiscal.basenormativa.CatalogoLegislacao;
import br.assistentefiscal.basenormativa.CatalogoRegras;
import br.assistentefiscal.basenormativa.TabelaLocalIss;
import br.assistentefiscal.cnpj.CnpjService;
import br.assistentefiscal.comum.ErroNegocio;
import br.assistentefiscal.comum.Fonte;
import br.assistentefiscal.motor.MotoresService;
import br.assistentefiscal.motor.RespostaMotor;
import jakarta.validation.constraints.Pattern;
import tools.jackson.databind.JsonNode;

/** Consultas pontuais: cadastro (CNPJ), tabelas oficiais (serviços, NBS, NCM, CST, cClassTrib), alíquotas e legislação. */
@RestController
@RequestMapping("/api")
@Validated
public class ConsultaController {

    private final MotoresService motores;
    private final BaseOficialRepository base;
    private final CnpjService cnpj;
    private final CatalogoLegislacao legislacao;
    private final CatalogoRegras regras;
    private final TabelaLocalIss localIss;
    private final CnaeService cnae;
    private final br.assistentefiscal.basenormativa.CatalogoNaturezasRendimento naturezas;

    public ConsultaController(MotoresService motores, BaseOficialRepository base, CnpjService cnpj,
            CatalogoLegislacao legislacao, CatalogoRegras regras, TabelaLocalIss localIss, CnaeService cnae,
            br.assistentefiscal.basenormativa.CatalogoNaturezasRendimento naturezas) {
        this.naturezas = naturezas;
        this.motores = motores;
        this.base = base;
        this.cnpj = cnpj;
        this.legislacao = legislacao;
        this.regras = regras;
        this.localIss = localIss;
        this.cnae = cnae;
    }

    private static LocalDate hoje(LocalDate d) {
        return d == null ? LocalDate.now() : d;
    }

    private Fonte fonteMotor() {
        return Fonte.motorRegimeRegular(motores.versaoAppRr());
    }

    private Fonte fonteBase() {
        return Fonte.baseOficial(base.versao().map(BaseOficialRepository.VersaoBase::versao).orElse(null));
    }

    /** Converte a resposta do motor: 404 vira mensagem clara; outros erros, 502. */
    private JsonNode exigir(RespostaMotor r, String naoEncontrado) {
        if (r.naoEncontrado()) {
            throw new ErroNegocio(HttpStatus.NOT_FOUND, naoEncontrado);
        }
        if (r.status() == 400 || r.status() == 422) {
            String detalhe = r.corpo() != null ? r.corpo().path("detail").asString("") : "";
            throw new ErroNegocio(HttpStatus.BAD_REQUEST, "O motor oficial recusou a consulta. " + detalhe);
        }
        if (!r.sucesso()) {
            throw new ErroNegocio(HttpStatus.BAD_GATEWAY, "O motor oficial retornou um erro técnico.");
        }
        return r.corpo();
    }

    // ---------------- Cadastro ----------------

    @GetMapping("/cnpj/{cnpj}")
    public CnpjService.ResultadoConsulta consultarCnpj(@PathVariable("cnpj") String documento) {
        return cnpj.consultar(documento);
    }

    @GetMapping("/consulta/cnae/{codigo}")
    public CnaeService.ResultadoCnae consultarCnae(
            @PathVariable("codigo") @Pattern(regexp = "^[0-9./-]{4,10}$", message = "Código CNAE inválido") String codigo) {
        return cnae.consultar(codigo);
    }

    // ---------------- Serviços da LC 116/2003 ----------------

    @GetMapping("/consulta/servicos")
    public RespostaConsulta servicos(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        var d = hoje(data);
        return RespostaConsulta.normativa(base.listarServicos(d), fonteBase(), d.toString(), null);
    }

    @GetMapping("/consulta/servicos/{codigo}")
    public RespostaConsulta servico(
            @PathVariable @Pattern(regexp = "^\\d{1,2}(\\.\\d{2})?$", message = "Use o formato do subitem, por exemplo 4.03") String codigo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        var d = hoje(data);
        var s = base.buscarServico(normalizarSubitem(codigo), d).orElseThrow(() -> new ErroNegocio(HttpStatus.NOT_FOUND,
                "Subitem " + codigo + " não encontrado na lista da LC 116/2003 vigente em " + d + "."));
        var dados = new LinkedHashMap<String, Object>();
        dados.put("servico", s);
        dados.put("nbsRelacionadas", base.nbsDoServico(s.codigo(), d));
        var avisos = new ArrayList<String>();
        localIss.excecaoPara(s.codigo()).ifPresentOrElse(e -> {
            dados.put("localIncidenciaIss", Map.of("regra", "Exceção — LC 116/2003, art. 3º, inciso " + e.inciso(),
                    "local", e.local(), "questionado", e.questionado()));
            if (e.questionado()) {
                avisos.add("O inciso " + e.inciso() + " do art. 3º da LC 116/2003 foi questionado no STF (ADI 5835). "
                        + "Verifique a situação atual antes de concluir o local de incidência.");
            }
        }, () -> dados.put("localIncidenciaIss", Map.of("regra", "Regra geral — LC 116/2003, art. 3º, caput", "local",
                "estabelecimento do prestador (ou, na falta, seu domicílio)", "questionado", false)));
        boolean issTomador = localIss.tomadorResponsavel(s.codigo());
        dados.put("tomadorResponsavelPelaLc116", issTomador);
        var retencoes = new LinkedHashMap<String, Object>();
        retencoes.put("iss", issTomador
                ? "Retido pelo tomador pessoa jurídica (LC 116/2003, art. 6º, § 2º, II)"
                : "Sem retenção obrigatória pela LC 116/2003; a lei do município pode prever retenção");
        retencoes.put("naturezas", naturezas.sugestoes(s.codigo()).stream().map(nt -> resumoNatureza(nt, d)).toList());
        naturezas.observacaoServico(s.codigo()).ifPresent(o -> retencoes.put("observacaoNatureza", o));
        retencoes.put("inss", "11% se o serviço for prestado mediante cessão de mão de obra ou empreitada (Lei 8.212/1991, art. 31)");
        retencoes.put("simples", "Prestador optante do Simples Nacional: sem retenção de IRRF e de CSLL/COFINS/PIS");
        dados.put("retencoes", retencoes);
        avisos.add("O local de incidência e a responsabilidade do tomador acima foram cadastrados pela equipe e aguardam "
                + "validação técnica. A legislação do município também pode prever retenção em outras hipóteses.");
        return new RespostaConsulta("NORMATIVA", dados,
                List.of(fonteBase(), new Fonte("LC 116/2003", "https://www.planalto.gov.br/ccivil_03/leis/lcp/lcp116.htm", null, true)),
                d.toString(), avisos);
    }

    /** Natureza do rendimento com os tributos retidos (Tabela 01 da EFD-Reinf) e as alíquotas cadastradas. */
    Map<String, Object> resumoNatureza(br.assistentefiscal.basenormativa.CatalogoNaturezasRendimento.Natureza nt, LocalDate d) {
        var m = new LinkedHashMap<String, Object>();
        m.put("codigo", nt.codigo());
        m.put("descricao", nt.descricao());
        if (nt.observacao() != null) {
            m.put("observacao", nt.observacao());
        }
        var csrf = regras.get("CSRF-SUJEICAO").aliquotas();
        boolean posExtincao = !d.isBefore(LocalDate.of(2027, 1, 1));
        var lista = new ArrayList<Map<String, String>>();
        for (String t : nt.tributos()) {
            String aliquota = switch (t) {
                case "IR" -> nt.categoriaIrrf() == null ? "alíquota não cadastrada"
                        : pctBr(regras.get(switch (nt.categoriaIrrf()) {
                            case "PROFISSIONAL" -> "IRRF-PROFISSIONAL";
                            case "LIMPEZA_MAO_DE_OBRA" -> "IRRF-LIMPEZA-MAO-DE-OBRA";
                            default -> "IRRF-COMISSOES";
                        }).aliquota());
                case "CSLL" -> pctBr(csrf.get("csll"));
                case "COFINS" -> posExtincao ? "extinta a partir de 01/01/2027" : pctBr(csrf.get("cofins"));
                case "PIS/Pasep" -> posExtincao ? "extinto a partir de 01/01/2027" : pctBr(csrf.get("pis"));
                default -> "";
            };
            lista.add(Map.of("tributo", t.equals("IR") ? "IRRF" : t, "aliquota", aliquota));
        }
        m.put("retencoes", lista);
        return m;
    }

    private static String pctBr(java.math.BigDecimal v) {
        return v.stripTrailingZeros().toPlainString().replace('.', ',') + "%";
    }

    @GetMapping("/consulta/naturezas-rendimento")
    public RespostaConsulta naturezasRendimento(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        var d = hoje(data);
        var dados = new LinkedHashMap<String, Object>();
        dados.put("naturezas", naturezas.listar().stream().map(nt -> resumoNatureza(nt, d)).toList());
        dados.put("servicos", base.listarServicos(d).stream().filter(sv -> !naturezas.sugestoes(sv.codigo()).isEmpty())
                .collect(java.util.stream.Collectors.toMap(sv -> sv.codigo(),
                        sv -> naturezas.sugestoes(sv.codigo()).stream().map(nt -> nt.codigo()).toList(), (a, b) -> a,
                        LinkedHashMap::new)));
        return new RespostaConsulta("NORMATIVA", dados, List.of(naturezas.fonte()), d.toString(),
                List.of(naturezas.observacao()));
    }

    static String normalizarSubitem(String codigo) {
        return codigo.replaceFirst("^0+(\\d)", "$1");
    }

    // ---------------- NBS ----------------

    @GetMapping("/consulta/nbs")
    public RespostaConsulta listaNbs(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        var d = hoje(data);
        return RespostaConsulta.normativa(exigir(motores.listaNbs(d), "Lista de NBS indisponível."), fonteMotor(),
                d.toString(), null);
    }

    @GetMapping("/consulta/nbs/{nbs}")
    public RespostaConsulta nbs(
            @PathVariable @Pattern(regexp = "^[0-9.]{9,12}$", message = "A NBS tem 9 dígitos, por exemplo 1.2301.21.00") String nbs,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        var d = hoje(data);
        String codigo = nbs.replace(".", "");
        var dados = new LinkedHashMap<String, Object>();
        dados.put("codigo", codigo);
        dados.put("nbs", exigir(motores.nbs(codigo, d), "NBS " + nbs + " não encontrada ou fora de vigência em " + d + "."));
        var cls = motores.classificacoesNfsePorNbs(codigo, d);
        dados.put("classificacoesNfse", cls.sucesso() ? cls.corpo() : List.of());
        var ind = motores.indicadoresOperacao(codigo, d);
        dados.put("indicadoresOperacao", ind.sucesso() ? ind.corpo() : List.of());
        dados.put("servicosLc116", base.servicosDaNbs(codigo, d));
        return new RespostaConsulta("NORMATIVA", dados, List.of(fonteMotor(), fonteBase()), d.toString(), List.of());
    }

    // ---------------- NCM ----------------

    @GetMapping("/consulta/ncm/{ncm}")
    public RespostaConsulta ncm(
            @PathVariable @Pattern(regexp = "^[0-9.]{8,10}$", message = "O NCM tem 8 dígitos") String ncm,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        var d = hoje(data);
        String codigo = ncm.replace(".", "");
        return RespostaConsulta.normativa(
                exigir(motores.ncm(codigo, d), "NCM " + ncm + " não encontrado ou fora de vigência em " + d + "."),
                fonteMotor(), d.toString(), null);
    }

    // ---------------- CST e cClassTrib ----------------

    @GetMapping("/consulta/cst")
    public RespostaConsulta cst(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
            @RequestParam(required = false) String siglaDfe) {
        var d = hoje(data);
        return RespostaConsulta.normativa(exigir(motores.situacoesTributarias(d, siglaDfe), "Tabela de CST indisponível."),
                fonteMotor(), d.toString(), null);
    }

    @GetMapping("/consulta/cclasstrib/{codigo}")
    public RespostaConsulta cClassTrib(
            @PathVariable @Pattern(regexp = "^\\d{6}$", message = "A cClassTrib tem 6 dígitos") String codigo,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        var d = hoje(data);
        var dados = new LinkedHashMap<String, Object>();
        dados.put("classificacao", exigir(motores.classificacao(codigo, d),
                "cClassTrib " + codigo + " não encontrada ou fora de vigência em " + d + "."));
        var fund = motores.fundamentacoes(d);
        if (fund.sucesso() && fund.corpo() != null) {
            for (JsonNode f : fund.corpo()) {
                if (codigo.equals(f.path("codigoClassificacaoTributaria").asString())) {
                    dados.put("fundamentacao", f);
                    break;
                }
            }
        }
        return RespostaConsulta.normativa(dados, fonteMotor(), d.toString(), null);
    }

    @GetMapping("/consulta/fundamentacoes")
    public RespostaConsulta fundamentacoes(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        var d = hoje(data);
        return RespostaConsulta.normativa(exigir(motores.fundamentacoes(d), "Fundamentações indisponíveis."), fonteMotor(),
                d.toString(), null);
    }

    @GetMapping("/consulta/lc116-nbs")
    public RespostaConsulta correlacao(@RequestParam String servico, @RequestParam String nbs,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        var d = hoje(data);
        return RespostaConsulta.normativa(base.classificacoes(normalizarSubitem(servico), nbs.replace(".", ""), d),
                fonteBase(), d.toString(), null);
    }

    // ---------------- Municípios e alíquotas ----------------

    @GetMapping("/consulta/ufs")
    public JsonNode ufs() {
        return exigir(motores.ufs(), "Lista de UFs indisponível.");
    }

    @GetMapping("/consulta/municipios")
    public JsonNode municipios(@RequestParam @Pattern(regexp = "^[A-Za-z]{2}$", message = "UF inválida") String uf) {
        return exigir(motores.municipios(uf.toUpperCase()), "UF não encontrada.");
    }

    @GetMapping("/consulta/aliquotas")
    public RespostaConsulta aliquotas(@RequestParam long municipio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        var d = hoje(data);
        int uf = (int) (municipio / 100000);
        var dados = new LinkedHashMap<String, Object>();
        dados.put("cbs", valorAliquota(motores.aliquotaUniao(d)));
        dados.put("ibsEstadual", valorAliquota(motores.aliquotaUf(uf, d)));
        dados.put("ibsMunicipal", valorAliquota(motores.aliquotaMunicipio(municipio, d)));
        var avisos = new ArrayList<String>();
        if (dados.values().stream().anyMatch(v -> v == null)) {
            avisos.add("Não há alíquota de referência cadastrada na base oficial para esta data. A partir de 2027 as "
                    + "alíquotas devem ser informadas (alíquotas nominais) conforme publicação oficial.");
        }
        avisos.add("A alíquota do ISS não consta de base nacional: verifique a legislação do município.");
        return RespostaConsulta.normativa(dados, fonteMotor(), d.toString(), avisos);
    }

    private static Object valorAliquota(RespostaMotor r) {
        return r.sucesso() && r.corpo() != null ? r.corpo().path("aliquotaReferencia").decimalValue() : null;
    }

    // ---------------- Simples Nacional ----------------

    @GetMapping("/consulta/simples/atividades")
    public RespostaConsulta atividadesSimples(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
            @RequestParam(required = false, defaultValue = "91") String tpDoc) {
        var d = hoje(data);
        return RespostaConsulta.normativa(exigir(motores.atividadesSimples(d, tpDoc), "Atividades indisponíveis."),
                Fonte.motorSimplesNacional(motores.versaoAppSn()), d.toString(), null);
    }

    // ---------------- Legislação e regras ----------------

    @GetMapping("/legislacao")
    public Map<String, Object> legislacao(@RequestParam(required = false) String termo,
            @RequestParam(required = false) String tributo, @RequestParam(required = false) String assunto) {
        return Map.of("observacao", legislacao.observacao(), "versaoCatalogo", legislacao.versao(), "atos",
                legislacao.pesquisar(termo, tributo, assunto));
    }

    @GetMapping("/regras")
    public Map<String, Object> regras() {
        return Map.of("versaoCatalogo", regras.versaoCatalogo(), "regras", regras.todas());
    }
}
