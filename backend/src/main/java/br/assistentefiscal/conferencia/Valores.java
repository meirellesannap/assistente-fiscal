package br.assistentefiscal.conferencia;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/** Operações monetárias e formatação em padrão brasileiro. */
public final class Valores {

    /** Tolerância para diferenças de arredondamento (R$ 0,01). */
    public static final BigDecimal TOLERANCIA = new BigDecimal("0.01");
    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final Locale BR = Locale.of("pt", "BR");

    private Valores() {
    }

    public static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    public static BigDecimal percentual(BigDecimal base, BigDecimal aliquotaPercentual) {
        return base.multiply(aliquotaPercentual).divide(CEM, 2, RoundingMode.HALF_UP);
    }

    public static boolean iguais(BigDecimal a, BigDecimal b) {
        return nz(a).subtract(nz(b)).abs().compareTo(TOLERANCIA) <= 0;
    }

    public static String reais(BigDecimal v) {
        if (v == null) {
            return "Não informado";
        }
        var f = NumberFormat.getCurrencyInstance(BR);
        return f.format(v).replace(' ', ' ');
    }

    public static String pct(BigDecimal v) {
        if (v == null) {
            return "Não informada";
        }
        var f = NumberFormat.getNumberInstance(BR);
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(4);
        return f.format(v) + "%";
    }
}
