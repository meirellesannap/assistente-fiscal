package br.assistentefiscal.conferencia;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

/**
 * Dados informados pelo analista para conferência de uma nota fiscal de serviço. Usados apenas durante o
 * processamento e descartados em seguida (não há persistência).
 */
public record ConferenciaRequest(@NotNull(message = "Informe os dados do fornecedor") @Valid Fornecedor fornecedor,
        @NotNull(message = "Informe os dados da nota") @Valid Nota nota, @Valid Tomador tomador,
        @Valid Retencoes retencoes, @Valid Reforma reforma) {

    public enum Regime {
        SIMPLES_NACIONAL, MEI, REGIME_REGULAR, NAO_INFORMADO
    }

    public enum Resposta {
        SIM, NAO, NAO_SEI
    }

    public enum NaturezaIrrf {
        PROFISSIONAL, LIMPEZA_MAO_DE_OBRA, COMISSOES, NAO_SUJEITO, NAO_SEI
    }

    public record Fornecedor(
            @NotBlank(message = "Informe o CNPJ do fornecedor") @Size(max = 18, message = "CNPJ muito longo") String cnpj,
            @Size(max = 200) String razaoSocial, Regime regime, Boolean consultarCadastro) {
    }

    public record Nota(@Size(max = 20, message = "Número da nota muito longo") String numero,
            @NotNull(message = "Informe a data de emissão") @PastOrPresent(message = "A data de emissão não pode ser futura") LocalDate dataEmissao,
            LocalDate dataFatoGerador,
            Integer municipioPrestador, @Pattern(regexp = "^[A-Za-z]{2}$", message = "UF inválida") String ufPrestador,
            Integer municipioPrestacao, @Pattern(regexp = "^[A-Za-z]{2}$", message = "UF inválida") String ufPrestacao,
            Integer municipioIncidenciaIss,
            @Pattern(regexp = "^\\d{1,2}\\.\\d{2}$", message = "Código de serviço no formato da LC 116/2003, por exemplo 4.03") String codigoServico,
            @Size(max = 2000) String descricaoServico,
            @NotNull(message = "Informe o valor bruto") @DecimalMin(value = "0.01", message = "O valor bruto deve ser maior que zero") @DecimalMax(value = "9999999999999.99", message = "Valor bruto acima do permitido") BigDecimal valorBruto,
            @DecimalMin(value = "0", message = "Descontos não podem ser negativos") BigDecimal descontos,
            @DecimalMin(value = "0", message = "Deduções não podem ser negativas") BigDecimal deducoes,
            @DecimalMin(value = "0", message = "A base de cálculo não pode ser negativa") BigDecimal baseCalculo,
            @DecimalMin(value = "0", message = "O ISS não pode ser negativo") BigDecimal issDestacado, Boolean issRetido,
            @DecimalMin(value = "0", message = "Alíquota inválida") @DecimalMax(value = "100", message = "Alíquota inválida") BigDecimal aliquotaIss,
            @DecimalMin(value = "0", message = "Valor negativo") BigDecimal irrf,
            @DecimalMin(value = "0", message = "Valor negativo") BigDecimal pis,
            @DecimalMin(value = "0", message = "Valor negativo") BigDecimal cofins,
            @DecimalMin(value = "0", message = "Valor negativo") BigDecimal csll,
            @DecimalMin(value = "0", message = "Valor negativo") BigDecimal inss,
            @DecimalMin(value = "0", message = "Valor negativo") BigDecimal outrasRetencoes,
            @Size(max = 2000) String informacoesComplementares) {

        /** Data que rege a legislação aplicável: a do fato gerador, quando informada; senão, a de emissão. */
        public LocalDate dataReferencia() {
            return dataFatoGerador != null ? dataFatoGerador : dataEmissao;
        }
    }

    public record Tomador(Boolean pessoaJuridica, Integer municipio) {
    }

    /**
     * @param naturezaRendimento código da natureza do rendimento da EFD-Reinf (Tabela 01, grupo 15). Quando informado,
     *        define a sujeição ao IRRF e à CSRF que não tenham sido informadas diretamente.
     */
    public record Retencoes(NaturezaIrrf naturezaIrrf, Resposta sujeitoCsrf, Resposta cessaoMaoDeObra,
            @DecimalMin(value = "0", message = "Alíquota inválida") @DecimalMax(value = "100", message = "Alíquota inválida") BigDecimal aliquotaIssMunicipal,
            @Pattern(regexp = "^(\\d{5})?$", message = "A natureza do rendimento tem 5 dígitos") String naturezaRendimento) {

        public Retencoes(NaturezaIrrf naturezaIrrf, Resposta sujeitoCsrf, Resposta cessaoMaoDeObra, BigDecimal aliquotaIssMunicipal) {
            this(naturezaIrrf, sujeitoCsrf, cessaoMaoDeObra, aliquotaIssMunicipal, null);
        }
    }

    public record Reforma(@Pattern(regexp = "^[0-9.]{0,12}$", message = "NBS inválida") String nbs,
            @Pattern(regexp = "^(\\d{3})?$", message = "O CST tem 3 dígitos") String cst,
            @Pattern(regexp = "^(\\d{6})?$", message = "A cClassTrib tem 6 dígitos") String cClassTrib,
            @Pattern(regexp = "^(\\d{6})?$", message = "O indicador de operação tem 6 dígitos") String indicadorOperacao,
            @DecimalMin(value = "0", message = "Valor negativo") BigDecimal cbsDestacada,
            @DecimalMin(value = "0", message = "Valor negativo") BigDecimal ibsUfDestacado,
            @DecimalMin(value = "0", message = "Valor negativo") BigDecimal ibsMunDestacado,
            @DecimalMin(value = "0", message = "Valor negativo") BigDecimal pisOperacao,
            @DecimalMin(value = "0", message = "Valor negativo") BigDecimal cofinsOperacao,
            @Valid AliquotasNominais aliquotasNominais, @Valid Simples simples) {
    }

    public record AliquotasNominais(@DecimalMin(value = "0") @DecimalMax(value = "100") BigDecimal cbs,
            @DecimalMin(value = "0") @DecimalMax(value = "100") BigDecimal ibsEstadual,
            @DecimalMin(value = "0") @DecimalMax(value = "100") BigDecimal ibsMunicipal) {
    }

    /** Dados do Simples Nacional exigidos pelo motor oficial do Simples (NFS-e). */
    public record Simples(@Pattern(regexp = "^[1-4]?$", message = "Opção pelo Simples inválida") String opSimpNac,
            @Pattern(regexp = "^[1-3]?$", message = "Regime de apuração inválido") String regApIBSCBSSN,
            @Pattern(regexp = "^[1-3]?$", message = "Regime de apuração inválido") String regApTribSN,
            @Pattern(regexp = "^\\d{0,2}$", message = "Atividade inválida") String cAtivSN, Boolean fatorR,
            @Pattern(regexp = "^(\\d{1,3}(\\.\\d{1,6})?)?$", message = "Alíquota efetiva inválida") String pCBSSN,
            @Pattern(regexp = "^(\\d{1,3}(\\.\\d{1,6})?)?$", message = "Alíquota efetiva inválida") String pIBSSN,
            @Pattern(regexp = "^[1-4]?$", message = "Tributação do ISSQN inválida") String tribISSQN,
            @Pattern(regexp = "^[1-3]?$", message = "Retenção do ISSQN inválida") String tpRetISSQN) {
    }
}
