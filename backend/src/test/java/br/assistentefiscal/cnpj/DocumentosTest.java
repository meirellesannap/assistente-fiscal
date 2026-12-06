package br.assistentefiscal.cnpj;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DocumentosTest {

    @Test
    void cnpjNumericoValidoComESemMascara() {
        assertTrue(Documentos.cnpjValido("11.222.333/0001-81"));
        assertTrue(Documentos.cnpjValido("11222333000181"));
    }

    @Test
    void cnpjAlfanumericoDoExemploOficialDaReceita() {
        // Exemplo divulgado pela Receita Federal para o CNPJ alfanumérico
        assertTrue(Documentos.cnpjValido("12.ABC.345/01DE-35"));
        assertTrue(Documentos.cnpjValido("12abc34501de35"), "letras minúsculas são aceitas e convertidas");
        assertFalse(Documentos.cnpjValido("12.ABC.345/01DE-36"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "123", "11.222.333/0001-82", "00000000000000", "11111111111111", "1122233300018A",
            "11.222.333/0001-8" })
    void cnpjsInvalidos(String cnpj) {
        assertFalse(Documentos.cnpjValido(cnpj));
    }

    @Test
    void formataCnpj() {
        assertEquals("11.222.333/0001-81", Documentos.formatarCnpj("11222333000181"));
        assertEquals("12.ABC.345/01DE-35", Documentos.formatarCnpj("12abc34501de35"));
    }

    @Test
    void cpf() {
        assertTrue(Documentos.cpfValido("529.982.247-25"));
        assertFalse(Documentos.cpfValido("529.982.247-24"));
        assertFalse(Documentos.cpfValido("111.111.111-11"));
    }
}
