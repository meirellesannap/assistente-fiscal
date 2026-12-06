package br.assistentefiscal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Testes da API sem os motores (apontados para uma porta sem serviço): validação, cabeçalhos de segurança, resposta
 * a indisponibilidade, privacidade (nada gravado, nada registrado em log) e controle de acesso administrativo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ApiTest {

    static Path dir;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        dir = Files.createTempDirectory("af-teste");
        r.add("app.monitoramento.diretorio", dir::toString);
        r.add("app.monitoramento.habilitado", () -> "false");
        r.add("app.motores.regime-regular.url", () -> "http://127.0.0.1:9/api");
        r.add("app.motores.simples-nacional.url", () -> "http://127.0.0.1:9/api");
        r.add("app.cnpj.provedor", () -> "desabilitado");
        r.add("app.seguranca.admin-token", () -> "token-de-teste");
        r.add("spring.datasource.url", () -> "jdbc:sqlite:file:" + dir.resolve("inexistente.db") + "?mode=ro");
    }

    @Autowired
    MockMvc mvc;

    static final String NOTA_FICTICIA = """
            {"fornecedor":{"cnpj":"11.222.333/0001-81","regime":"REGIME_REGULAR"},
             "nota":{"dataEmissao":"2026-11-10","codigoServico":"4.03","valorBruto":1234.56,"issDestacado":61.73,
                     "aliquotaIss":5,"baseCalculo":1234.56,"municipioPrestador":3205309,"municipioIncidenciaIss":3205309,
                     "informacoesComplementares":"TEXTO-SIGILOSO-DE-TESTE"},
             "retencoes":{"naturezaIrrf":"PROFISSIONAL","sujeitoCsrf":"SIM"},
             "reforma":{"nbs":"123012100","cst":"200","cClassTrib":"200029"}}
            """;

    @Test
    void cabecalhosDeSegurancaESemCache() throws Exception {
        mvc.perform(get("/api/legislacao")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().exists("Content-Security-Policy"));
    }

    @Test
    void conferenciaAceitaSomenteJson() throws Exception {
        mvc.perform(post("/api/conferencia").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(post("/api/conferencia").contentType(MediaType.APPLICATION_FORM_URLENCODED).content("a=b"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void validacaoComMensagensCompreensiveis() throws Exception {
        mvc.perform(post("/api/conferencia").contentType(MediaType.APPLICATION_JSON).content("""
                {"fornecedor":{"cnpj":""},"nota":{"dataEmissao":"2099-01-01","valorBruto":-5,"codigoServico":"403"}}
                """)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.erro").value("DADOS_INVALIDOS"))
                .andExpect(jsonPath("$.campos[?(@.campo=='nota.valorBruto')].mensagem").value("O valor bruto deve ser maior que zero"))
                .andExpect(jsonPath("$.campos[?(@.campo=='nota.dataEmissao')].mensagem").value("A data de emissão não pode ser futura"))
                .andExpect(jsonPath("$.campos[?(@.campo=='fornecedor.cnpj')]").exists())
                .andExpect(jsonPath("$.campos[?(@.campo=='nota.codigoServico')]").exists());
        mvc.perform(post("/api/conferencia").contentType(MediaType.APPLICATION_JSON).content("{\"nota\":{\"dataEmissao\":\"10/11/2026\"}}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.erro").value("FORMATO_INVALIDO"));
    }

    @Test
    void motoresIndisponiveisNaoDerrubamAConferenciaENadaEGravadoOuRegistrado(CapturedOutput saida) throws Exception {
        var antes = listar(dir);
        mvc.perform(post("/api/conferencia").contentType(MediaType.APPLICATION_JSON).content(NOTA_FICTICIA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.avisoPrivacidade").exists())
                .andExpect(jsonPath("$.itens[?(@.grupo=='Reforma Tributária (CBS/IBS)')].status").value(org.hamcrest.Matchers.hasItem("ATENCAO")))
                .andExpect(jsonPath("$.cadastroFornecedor.situacao").value("CONSULTA_DESABILITADA"));
        // Nenhum arquivo novo com dados da consulta
        assertThat(listar(dir)).isEqualTo(antes);
        // Nenhum dado da nota nos logs
        assertThat(saida.getAll()).doesNotContain("11222333000181").doesNotContain("11.222.333/0001-81")
                .doesNotContain("1234.56").doesNotContain("TEXTO-SIGILOSO-DE-TESTE");
    }

    @Test
    void consultaComMotorForaDoArRetorna503Claro() throws Exception {
        mvc.perform(get("/api/consulta/cclasstrib/200029")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.erro").value("MOTOR_INDISPONIVEL"));
    }

    @Test
    void parametroInvalidoNaConsulta() throws Exception {
        mvc.perform(get("/api/consulta/cclasstrib/abc")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/consulta/servicos/4-03")).andExpect(status().isBadRequest());
    }

    @Test
    void pesquisaDeLegislacao() throws Exception {
        mvc.perform(get("/api/legislacao").param("termo", "214")).andExpect(status().isOk())
                .andExpect(jsonPath("$.atos[0].id").value("LC-214-2025"));
        mvc.perform(get("/api/legislacao").param("termo", "10833")).andExpect(jsonPath("$.atos[0].id").value("LEI-10833-2003"));
        mvc.perform(get("/api/legislacao").param("tributo", "ISS")).andExpect(jsonPath("$.atos.length()").value(org.hamcrest.Matchers.greaterThan(2)));
    }

    @Test
    void regrasExpostasComStatusDeValidacao() throws Exception {
        mvc.perform(get("/api/regras")).andExpect(status().isOk())
                .andExpect(jsonPath("$.regras[?(@.id=='ISS-LISTA')].statusValidacao").value("PENDENTE_VALIDACAO"))
                .andExpect(jsonPath("$.regras[?(@.id=='RTC-CALCULO')].statusValidacao").value("OFICIAL"));
    }

    @Test
    void acoesDeRevisaoExigemToken() throws Exception {
        mvc.perform(post("/api/admin/regras/IRRF-COMISSOES/validacao").contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"VALIDADA\",\"responsavel\":\"X\"}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/regras/IRRF-COMISSOES/validacao").header("X-Admin-Token", "errado")
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"VALIDADA\",\"responsavel\":\"X\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/regras/RTC-CALCULO/validacao").header("X-Admin-Token", "token-de-teste")
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"VALIDADA\",\"responsavel\":\"X\"}"))
                .andExpect(status().is4xxClientError());
        mvc.perform(post("/api/admin/regras/IRRF-COMISSOES/validacao").header("X-Admin-Token", "token-de-teste")
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"EM_ANALISE\",\"responsavel\":\"Especialista\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statusValidacao").value("EM_ANALISE"));
    }

    @Test
    void painelDeMonitoramentoPublico() throws Exception {
        mvc.perform(get("/api/monitoramento")).andExpect(status().isOk())
                .andExpect(jsonPath("$.fontes.length()").value(org.hamcrest.Matchers.greaterThan(5)))
                .andExpect(jsonPath("$.revisaoHabilitada").value(true));
    }

    private static java.util.List<String> listar(Path d) throws Exception {
        try (var s = Files.walk(d)) {
            return s.map(p -> d.relativize(p).toString()).filter(p -> !p.startsWith("regras-estado")).sorted().toList();
        }
    }
}
