package br.assistentefiscal.consulta;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.assistentefiscal.basenormativa.BaseOficialRepository;
import br.assistentefiscal.basenormativa.CatalogoLegislacao;
import br.assistentefiscal.basenormativa.CatalogoRegras;
import br.assistentefiscal.comum.ErroNegocio;
import br.assistentefiscal.comum.Fonte;
import br.assistentefiscal.config.AppProperties;
import br.assistentefiscal.motor.MotoresService;
import br.assistentefiscal.motor.MunicipiosService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Situação da aplicação (versões dos motores e bases), cronograma da transição e simulação direta pelo motor. */
@RestController
@RequestMapping("/api")
public class StatusController {

    private final MotoresService motores;
    private final BaseOficialRepository base;
    private final CatalogoRegras regras;
    private final CatalogoLegislacao legislacao;
    private final MunicipiosService municipios;
    private final AppProperties props;
    private final JsonNode transicao;

    public StatusController(MotoresService motores, BaseOficialRepository base, CatalogoRegras regras,
            CatalogoLegislacao legislacao, MunicipiosService municipios, AppProperties props, ObjectMapper json)
            throws IOException {
        this.motores = motores;
        this.base = base;
        this.regras = regras;
        this.legislacao = legislacao;
        this.municipios = municipios;
        this.props = props;
        try (InputStream in = new ClassPathResource("basenormativa/transicao.json").getInputStream()) {
            this.transicao = json.readTree(in);
        }
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        var m = new LinkedHashMap<String, Object>();
        m.put("aplicacao", Map.of("nome", "Assistente Fiscal Inteligente", "versao", "1.0.0"));
        m.put("motorRegimeRegular", motores.statusRegimeRegular());
        m.put("motorSimplesNacional", motores.statusSimplesNacional());
        Object versaoBase;
        try {
            versaoBase = base.versao().orElse(null);
        } catch (RuntimeException e) {
            versaoBase = null;
        }
        m.put("baseOficial", versaoBase);
        m.put("catalogoRegras", regras.versaoCatalogo());
        m.put("catalogoLegislacao", legislacao.versao());
        m.put("consultaCnpj", props.cnpj().provedor());
        m.put("acessoProtegido", props.seguranca().acessoProtegido());
        return m;
    }

    @GetMapping("/reforma/transicao")
    public JsonNode transicao() {
        return transicao;
    }

    public record SimulacaoRequest(@NotNull(message = "Informe a data") LocalDate data,
            @NotNull(message = "Informe o município") Integer municipio,
            @Pattern(regexp = "^[0-9.]{9,12}$", message = "NBS inválida") String nbs,
            @Pattern(regexp = "^\\d{8}$", message = "NCM inválido") String ncm,
            @NotNull(message = "Informe o CST") @Pattern(regexp = "^\\d{3}$", message = "O CST tem 3 dígitos") String cst,
            @NotNull(message = "Informe a cClassTrib") @Pattern(regexp = "^\\d{6}$", message = "A cClassTrib tem 6 dígitos") String cClassTrib,
            @NotNull(message = "Informe a base de cálculo") @DecimalMin(value = "0.01", message = "Base inválida") java.math.BigDecimal baseCalculo,
            Integer tpDoc, java.math.BigDecimal aliquotaCbs, java.math.BigDecimal aliquotaIbsEstadual,
            java.math.BigDecimal aliquotaIbsMunicipal) {
    }

    /** Simulação pontual de CBS/IBS diretamente no motor oficial do regime regular. */
    @PostMapping(path = "/reforma/simular", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> simular(@Valid @RequestBody SimulacaoRequest req) {
        if ((req.nbs() == null || req.nbs().isBlank()) && (req.ncm() == null || req.ncm().isBlank())) {
            throw new ErroNegocio(HttpStatus.BAD_REQUEST, "Informe a NBS (serviço) ou o NCM (bem).");
        }
        var item = new LinkedHashMap<String, Object>();
        item.put("numero", 1);
        if (req.nbs() != null && !req.nbs().isBlank()) {
            item.put("nbs", req.nbs().replace(".", ""));
        }
        if (req.ncm() != null && !req.ncm().isBlank()) {
            item.put("ncm", req.ncm());
        }
        item.put("cst", req.cst());
        item.put("cClassTrib", req.cClassTrib());
        item.put("baseCalculo", req.baseCalculo());
        if (!req.data().isBefore(LocalDate.of(2027, 1, 1))) {
            if (req.aliquotaCbs() == null || req.aliquotaIbsEstadual() == null || req.aliquotaIbsMunicipal() == null) {
                throw new ErroNegocio(HttpStatus.BAD_REQUEST, "A partir de 2027 informe as alíquotas nominais de CBS, IBS "
                        + "estadual e IBS municipal: a base oficial ainda não traz alíquotas de referência para esse período.");
            }
            item.put("aliquotasNominais", Map.of("cbs", req.aliquotaCbs(), "ibsEstadual", req.aliquotaIbsEstadual(),
                    "ibsMunicipal", req.aliquotaIbsMunicipal()));
        }
        var op = new LinkedHashMap<String, Object>();
        op.put("id", UUID.randomUUID().toString().replace("-", ""));
        op.put("versao", "1.0.0");
        op.put("dhFatoGerador", req.data() + "T12:00:00-03:00");
        op.put("municipio", req.municipio());
        municipios.siglaUf(req.municipio()).ifPresent(uf -> op.put("uf", uf));
        op.put("tpDoc", req.tpDoc() != null ? req.tpDoc() : (item.containsKey("nbs") ? 91 : 55));
        op.put("itens", List.of(item));
        var r = motores.calcularRegimeRegular(op);
        var m = new LinkedHashMap<String, Object>();
        m.put("tipoInformacao", "CONCLUSAO");
        m.put("httpStatus", r.status());
        m.put("resposta", r.corpo());
        m.put("simulado", r.avisoDadosSimulados() != null);
        m.put("fonte", Fonte.motorRegimeRegular(motores.versaoAppRr()));
        return m;
    }
}
