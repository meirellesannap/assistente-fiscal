package br.assistentefiscal.motor;

import tools.jackson.databind.JsonNode;

/**
 * Resposta bruta de um motor oficial: status HTTP, corpo JSON e o aviso de dados simulados (cabeçalho
 * x-warning-dados-simulados), quando houver.
 */
public record RespostaMotor(int status, JsonNode corpo, String avisoDadosSimulados) {

    public boolean sucesso() {
        return status >= 200 && status < 300;
    }

    public boolean naoEncontrado() {
        return status == 404;
    }
}
