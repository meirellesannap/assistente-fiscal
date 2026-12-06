package br.assistentefiscal.comum;

import org.springframework.http.HttpStatus;

/** Erro com mensagem compreensível, destinada ao usuário final. */
public class ErroNegocio extends RuntimeException {

    private final HttpStatus status;

    public ErroNegocio(HttpStatus status, String mensagem) {
        super(mensagem);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
