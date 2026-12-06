package br.assistentefiscal.motor;

/** O motor oficial não respondeu (fora do ar, tempo esgotado ou erro técnico). */
public class MotorIndisponivelException extends RuntimeException {

    public MotorIndisponivelException(String motor, Throwable causa) {
        super("O motor oficial (" + motor + ") não está respondendo no momento.", causa);
    }
}
