package br.assistentefiscal.cnpj;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import br.assistentefiscal.TestesHttp;
import br.assistentefiscal.TestesHttp.Resposta;
import tools.jackson.databind.json.JsonMapper;

/** Provedor de CNPJ contra um servidor local que imita o formato da BrasilAPI (dados fictícios). */
class CnpjServiceTest {

    private TestesHttp http;
    private CnpjService service;

    @BeforeEach
    void iniciar() throws Exception {
        http = new TestesHttp();
        service = new CnpjService(new ProvedorCnpj("Teste", http.url(), "http://exemplo", 5, JsonMapper.builder().build()));
    }

    @AfterEach
    void encerrar() {
        http.close();
    }

    @Test
    void converteDadosSemPresumirCamposAusentes() {
        http.responder(Resposta.json(200, """
                {"cnpj":"11222333000181","razao_social":"EMPRESA FICTICIA DE TESTES LTDA","nome_fantasia":"",
                 "descricao_situacao_cadastral":"ATIVA","data_situacao_cadastral":"2005-11-03",
                 "cnae_fiscal":8630503,"cnae_fiscal_descricao":"Atividade médica ambulatorial restrita a consultas",
                 "cnaes_secundarios":[{"codigo":0,"descricao":""},{"codigo":8640202,"descricao":"Laboratórios clínicos"}],
                 "municipio":"VITORIA","uf":"ES","codigo_municipio_ibge":3205309,
                 "opcao_pelo_simples":false,"data_opcao_pelo_simples":null,"opcao_pelo_mei":null}
                """));
        var r = service.consultar("11.222.333/0001-81");
        assertEquals(CnpjService.Situacao.ENCONTRADO, r.situacao());
        assertEquals("/11222333000181", http.ultimoCaminho());
        var d = r.dados();
        assertEquals("EMPRESA FICTICIA DE TESTES LTDA", d.razaoSocial());
        assertNull(d.nomeFantasia(), "texto vazio vira nulo");
        assertEquals("8630-5/03", d.cnaePrincipal().codigo());
        assertEquals(1, d.cnaesSecundarios().size(), "CNAE secundário 0 é descartado");
        assertEquals(Boolean.FALSE, d.opcaoSimples());
        assertNull(d.opcaoMei(), "campo nulo na fonte não é presumido");
        assertEquals(3205309, d.codigoMunicipioIbge());
        assertFalse(d.fonte().oficial(), "redistribuição de dados abertos não é marcada como consulta oficial direta");
        assertTrue(d.aviso().contains("defasagens"));
    }

    @Test
    void trazSituacaoCadastralCompletaERegimeTributarioPorAno() {
        http.responder(Resposta.json(200, """
                {"cnpj":"11222333000181","razao_social":"EMPRESA FICTICIA DE TESTES LTDA",
                 "descricao_situacao_cadastral":"ATIVA","descricao_motivo_situacao_cadastral":"SEM MOTIVO",
                 "data_inicio_atividade":"2005-11-03","descricao_identificador_matriz_filial":"MATRIZ",
                 "capital_social":150000.5,"descricao_tipo_de_logradouro":"RUA","logradouro":"DAS FLORES",
                 "numero":"100","complemento":"","bairro":"CENTRO","cep":"29000000",
                 "opcao_pelo_simples":false,"data_exclusao_do_simples":"2019-12-31",
                 "regime_tributario":[
                   {"ano":2022,"forma_de_tributacao":"LUCRO PRESUMIDO","quantidade_de_escrituracoes":1,"cnpj_da_scp":null},
                   {"ano":2024,"forma_de_tributacao":"LUCRO REAL","quantidade_de_escrituracoes":1,"cnpj_da_scp":null},
                   {"ano":2024,"forma_de_tributacao":"LUCRO PRESUMIDO","quantidade_de_escrituracoes":1,"cnpj_da_scp":"99888777000166"}],
                 "qsa":[{"nome_socio":"FULANO FICTICIO","qualificacao_socio":"Sócio-Administrador","data_entrada_sociedade":"2005-11-03"}]}
                """));
        var d = service.consultar("11222333000181").dados();
        assertNull(d.motivoSituacaoCadastral(), "'SEM MOTIVO' não é exibido");
        assertEquals("2005-11-03", d.dataInicioAtividade());
        assertEquals("MATRIZ", d.matrizFilial());
        assertEquals(new java.math.BigDecimal("150000.5"), d.capitalSocial());
        assertEquals("RUA DAS FLORES, 100, CENTRO", d.endereco());
        assertEquals("2019-12-31", d.dataExclusaoSimples());
        assertEquals(2, d.regimesTributarios().size(), "escrituração de SCP é descartada");
        assertEquals(2024, d.regimesTributarios().get(0).ano(), "ano mais recente primeiro");
        assertEquals("LUCRO REAL", d.regimesTributarios().get(0).formaTributacao());
        assertEquals("FULANO FICTICIO", d.socios().get(0).nome());
    }

    @Test
    void regimeTributarioEmFormatoDeTextoESemCampos() {
        http.responder(Resposta.json(200, """
                {"razao_social":"X","regime_tributario":["LUCRO PRESUMIDO (2023)"]}
                """));
        var d = service.consultar("11222333000181").dados();
        assertEquals(2023, d.regimesTributarios().get(0).ano());
        assertEquals("LUCRO PRESUMIDO", d.regimesTributarios().get(0).formaTributacao());
        assertTrue(d.socios().isEmpty());
        assertNull(d.capitalSocial());
        assertNull(d.endereco());
    }

    @Test
    void cnpjNaoEncontrado() {
        http.responder(Resposta.json(404, "{\"message\":\"not found\"}"));
        assertEquals(CnpjService.Situacao.NAO_ENCONTRADO, service.consultar("11222333000181").situacao());
    }

    @Test
    void fonteIndisponivelPermitePreenchimentoManual() {
        http.responder(Resposta.json(503, "{}"));
        var r = service.consultar("11222333000181");
        assertEquals(CnpjService.Situacao.FONTE_INDISPONIVEL, r.situacao());
        assertNull(r.dados());
        assertTrue(r.mensagem().contains("manualmente"));
    }

    @Test
    void cnpjInvalidoNaoConsultaAFonte() {
        var r = service.consultar("11.222.333/0001-00");
        assertEquals(CnpjService.Situacao.CNPJ_INVALIDO, r.situacao());
        assertNull(http.ultimoCaminho());
    }

    @Test
    void consultaDesabilitada() {
        var s = new CnpjService((ProvedorCnpj) null);
        assertEquals(CnpjService.Situacao.CONSULTA_DESABILITADA, s.consultar("11222333000181").situacao());
    }
}
