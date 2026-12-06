package br.assistentefiscal.config;

import java.util.Arrays;
import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Segurança da aplicação.
 *
 * <ul>
 * <li>Sem cadastro individual de usuários. Controle de acesso opcional por credencial única (APP_USUARIO /
 * APP_SENHA), ou por mecanismo corporativo (SSO, VPN, proxy reverso) definido na implantação.</li>
 * <li>Sem sessão no servidor (stateless): nada da consulta fica guardado entre requisições.</li>
 * <li>Cabeçalhos de proteção: CSP, bloqueio de iframe, nosniff, sem referrer.</li>
 * <li>CSRF: as rotas que alteram estado aceitam somente application/json, o que impede envio por formulário de
 * outro site; não há cookies de sessão.</li>
 * </ul>
 */
@Configuration
public class SegurancaConfig {

    static final String CSP = "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; "
            + "img-src 'self' data:; font-src 'self' data:; connect-src 'self'; object-src 'none'; "
            + "base-uri 'self'; form-action 'self'; frame-ancestors 'none'";

    @Bean
    SecurityFilterChain filtro(HttpSecurity http, AppProperties props) throws Exception {
        http.csrf(c -> c.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(r -> r.disable())
                .headers(h -> h
                        .contentSecurityPolicy(c -> c.policyDirectives(CSP))
                        .frameOptions(f -> f.deny())
                        .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)));

        if (props.seguranca().acessoProtegido()) {
            http.authorizeHttpRequests(a -> a.requestMatchers("/actuator/health").permitAll().anyRequest().authenticated())
                    .httpBasic(b -> b.realmName("Assistente Fiscal Inteligente"));
        } else {
            http.authorizeHttpRequests(a -> a.anyRequest().permitAll());
        }
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService usuarios(AppProperties props, PasswordEncoder encoder) {
        var seg = props.seguranca();
        if (!seg.acessoProtegido()) {
            return new InMemoryUserDetailsManager();
        }
        return new InMemoryUserDetailsManager(
                User.withUsername(seg.usuario()).password(encoder.encode(seg.senha())).roles("USUARIO").build());
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(AppProperties props) {
        var origens = props.seguranca().corsOrigens();
        var fonte = new UrlBasedCorsConfigurationSource();
        if (origens != null && !origens.isBlank()) {
            var cfg = new CorsConfiguration();
            cfg.setAllowedOrigins(Arrays.stream(origens.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList());
            cfg.setAllowedMethods(List.of("GET", "POST"));
            cfg.setAllowedHeaders(List.of("Content-Type", "Authorization", "X-Admin-Token"));
            cfg.setAllowCredentials(false);
            fonte.registerCorsConfiguration("/api/**", cfg);
        }
        return fonte;
    }
}
