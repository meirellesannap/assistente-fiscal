package br.assistentefiscal.cnpj;

import java.time.OffsetDateTime;

import org.springframework.stereotype.Service;

import br.assistentefiscal.config.AppProperties;
import tools.jackson.databind.ObjectMapper;

/** Consulta de dados cadastrais do fornecedor. Nunca inventa dados: se a fonte falhar, o usuário preenche manualmente. */
@Service
public class CnpjService {

    public enum Situacao {
        ENCONTRADO, NAO_ENCONTRADO, CNPJ_INVALIDO, FONTE_INDISPONIVEL, CONSULTA_DESABILITADA
    }

    public record ResultadoConsulta(String cnpj, String cnpjFormatado, Situacao situacao, String mensagem,
            DadosCadastrais dados, OffsetDateTime consultadoEm, String provedor) {
    }

    private final ProvedorCnpj provedor;

    @org.springframework.beans.factory.annotation.Autowired
    public CnpjService(AppProperties props, ObjectMapper json) {
        var c = props.cnpj();
        this.provedor = switch (c.provedor() == null ? "" : c.provedor().toLowerCase()) {
            case "brasilapi" -> new ProvedorCnpj("BrasilAPI", c.brasilapiUrl(), "https://brasilapi.com.br/docs#tag/CNPJ",
                    c.timeoutSegundos(), json);
            case "minhareceita" -> new ProvedorCnpj("Minha Receita", c.minhareceitaUrl(), "https://docs.minhareceita.org/",
                    c.timeoutSegundos(), json);
            default -> null;
        };
    }

    CnpjService(ProvedorCnpj provedor) {
        this.provedor = provedor;
    }

    public ResultadoConsulta consultar(String entrada) {
        String cnpj = Documentos.limparCnpj(entrada);
        String fmt = Documentos.formatarCnpj(cnpj);
        var agora = OffsetDateTime.now();
        if (!Documentos.cnpjValido(cnpj)) {
            return new ResultadoConsulta(cnpj, fmt, Situacao.CNPJ_INVALIDO,
                    "CNPJ inválido: verifique os 14 caracteres e os dígitos verificadores.", null, agora, null);
        }
        if (provedor == null) {
            return new ResultadoConsulta(cnpj, fmt, Situacao.CONSULTA_DESABILITADA,
                    "A consulta automática de CNPJ está desabilitada nesta instalação. Preencha os dados do fornecedor "
                            + "manualmente; eles serão marcados como não confirmados.",
                    null, agora, null);
        }
        var r = provedor.consultar(cnpj);
        return switch (r.resultado()) {
            case ENCONTRADO -> new ResultadoConsulta(cnpj, fmt, Situacao.ENCONTRADO, "Dados cadastrais localizados.",
                    r.dados().orElseThrow(), agora, provedor.nome());
            case NAO_ENCONTRADO -> new ResultadoConsulta(cnpj, fmt, Situacao.NAO_ENCONTRADO,
                    "CNPJ não localizado na fonte consultada. Confirme o número ou preencha os dados manualmente.", null,
                    agora, provedor.nome());
            case INDISPONIVEL -> new ResultadoConsulta(cnpj, fmt, Situacao.FONTE_INDISPONIVEL,
                    "A fonte de dados cadastrais (" + provedor.nome() + ") não respondeu. Preencha os dados manualmente; "
                            + "eles serão marcados como não confirmados.",
                    null, agora, provedor.nome());
        };
    }
}
