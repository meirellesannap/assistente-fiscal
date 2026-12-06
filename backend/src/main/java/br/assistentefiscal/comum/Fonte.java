package br.assistentefiscal.comum;

import java.time.OffsetDateTime;

/** Origem de uma informação apresentada ao usuário. */
public record Fonte(String nome, String url, OffsetDateTime consultadoEm, boolean oficial) {

    public static Fonte motorRegimeRegular(String versao) {
        return new Fonte("Calculadora RTC oficial da Receita Federal — Regime Regular" + (versao != null ? " v" + versao : ""),
                "https://github.com/ReceitaFederal/calculadora-rtc-regime-regular", OffsetDateTime.now(), true);
    }

    public static Fonte motorSimplesNacional(String versao) {
        return new Fonte("Calculadora RTC oficial da Receita Federal — Simples Nacional" + (versao != null ? " v" + versao : ""),
                "https://github.com/ReceitaFederal/calculadora-rtc-simples-nacional", OffsetDateTime.now(), true);
    }

    public static Fonte baseOficial(String versaoDb) {
        return new Fonte("Base de dados oficial da Calculadora RTC (tabelas da Receita Federal)" + (versaoDb != null ? " — " + versaoDb : ""),
                "https://github.com/ReceitaFederal/calculadora-rtc-regime-regular/tree/main/flyway/sql", OffsetDateTime.now(), true);
    }
}
