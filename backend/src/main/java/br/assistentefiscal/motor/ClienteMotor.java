package br.assistentefiscal.motor;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Cliente HTTP genérico para um motor oficial (API REST local). Não interpreta regras tributárias: apenas transporta
 * a requisição e devolve a resposta original do motor.
 */
public class ClienteMotor {

    private final String nome;
    private final String urlBase;
    private final RestClient http;
    private final ObjectMapper json;

    public ClienteMotor(String nome, String urlBase, int timeoutSegundos, ObjectMapper json) {
        this.nome = nome;
        this.urlBase = urlBase.endsWith("/") ? urlBase.substring(0, urlBase.length() - 1) : urlBase;
        this.json = json;
        var jdk = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .proxy(java.net.ProxySelector.of(null)) // motores rodam na infraestrutura própria, sem proxy externo
                .build();
        var fabrica = new JdkClientHttpRequestFactory(jdk);
        fabrica.setReadTimeout(Duration.ofSeconds(timeoutSegundos));
        this.http = RestClient.builder().requestFactory(fabrica).build();
    }

    public String nome() {
        return nome;
    }

    public RespostaMotor get(String caminho, Map<String, ?> parametros) {
        var b = UriComponentsBuilder.fromUriString(urlBase + caminho);
        if (parametros != null) {
            parametros.forEach((k, v) -> {
                if (v != null) {
                    b.queryParam(k, v);
                }
            });
        }
        URI uri = b.encode().build().toUri();
        return executar(() -> http.get().uri(uri).accept(MediaType.APPLICATION_JSON));
    }

    public RespostaMotor post(String caminho, Object corpo) {
        URI uri = URI.create(urlBase + caminho);
        return executar(() -> http.post().uri(uri).contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON).body(json.writeValueAsString(corpo)));
    }

    private RespostaMotor executar(java.util.function.Supplier<RestClient.RequestHeadersSpec<?>> req) {
        try {
            return req.get().exchange((pedido, resposta) -> {
                HttpStatusCode status = resposta.getStatusCode();
                byte[] bytes = resposta.getBody().readAllBytes();
                JsonNode corpo = bytes.length == 0 ? null : lerJson(bytes);
                String aviso = resposta.getHeaders().getFirst("x-warning-dados-simulados");
                return new RespostaMotor(status.value(), corpo, aviso);
            });
        } catch (ResourceAccessException e) {
            throw new MotorIndisponivelException(nome, e);
        } catch (RuntimeException e) {
            throw new MotorIndisponivelException(nome, e);
        }
    }

    private JsonNode lerJson(byte[] bytes) {
        try {
            return json.readTree(bytes);
        } catch (RuntimeException e) {
            return json.getNodeFactory().textNode(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
        }
    }
}
