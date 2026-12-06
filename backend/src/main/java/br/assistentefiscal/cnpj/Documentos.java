package br.assistentefiscal.cnpj;

import java.util.Locale;

/**
 * Validação de CNPJ (numérico e alfanumérico) e CPF.
 *
 * <p>CNPJ alfanumérico: as 12 primeiras posições podem ter letras e números; os 2 dígitos verificadores continuam
 * numéricos. Cada caractere vale (código ASCII − 48), e o cálculo do módulo 11 é o mesmo do CNPJ numérico.
 */
public final class Documentos {

    private static final int[] PESOS_CNPJ_1 = { 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2 };
    private static final int[] PESOS_CNPJ_2 = { 6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2 };

    private Documentos() {
    }

    /** Remove máscara (pontos, barra, hífen, espaços) e converte letras para maiúsculas. */
    public static String limparCnpj(String cnpj) {
        return cnpj == null ? "" : cnpj.replaceAll("[\\s./-]", "").toUpperCase(Locale.ROOT);
    }

    public static boolean cnpjValido(String entrada) {
        String c = limparCnpj(entrada);
        if (!c.matches("[0-9A-Z]{12}[0-9]{2}")) {
            return false;
        }
        if (c.chars().distinct().count() == 1) {
            return false;
        }
        int dv1 = dv(c.substring(0, 12), PESOS_CNPJ_1);
        int dv2 = dv(c.substring(0, 12) + dv1, PESOS_CNPJ_2);
        return c.charAt(12) - '0' == dv1 && c.charAt(13) - '0' == dv2;
    }

    private static int dv(String base, int[] pesos) {
        int soma = 0;
        for (int i = 0; i < base.length(); i++) {
            soma += (base.charAt(i) - 48) * pesos[i];
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }

    public static String formatarCnpj(String entrada) {
        String c = limparCnpj(entrada);
        if (c.length() != 14) {
            return entrada;
        }
        return c.substring(0, 2) + "." + c.substring(2, 5) + "." + c.substring(5, 8) + "/" + c.substring(8, 12) + "-"
                + c.substring(12);
    }

    public static boolean cnpjNumerico(String entrada) {
        return limparCnpj(entrada).matches("\\d{14}");
    }

    public static boolean cpfValido(String entrada) {
        String c = entrada == null ? "" : entrada.replaceAll("\\D", "");
        if (c.length() != 11 || c.chars().distinct().count() == 1) {
            return false;
        }
        for (int t = 9; t < 11; t++) {
            int soma = 0;
            for (int i = 0; i < t; i++) {
                soma += (c.charAt(i) - '0') * (t + 1 - i);
            }
            int d = (soma * 10) % 11 % 10;
            if (c.charAt(t) - '0' != d) {
                return false;
            }
        }
        return true;
    }
}
