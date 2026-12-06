package br.assistentefiscal.motor;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.assistentefiscal.config.AppProperties;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class MotoresConfig {

    public static final String REGIME_REGULAR = "motorRegimeRegular";
    public static final String SIMPLES_NACIONAL = "motorSimplesNacional";

    @Bean(REGIME_REGULAR)
    @Qualifier(REGIME_REGULAR)
    ClienteMotor motorRegimeRegular(AppProperties props, ObjectMapper json) {
        var m = props.motores();
        return new ClienteMotor("Calculadora RTC — Regime Regular", m.regimeRegular().url(), m.timeoutSegundos(), json);
    }

    @Bean(SIMPLES_NACIONAL)
    @Qualifier(SIMPLES_NACIONAL)
    ClienteMotor motorSimplesNacional(AppProperties props, ObjectMapper json) {
        var m = props.motores();
        return new ClienteMotor("Calculadora RTC — Simples Nacional", m.simplesNacional().url(), m.timeoutSegundos(), json);
    }
}
