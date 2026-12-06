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
