package br.assistentefiscal;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpServer;

/** Servidor HTTP local para simular fontes externas (CNPJ, legislação) nos testes, sem acesso à internet. */
public final class TestesHttp implements AutoCloseable {

    public record Resposta(int status, String contentType, byte[] corpo) {

        public static Resposta json(int status, String corpo) {
            return new Resposta(status, "application/json; charset=utf-8", corpo.getBytes(StandardCharsets.UTF_8));
        }

        public static Resposta html(String corpo, String charset) {
            return new Resposta(200, "text/html; charset=" + charset, corpo.getBytes(java.nio.charset.Charset.forName(charset)));
        }
    }

    private final HttpServer servidor;
    private final AtomicReference<Resposta> resposta = new AtomicReference<>(Resposta.json(200, "{}"));
    private volatile String ultimoCaminho;

    public TestesHttp() throws IOException {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", troca -> {
            ultimoCaminho = troca.getRequestURI().getPath();
            var r = resposta.get();
            troca.getResponseHeaders().add("Content-Type", r.contentType());
            troca.sendResponseHeaders(r.status(), r.corpo().length == 0 ? -1 : r.corpo().length);
            try (OutputStream os = troca.getResponseBody()) {
                os.write(r.corpo());
            }
        });
        servidor.start();
    }

    public String url() {
        return "http://127.0.0.1:" + servidor.getAddress().getPort();
    }

    public void responder(Resposta r) {
        resposta.set(r);
    }

    public String ultimoCaminho() {
        return ultimoCaminho;
    }

    @Override
    public void close() {
        servidor.stop(0);
    }
}
