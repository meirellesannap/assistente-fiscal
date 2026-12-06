package br.assistentefiscal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import br.assistentefiscal.motor.MotoresService;
import tools.jackson.databind.ObjectMapper;

/**
 * Testes de integração com os motores oficiais em execução e a base oficial gerada pelo Flyway.
 * <p>
 * Executar com {@code mvn -Pintegracao verify} (ou {@code scripts/testar-integracao.sh}), com os motores no ar.
 * Endereços configuráveis por MOTOR_REGIME_REGULAR_URL, MOTOR_SIMPLES_NACIONAL_URL e BASE_OFICIAL_ARQUIVO.
 * Todos os dados de entrada são fictícios.
 */
@Tag("integracao")
@SpringBootTest
@AutoConfigureMockMvc
class MotoresOficiaisIT {

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        var dir = Files.createTempDirectory("af-it");
        r.add("app.monitoramento.diretorio", dir::toString);
        r.add("app.monitoramento.habilitado", () -> "false");
        r.add("app.cnpj.provedor", () -> "desabilitado");
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    MotoresService motores;
    @Autowired
    ObjectMapper json;

    private static String recurso(String nome) throws Exception {
        return new ClassPathResource("integracao/" + nome).getContentAsString(StandardCharsets.UTF_8);
    }

    /** Exemplo oficial de docs/exemplos.md do repositório calculadora-rtc-regime-regular. */
    @Test
    void exemploOficialDoRegimeRegular() throws Exception {
        var operacao = json.readTree(recurso("exemplo-oficial-regime-regular.json"));
        var r = motores.calcularRegimeRegular(operacao);
        assertThat(r.status()).isEqualTo(200);
        var objetos = r.corpo().path("objetos");
        var item3 = objetos.get(2);
        assertThat(item3.path("estadoItem").asString()).isEqualTo("CALCULO_SIMULADO");
        assertThat(item3.at("/tribCalc/IBSCBS/gIBSCBS/gCBS/vCBS").asString()).isEqualTo("42.24");
        assertThat(item3.at("/tribCalc/IBSCBS/gIBSCBS/vIBS").asString()).isEqualTo("0.48");
        var item4 = objetos.get(3);
        assertThat(item4.path("estadoItem").asString()).isEqualTo("INCONSISTENCIA_ENTRADA");
        assertThat(item4.at("/erros/0/code").asString()).isEqualTo("REG-011");
        assertThat(r.corpo().at("/total/tribCalc/IBSCBSTot/gCBS/vCBS").asString()).isEqualTo("56.76");
        assertThat(r.corpo().at("/total/tribCalc/ISTot/vIS").asString()).isEqualTo("15.00");
        assertThat(r.avisoDadosSimulados()).isNotBlank();
    }

    @Test
    void statusInformaVersoesDosMotores() throws Exception {
        mvc.perform(get("/api/status")).andExpect(status().isOk())
                .andExpect(jsonPath("$.motorRegimeRegular.disponivel").value(true))
                .andExpect(jsonPath("$.motorSimplesNacional.disponivel").value(true));
    }

    @Test
    void conferenciaRegimeRegular2026() throws Exception {
        mvc.perform(post("/api/conferencia").contentType(MediaType.APPLICATION_JSON).content(recurso("conferencia-rr-2026.json")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.calculoReforma.estado").value("CALCULADO"))
                .andExpect(jsonPath("$.calculoReforma.valores['Base de cálculo']").value("950.00"))
                .andExpect(jsonPath("$.calculoReforma.valores['CBS']").value("3.42"))
                .andExpect(jsonPath("$.calculoReforma.valores['IBS estadual']").value("0.38"))
                .andExpect(jsonPath("$.resumo.porStatus.DIVERGENTE").value(0));
        // CBS destacada com R$ 0,02 a menos que o calculado pelo motor oficial → DIVERGENTE
        mvc.perform(post("/api/conferencia").contentType(MediaType.APPLICATION_JSON)
                .content(recurso("conferencia-rr-2026.json").replace("\"cbsDestacada\":3.42", "\"cbsDestacada\":3.40")))
                .andExpect(jsonPath("$.itens[?(@.informacao=~/CBS destacad.*/)].status").value(Matchers.hasItem("DIVERGENTE")));
    }

    @Test
    void conferenciaRegimeRegular2027ComAliquotasInformadasESimulada() throws Exception {
        mvc.perform(post("/api/conferencia").contentType(MediaType.APPLICATION_JSON).content(recurso("conferencia-rr-2027.json")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.calculoReforma.estado").value("CALCULO_SIMULADO"))
                .andExpect(jsonPath("$.calculoReforma.valores['CBS']").value("33.44"));
    }

    @Test
    void conferenciaSimplesNacional2027() throws Exception {
        mvc.perform(post("/api/conferencia").contentType(MediaType.APPLICATION_JSON).content(recurso("conferencia-sn-2027.json")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.calculoReforma.estado").value("CALCULADO"))
                .andExpect(jsonPath("$.calculoReforma.valores['Regime de apuração']").value("SN_PLENO"))
                .andExpect(jsonPath("$.calculoReforma.valores['CBS']").value("22.20"));
    }

    @Test
    void simplesNacionalAntesDe2027NaoESuportadoPeloMotor() throws Exception {
        mvc.perform(post("/api/conferencia").contentType(MediaType.APPLICATION_JSON).content(recurso("conferencia-sn-2026.json")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[?(@.status=='NAO_SUPORTADO_PELO_MOTOR')]").isNotEmpty())
                .andExpect(jsonPath("$.itens[?(@.informacao=~/IRRF.*/)].status").value(Matchers.hasItem("DIVERGENTE")));
    }

    @Test
    void consultasNormativasNaBaseENoMotor() throws Exception {
        mvc.perform(get("/api/consulta/servicos/4.03")).andExpect(status().isOk())
                .andExpect(jsonPath("$.dados.servico.codigo").value("4.03"));
        mvc.perform(get("/api/consulta/cclasstrib/200029")).andExpect(status().isOk())
                .andExpect(jsonPath("$.tipoInformacao").value("NORMATIVA"));
        mvc.perform(get("/api/consulta/nbs/123012100")).andExpect(status().isOk());
        mvc.perform(get("/api/consulta/cclasstrib/999999")).andExpect(status().is4xxClientError());
    }
}
