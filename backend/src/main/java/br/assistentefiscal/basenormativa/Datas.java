package br.assistentefiscal.basenormativa;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** Utilitários de data no formato brasileiro. */
public final class Datas {

    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private Datas() {
    }

    public static String br(String iso) {
        if (iso == null || iso.isBlank()) {
            return "";
        }
        try {
            return LocalDate.parse(iso.substring(0, 10)).format(BR);
        } catch (RuntimeException e) {
            return iso;
        }
    }

    public static String br(LocalDate data) {
        return data == null ? "" : data.format(BR);
    }

    /** Verifica se a data está dentro da vigência [inicio, fim] (fim opcional). */
    public static boolean vigente(LocalDate data, String inicio, String fim) {
        if (inicio != null && data.isBefore(LocalDate.parse(inicio))) {
            return false;
        }
        return fim == null || !data.isAfter(LocalDate.parse(fim));
    }
}
