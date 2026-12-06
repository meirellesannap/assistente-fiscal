package br.assistentefiscal;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Controle de acesso opcional por credencial única (APP_USUARIO / APP_SENHA). */
@SpringBootTest
@AutoConfigureMockMvc
class AcessoProtegidoTest {

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        var dir = Files.createTempDirectory("af-acesso");
        r.add("app.monitoramento.diretorio", dir::toString);
        r.add("app.monitoramento.habilitado", () -> "false");
        r.add("app.seguranca.usuario", () -> "equipe");
        r.add("app.seguranca.senha", () -> "senha-de-teste");
        r.add("spring.datasource.url", () -> "jdbc:sqlite:file:" + dir.resolve("x.db") + "?mode=ro");
    }

    @Autowired
    MockMvc mvc;

    @Test
    void exigeCredencialQuandoConfigurado() throws Exception {
        mvc.perform(get("/api/legislacao")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/legislacao").with(httpBasic("equipe", "errada"))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/legislacao").with(httpBasic("equipe", "senha-de-teste"))).andExpect(status().isOk());
        // Verificação de saúde fica pública (sem a base de teste ela responde 503, mas nunca 401)
        mvc.perform(get("/actuator/health")).andExpect(r -> org.junit.jupiter.api.Assertions
                .assertNotEquals(401, r.getResponse().getStatus()));
    }
}
