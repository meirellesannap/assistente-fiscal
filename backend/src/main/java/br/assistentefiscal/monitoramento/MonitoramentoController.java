package br.assistentefiscal.monitoramento;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.assistentefiscal.basenormativa.CatalogoRegras;
import br.assistentefiscal.basenormativa.Regra;
import br.assistentefiscal.comum.ErroNegocio;
import br.assistentefiscal.config.AppProperties;

/**
 * Consulta pública do monitoramento e ações de revisão técnica. As ações de revisão exigem o token administrativo
 * (cabeçalho X-Admin-Token), configurado em APP_ADMIN_TOKEN.
 */
@RestController
@RequestMapping("/api")
public class MonitoramentoController {

    private final MonitoramentoService service;
    private final CatalogoRegras regras;
    private final String adminToken;

    public MonitoramentoController(MonitoramentoService service, CatalogoRegras regras, AppProperties props) {
        this.service = service;
        this.regras = regras;
        this.adminToken = props.seguranca().adminToken();
    }

    public record AlteracaoStatus(String status, String responsavel, String observacao) {
    }

    @GetMapping("/monitoramento")
    public Map<String, Object> painel() {
        var estados = service.estados();
        var fontes = new ArrayList<Map<String, Object>>();
        for (var f : service.fontes()) {
            var m = new LinkedHashMap<String, Object>();
            m.put("fonte", f);
            m.put("estado", estados.get(f.id()));
            fontes.add(m);
        }
        var m = new LinkedHashMap<String, Object>();
        m.put("habilitado", service.habilitado());
        m.put("revisaoHabilitada", adminToken != null && !adminToken.isBlank());
        m.put("fontes", fontes);
        m.put("publicacoes", service.publicacoes());
        return m;
    }

    @PostMapping(path = "/admin/monitoramento/verificar", produces = MediaType.APPLICATION_JSON_VALUE)
    public List<Modelos.EstadoFonte> verificar(@RequestHeader(value = "X-Admin-Token", required = false) String token) {
        exigirAdmin(token);
        return service.verificarTodas();
    }

    @PostMapping(path = "/admin/monitoramento/publicacoes/{id}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Modelos.Publicacao alterarStatus(@PathVariable String id, @RequestBody AlteracaoStatus req,
            @RequestHeader(value = "X-Admin-Token", required = false) String token) {
        exigirAdmin(token);
        return service.alterarStatus(id, req.status(), req.responsavel(), req.observacao());
    }

    @PostMapping(path = "/admin/regras/{id}/validacao", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Regra validarRegra(@PathVariable String id, @RequestBody AlteracaoStatus req,
            @RequestHeader(value = "X-Admin-Token", required = false) String token) {
        exigirAdmin(token);
        return regras.registrarValidacao(id, req.status(), req.responsavel(), req.observacao());
    }

    private void exigirAdmin(String token) {
        if (adminToken == null || adminToken.isBlank()) {
            throw new ErroNegocio(HttpStatus.FORBIDDEN,
                    "As ações de revisão técnica estão desabilitadas: configure APP_ADMIN_TOKEN no servidor.");
        }
        if (token == null || !MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8),
                adminToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ErroNegocio(HttpStatus.UNAUTHORIZED, "Token de revisão técnica inválido.");
        }
    }
}
