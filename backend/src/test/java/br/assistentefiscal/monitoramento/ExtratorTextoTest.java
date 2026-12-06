package br.assistentefiscal.monitoramento;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

class ExtratorTextoTest {

    @Test
    void removeScriptsEstilosEMarcacao() {
        String html = "<html><head><style>p{}</style><script>var x=1;</script></head><body><p>Art. 1&ordm; Esta Lei"
                + "&nbsp;institui</p><!-- c --><p>o IBS &amp; a CBS.</p></body></html>";
        String t = ExtratorTexto.htmlParaTexto(html);
        assertEquals("Art. 1º Esta Lei institui\no IBS & a CBS.", t);
    }

    @Test
    void detectaCharsetPeloCabecalhoOuPelaMeta() {
        assertEquals("ISO-8859-1", ExtratorTexto.detectarCharset("text/html; charset=ISO-8859-1", new byte[0]).name());
        byte[] corpo = "<meta http-equiv=\"Content-Type\" content=\"text/html; charset=windows-1252\">".getBytes(StandardCharsets.US_ASCII);
        assertEquals("windows-1252", ExtratorTexto.detectarCharset(null, corpo).name());
        assertEquals(StandardCharsets.UTF_8, ExtratorTexto.detectarCharset(null, "<p>x</p>".getBytes()));
    }

    @Test
    void diferencaTributosEDatas() {
        var d = ExtratorTexto.diferenca("Art. 1\nArt. 2 texto antigo\nArt. 3",
                "Art. 1\nArt. 2 nova alíquota da CBS a partir de 1º de janeiro de 2027\nArt. 3\nArt. 4 vigência em 01/07/2027");
        assertEquals(2, d.incluidas().size());
        assertEquals(List.of("Art. 2 texto antigo"), d.removidas());
        var trib = ExtratorTexto.tributosCitados(d.incluidas());
        assertTrue(trib.contains("CBS"));
        assertTrue(trib.contains("alíquota"));
        assertFalse(trib.contains("IBS"));
        var datas = ExtratorTexto.datasCitadas(d.incluidas());
        assertTrue(datas.contains("1º de janeiro de 2027"));
        assertTrue(datas.contains("01/07/2027"));
    }

    @Test
    void hashEstavel() {
        assertEquals(ExtratorTexto.sha256("abc"), ExtratorTexto.sha256("abc"));
        assertFalse(ExtratorTexto.sha256("abc").equals(ExtratorTexto.sha256("abd")));
    }
}
