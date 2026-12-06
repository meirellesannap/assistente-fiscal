package br.assistentefiscal.config;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Limite simples de requisições por endereço IP, por minuto, para proteger a ferramenta quando publicada sem login.
 * Contadores ficam só em memória (o IP não é gravado nem registrado em log) e são zerados a cada minuto.
 * O IP do cabeçalho X-Forwarded-For só é considerado quando a requisição vem do proxy local (HTTPS na mesma máquina).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class LimiteRequisicoesFilter extends OncePerRequestFilter {

    private final int limiteGeral;
    private final int limiteCalculo;
    private final ConcurrentHashMap<String, AtomicInteger> geral = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicInteger> calculo = new ConcurrentHashMap<>();
    private volatile long minutoAtual = System.currentTimeMillis() / 60_000;

    public LimiteRequisicoesFilter(@Value("${app.limite.por-minuto:120}") int limiteGeral,
            @Value("${app.limite.calculos-por-minuto:30}") int limiteCalculo) {
        this.limiteGeral = limiteGeral;
        this.limiteCalculo = limiteCalculo;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest req) {
        return limiteGeral <= 0 || !req.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        long minuto = System.currentTimeMillis() / 60_000;
        if (minuto != minutoAtual) {
            minutoAtual = minuto;
            geral.clear();
            calculo.clear();
        }
        String ip = ip(req);
        boolean ehCalculo = "POST".equals(req.getMethod());
        boolean excedeu = geral.computeIfAbsent(ip, k -> new AtomicInteger()).incrementAndGet() > limiteGeral
                || (ehCalculo && limiteCalculo > 0
                        && calculo.computeIfAbsent(ip, k -> new AtomicInteger()).incrementAndGet() > limiteCalculo);
        if (excedeu) {
            res.setStatus(429);
            res.setHeader("Retry-After", "60");
            res.setContentType("application/json;charset=UTF-8");
            res.getWriter().write("{\"erro\":\"MUITAS_REQUISICOES\",\"mensagem\":\"Muitas consultas em pouco tempo. "
                    + "Aguarde um minuto e tente novamente.\"}");
            return;
        }
        chain.doFilter(req, res);
    }

    static String ip(HttpServletRequest req) {
        String remoto = req.getRemoteAddr();
        boolean proxyLocal = "127.0.0.1".equals(remoto) || "0:0:0:0:0:0:0:1".equals(remoto) || "::1".equals(remoto);
        String encaminhado = req.getHeader("X-Forwarded-For");
        if (proxyLocal && encaminhado != null && !encaminhado.isBlank()) {
            String[] partes = encaminhado.split(",");
            return partes[partes.length - 1].trim(); // último salto: o adicionado pelo proxy local
        }
        return remoto;
    }
}
