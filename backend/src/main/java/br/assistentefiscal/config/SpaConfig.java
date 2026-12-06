package br.assistentefiscal.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Encaminha as rotas da interface (React Router) para o index.html servido em /static. */
@Controller
public class SpaConfig {

    @GetMapping({ "/", "/conferencia", "/consulta", "/consulta/**", "/reforma", "/legislacao", "/atualizacoes",
            "/sobre" })
    public String index() {
        return "forward:/index.html";
    }
}
