package br.assistentefiscal.conferencia;

/** Resultado de cada verificação da conferência. */
public enum Status {
    CORRETO("Correto"),
    DIVERGENTE("Divergente"),
    ATENCAO("Atenção"),
    NAO_APLICAVEL("Não aplicável"),
    INFORMACAO_INSUFICIENTE("Informação insuficiente"),
    NAO_SUPORTADO_PELO_MOTOR("Não suportado pelo motor");

    private final String rotulo;

    Status(String rotulo) {
        this.rotulo = rotulo;
    }

    public String rotulo() {
        return rotulo;
    }
}
