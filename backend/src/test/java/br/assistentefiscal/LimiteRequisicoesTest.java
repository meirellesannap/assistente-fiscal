package br.assistentefiscal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Proteção contra abuso quando a ferramenta é publicada sem login. */
@SpringBootTest
@AutoConfigureMockMvc
class LimiteRequisicoesTest {

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        var dir = Files.createTempDirectory("af-limite");
        r.add("app.monitoramento.diretorio", dir::toString);
        r.add("app.monitoramento.habilitado", () -> "false");
        r.add("app.limite.por-minuto", () -> "5");
        r.add("spring.datasource.url", () -> "jdbc:sqlite:file:" + dir.resolve("x.db") + "?mode=ro");
    }

    @Autowired
    MockMvc mvc;

    @Test
    void bloqueiaExcessoPorIpESemAfetarOutroIp() throws Exception {
        for (int i = 0; i < 5; i++) {
            mvc.perform(get("/api/legislacao").with(r -> { r.setRemoteAddr("203.0.113.7"); return r; })).andExpect(status().isOk());
        }
        mvc.perform(get("/api/legislacao").with(r -> { r.setRemoteAddr("203.0.113.7"); return r; }))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.erro").value("MUITAS_REQUISICOES"));
        mvc.perform(get("/api/legislacao").with(r -> { r.setRemoteAddr("203.0.113.8"); return r; })).andExpect(status().isOk());
        // Atrás do proxy local, vale o IP encaminhado; um X-Forwarded-For de fora não é aceito
        mvc.perform(get("/api/legislacao").with(r -> { r.setRemoteAddr("127.0.0.1"); return r; })
                .header("X-Forwarded-For", "198.51.100.1")).andExpect(status().isOk());
        mvc.perform(get("/api/legislacao").with(r -> { r.setRemoteAddr("203.0.113.7"); return r; })
                .header("X-Forwarded-For", "198.51.100.99")).andExpect(status().isTooManyRequests());
        // A página em si não é limitada
        mvc.perform(get("/actuator/health").with(r -> { r.setRemoteAddr("203.0.113.7"); return r; }))
                .andExpect(r -> org.junit.jupiter.api.Assertions.assertNotEquals(429, r.getResponse().getStatus()));
    }
}
