package br.assistentefiscal.comum;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Converte erros em respostas claras. Nunca devolve stack trace, nunca registra o conteúdo da requisição (dados de
 * notas fiscais).
 */
@RestControllerAdvice
public class TratamentoErros {

    private static final Logger LOG = LoggerFactory.getLogger(TratamentoErros.class);

    public record RespostaErro(String erro, String mensagem, List<CampoInvalido> campos) {
    }

    public record CampoInvalido(String campo, String mensagem) {
    }

    @ExceptionHandler(ErroNegocio.class)
    ResponseEntity<RespostaErro> negocio(ErroNegocio e) {
        return ResponseEntity.status(e.status()).body(new RespostaErro(e.status().name(), e.getMessage(), null));
    }

    @ExceptionHandler(br.assistentefiscal.motor.MotorIndisponivelException.class)
    ResponseEntity<RespostaErro> motor(br.assistentefiscal.motor.MotorIndisponivelException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new RespostaErro("MOTOR_INDISPONIVEL",
                e.getMessage() + " A consulta não pode ser concluída com dados oficiais agora. Tente novamente em instantes.",
                null));
    }

    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    ResponseEntity<RespostaErro> base(org.springframework.dao.DataAccessException e) {
        LOG.error("Falha ao ler a base oficial: {}", e.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new RespostaErro("BASE_INDISPONIVEL",
                "A base oficial de tabelas não está acessível neste servidor.", null));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<RespostaErro> validacao(MethodArgumentNotValidException e) {
        var campos = e.getBindingResult().getFieldErrors().stream()
                .map(f -> new CampoInvalido(f.getField(), f.getDefaultMessage())).toList();
        return ResponseEntity.badRequest()
                .body(new RespostaErro("DADOS_INVALIDOS", "Alguns campos precisam ser corrigidos.", campos));
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<RespostaErro> validacaoParametro(HandlerMethodValidationException e) {
        var campos = e.getParameterValidationResults().stream()
                .flatMap(r -> r.getResolvableErrors().stream()
                        .map(err -> new CampoInvalido(r.getMethodParameter().getParameterName(), err.getDefaultMessage())))
                .toList();
        return ResponseEntity.badRequest()
                .body(new RespostaErro("DADOS_INVALIDOS", "Alguns parâmetros precisam ser corrigidos.", campos));
    }

    @ExceptionHandler(jakarta.validation.ConstraintViolationException.class)
    ResponseEntity<RespostaErro> restricao(jakarta.validation.ConstraintViolationException e) {
        var campos = e.getConstraintViolations().stream().map(v -> {
            var caminho = v.getPropertyPath().toString();
            return new CampoInvalido(caminho.substring(caminho.lastIndexOf('.') + 1), v.getMessage());
        }).toList();
        return ResponseEntity.badRequest().body(new RespostaErro("DADOS_INVALIDOS", "Verifique o valor informado.", campos));
    }

    @ExceptionHandler({ HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class })
    ResponseEntity<RespostaErro> formato(Exception e) {
        return ResponseEntity.badRequest().body(new RespostaErro("FORMATO_INVALIDO",
                "A requisição tem um campo em formato inválido ou ausente. Revise os valores e datas informados.", null));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    ResponseEntity<RespostaErro> tipo(HttpMediaTypeNotSupportedException e) {
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(new RespostaErro("TIPO_NAO_SUPORTADO", "Envie os dados em formato JSON.", null));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<RespostaErro> naoEncontrado(NoResourceFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new RespostaErro("NAO_ENCONTRADO", "Recurso não encontrado.", null));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<RespostaErro> inesperado(Exception e) {
        // Registra apenas o tipo do erro e o local, sem dados da requisição.
        LOG.error("Erro inesperado: {} em {}", e.getClass().getSimpleName(),
                e.getStackTrace().length > 0 ? e.getStackTrace()[0] : "?");
        return ResponseEntity.internalServerError().body(new RespostaErro("ERRO_INTERNO",
                "Ocorreu um erro inesperado ao processar a consulta. Tente novamente.", null));
    }

    public static Map<String, Object> mapa(Object... kv) {
        var m = new LinkedHashMap<String, Object>();
        for (int i = 0; i < kv.length; i += 2) {
            if (kv[i + 1] != null) {
                m.put((String) kv[i], kv[i + 1]);
            }
        }
        return m;
    }
}
