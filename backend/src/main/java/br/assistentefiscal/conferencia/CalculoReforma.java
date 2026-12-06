package br.assistentefiscal.conferencia;

import java.util.List;
import java.util.Map;

import br.assistentefiscal.comum.Fonte;

/**
 * Resultado do cálculo da CBS/IBS pelo motor oficial, apresentado durante a consulta (não é armazenado).
 *
 * @param estado      estado devolvido pelo motor (CALCULADO, CALCULO_SIMULADO, INCONSISTENCIA_ENTRADA,
 *                    NAO_IMPLEMENTADO, FALHA_TECNICA) ou NAO_EXECUTADO
 * @param valores     valores calculados (base, alíquotas, reduções, tributos), como texto formatado pelo motor
 * @param memoria     memória de cálculo devolvida pelo motor, quando houver
 * @param errosMotor  erros de validação devolvidos pelo motor (código, título, detalhe)
 */
public record CalculoReforma(String motor, String estado, String motivo, Map<String, String> valores,
        Map<String, String> memoria, List<Map<String, String>> errosMotor, List<String> avisos, Fonte fonte,
        String baseCalculoOrigem) {
}
