package br.assistentefiscal.conferencia;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class ConferenciaController {

    private final ConferenciaService service;

    public ConferenciaController(ConferenciaService service) {
        this.service = service;
    }

    /** Conferência de uma nota fiscal de serviço. Somente JSON (protege contra envio por formulário de outro site). */
    @PostMapping(path = "/conferencia", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResultadoConferencia conferir(@Valid @RequestBody ConferenciaRequest req) {
        return service.conferir(req);
    }
}
