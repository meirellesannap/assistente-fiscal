package br.assistentefiscal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configurações da aplicação, lidas de variáveis de ambiente (ver .env.exemplo). */
@ConfigurationProperties(prefix = "app")
public record AppProperties(Motores motores, Cnpj cnpj, Seguranca seguranca, Monitoramento monitoramento) {

    public record Motores(Motor regimeRegular, Motor simplesNacional, int timeoutSegundos) {
    }

    public record Motor(String url) {
    }

    public record Cnpj(String provedor, int timeoutSegundos, String brasilapiUrl, String minhareceitaUrl) {
    }

    public record Seguranca(String usuario, String senha, String adminToken, String corsOrigens) {

        public boolean acessoProtegido() {
            return usuario != null && !usuario.isBlank() && senha != null && !senha.isBlank();
        }
    }

    public record Monitoramento(boolean habilitado, String diretorio, String cron, int timeoutSegundos) {
    }
}
