package br.assistentefiscal.motor;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;

/**
 * Chamadas tipadas aos motores oficiais. Apenas endpoints existentes nos contratos oficiais (OpenAPI dos motores)
 * são usados aqui.
 */
@Service
public class MotoresService {

    static final String DA = "/calculadora/dados-abertos";

    private final ClienteMotor rr;
    private final ClienteMotor sn;
    private volatile JsonNode versaoRr;
    private volatile JsonNode versaoSn;
    private volatile Instant versaoLidaEm = Instant.EPOCH;

    public MotoresService(@Qualifier(MotoresConfig.REGIME_REGULAR) ClienteMotor rr,
            @Qualifier(MotoresConfig.SIMPLES_NACIONAL) ClienteMotor sn) {
        this.rr = rr;
        this.sn = sn;
    }

    public ClienteMotor regimeRegular() {
        return rr;
    }

    public ClienteMotor simplesNacional() {
        return sn;
    }

    // ---- Versões / disponibilidade ----

    public record StatusMotor(String nome, boolean disponivel, JsonNode versao) {
    }

    public StatusMotor statusRegimeRegular() {
        try {
            var r = rr.get(DA + "/versao", null);
            if (r.sucesso()) {
                versaoRr = r.corpo();
            }
            return new StatusMotor(rr.nome(), r.sucesso(), r.corpo());
        } catch (MotorIndisponivelException e) {
            return new StatusMotor(rr.nome(), false, null);
        }
    }

    public StatusMotor statusSimplesNacional() {
        try {
            var r = sn.get("/versao", null);
            if (r.sucesso()) {
                versaoSn = r.corpo();
            }
            return new StatusMotor(sn.nome(), r.sucesso(), r.corpo());
        } catch (MotorIndisponivelException e) {
            return new StatusMotor(sn.nome(), false, null);
        }
    }

    /** Versão do motor do regime regular (cache de 10 minutos), para citar a fonte nos resultados. */
    public String versaoAppRr() {
        atualizarVersoesSeNecessario();
        return versaoRr == null ? null : versaoRr.path("versaoApp").asString(null);
    }

    public String versaoDbRr() {
        atualizarVersoesSeNecessario();
        return versaoRr == null ? null : versaoRr.path("versaoDb").asString(null);
    }

    public String versaoAppSn() {
        atualizarVersoesSeNecessario();
        return versaoSn == null ? null : versaoSn.path("versaoApp").asString(null);
    }

    private void atualizarVersoesSeNecessario() {
        if (Duration.between(versaoLidaEm, Instant.now()).toMinutes() >= 10 || versaoRr == null) {
            versaoLidaEm = Instant.now();
            statusRegimeRegular();
            statusSimplesNacional();
        }
    }

    // ---- Dados abertos (motor do regime regular) ----

    public RespostaMotor nbs(String nbs, LocalDate data) {
        return rr.get(DA + "/nbs", Map.of("nbs", nbs, "data", data.toString()));
    }

    public RespostaMotor listaNbs(LocalDate data) {
        return rr.get(DA + "/nbs/lista", Map.of("data", data.toString()));
    }

    public RespostaMotor ncm(String ncm, LocalDate data) {
        return rr.get(DA + "/ncm", Map.of("ncm", ncm, "data", data.toString()));
    }

    public RespostaMotor situacoesTributarias(LocalDate data, String siglaDfe) {
        return rr.get(DA + "/situacoes-tributarias/cbs-ibs",
                siglaDfe == null ? Map.of("data", data.toString()) : Map.of("data", data.toString(), "siglaDfe", siglaDfe));
    }

    public RespostaMotor classificacao(String cClassTrib, LocalDate data) {
        return rr.get(DA + "/classificacoes-tributarias/cbs-ibs/class-trib/" + soDigitos(cClassTrib),
                Map.of("data", data.toString()));
    }

    public RespostaMotor fundamentacoes(LocalDate data) {
        return rr.get(DA + "/fundamentacoes-legais", Map.of("data", data.toString()));
    }

    public RespostaMotor ufs() {
        return rr.get(DA + "/ufs", null);
    }

    public RespostaMotor municipios(String siglaUf) {
        return rr.get(DA + "/ufs/municipios", Map.of("siglaUf", siglaUf));
    }

    public RespostaMotor aliquotaUniao(LocalDate data) {
        return rr.get(DA + "/aliquota-uniao", Map.of("data", data.toString()));
    }

    public RespostaMotor aliquotaUf(int codigoUf, LocalDate data) {
        return rr.get(DA + "/aliquota-uf", Map.of("codigoUf", codigoUf, "data", data.toString()));
    }

    public RespostaMotor aliquotaMunicipio(long codigoMunicipio, LocalDate data) {
        return rr.get(DA + "/aliquota-municipio", Map.of("codigoMunicipio", codigoMunicipio, "data", data.toString()));
    }

    // ---- NFS-e (motor do regime regular) ----

    public RespostaMotor classificacoesNfsePorNbs(String nbs, LocalDate data) {
        return rr.get("/calculadora/nfse/situacoes-classificacoes-tributarias", Map.of("nbs", nbs, "data", data.toString()));
    }

    public RespostaMotor indicadoresOperacao(String nbs, LocalDate data) {
        return rr.get("/calculadora/nfse/indicador-operacao",
                Map.of("dataOcorrenciaFatoGerador", data.toString(), "nbs", nbs));
    }

    public RespostaMotor descricaoErro(String codigo) {
        return rr.get("/calculadora/observabilidade/erros", Map.of("codigo", codigo));
    }

    // ---- Cálculo ----

    public RespostaMotor calcularRegimeRegular(Object operacao) {
        return rr.post("/calculadora/observabilidade/regime-geral", operacao);
    }

    public RespostaMotor calcularSimplesNacional(Object operacao) {
        return sn.post("/calculadora/observabilidade/simples-nacional/nao-assistido", operacao);
    }

    public RespostaMotor atividadesSimples(LocalDate data, String tpDoc) {
        return sn.get("/calculadora/simples-nacional/atividades",
                tpDoc == null ? Map.of("data", data.toString()) : Map.of("data", data.toString(), "tpDoc", tpDoc));
    }

    public RespostaMotor atividadeSimples(String codigo, LocalDate data) {
        return sn.get("/calculadora/simples-nacional/atividades/" + soDigitos(codigo), Map.of("data", data.toString()));
    }

    static String soDigitos(String s) {
        return s == null ? "" : s.replaceAll("\\D", "");
    }
}
