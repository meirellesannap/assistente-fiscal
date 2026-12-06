package br.assistentefiscal.conferencia;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import br.assistentefiscal.cnpj.CnpjService;
import br.assistentefiscal.cnpj.Documentos;
import br.assistentefiscal.conferencia.ConferenciaRequest.Regime;
import br.assistentefiscal.motor.MotorIndisponivelException;

/**
 * Orquestra a conferência fiscal. Cada analisador é independente: uma falha em um deles (por exemplo, motor fora do
 * ar) vira um item de ATENÇÃO e não interrompe os demais. Nada é gravado.
 */
@Service
public class ConferenciaService {

    private static final Logger LOG = LoggerFactory.getLogger(ConferenciaService.class);
    static final String AVISO_PRIVACIDADE = "Os dados informados foram usados somente para esta conferência e não "
            + "foram armazenados no servidor. Ao fechar ou recarregar a página, o resultado é descartado.";

    private final CnpjService cnpj;
    private final AnaliseFornecedor fornecedor;
    private final AnaliseIss iss;
    private final AnaliseRetencoesFederais federais;
    private final AnaliseReforma reforma;

    public ConferenciaService(CnpjService cnpj, AnaliseFornecedor fornecedor, AnaliseIss iss,
            AnaliseRetencoesFederais federais, AnaliseReforma reforma) {
        this.cnpj = cnpj;
        this.fornecedor = fornecedor;
        this.iss = iss;
        this.federais = federais;
        this.reforma = reforma;
    }

    public ResultadoConferencia conferir(ConferenciaRequest req) {
        var n = req.nota();
        var data = n.dataReferencia();
        var avisos = new ArrayList<String>();
        if (n.dataFatoGerador() != null && n.dataFatoGerador().isAfter(n.dataEmissao())) {
            avisos.add("A data do fato gerador é posterior à data de emissão. Verifique as datas informadas.");
        }

        // Cadastro do fornecedor (fonte externa, quando habilitada)
        boolean consultar = !Boolean.FALSE.equals(req.fornecedor().consultarCadastro());
        CnpjService.ResultadoConsulta cad = consultar ? cnpj.consultar(req.fornecedor().cnpj())
                : semConsulta(req.fornecedor().cnpj());

        Regime regime;
        String origem;
        if (cad.dados() != null && cad.dados().opcaoSimples() != null) {
            regime = Boolean.TRUE.equals(cad.dados().opcaoMei()) ? Regime.MEI
                    : cad.dados().opcaoSimples() ? Regime.SIMPLES_NACIONAL : Regime.REGIME_REGULAR;
            origem = "CONSULTA";
        } else if (req.fornecedor().regime() != null && req.fornecedor().regime() != Regime.NAO_INFORMADO) {
            regime = req.fornecedor().regime();
            origem = "MANUAL";
        } else {
            regime = Regime.NAO_INFORMADO;
            origem = "DESCONHECIDO";
        }
        boolean tomadorPj = req.tomador() == null || !Boolean.FALSE.equals(req.tomador().pessoaJuridica());
        var ctx = new Contexto(req, data, regime, origem, cad, tomadorPj);

        var itens = new ArrayList<ItemConferencia>();
        executar(itens, "Fornecedor", ctx, fornecedor::analisar);
        executar(itens, "ISS", ctx, iss::analisar);
        executar(itens, "IRRF", ctx, federais::irrf);
        executar(itens, "PIS/COFINS/CSLL", ctx, federais::csrf);
        executar(itens, "INSS", ctx, federais::inss);

        CalculoReforma calculo = null;
        try {
            var r = reforma.analisar(ctx);
            itens.addAll(r.itens());
            calculo = r.calculo();
        } catch (MotorIndisponivelException e) {
            itens.add(falha(AnaliseReforma.GRUPO, e.getMessage()));
        } catch (RuntimeException e) {
            LOG.error("Falha na análise da reforma: {}", e.getClass().getSimpleName());
            itens.add(falha(AnaliseReforma.GRUPO, "Não foi possível concluir esta parte da análise."));
        }

        var faltantes = new LinkedHashSet<String>();
        itens.forEach(i -> faltantes.addAll(i.informacoesFaltantes()));
        var contagem = new EnumMap<Status, Long>(Status.class);
        for (Status s : Status.values()) {
            contagem.put(s, itens.stream().filter(i -> i.status() == s).count());
        }
        return new ResultadoConferencia(new ResultadoConferencia.Resumo(itens.size(), contagem, conclusao(contagem)),
                data.toString(), n.dataFatoGerador() != null ? "data do fato gerador" : "data de emissão (fato gerador não informado)",
                cad, ctx.descricaoRegime(), itens, calculo, List.copyOf(faltantes), avisos, OffsetDateTime.now(),
                AVISO_PRIVACIDADE);
    }

    private void executar(List<ItemConferencia> itens, String grupo, Contexto ctx,
            Function<Contexto, List<ItemConferencia>> analise) {
        try {
            itens.addAll(analise.apply(ctx));
        } catch (MotorIndisponivelException e) {
            itens.add(falha(grupo, e.getMessage()));
        } catch (RuntimeException e) {
            LOG.error("Falha na análise {}: {} em {}", grupo, e.getClass().getSimpleName(),
                    e.getStackTrace().length > 0 ? e.getStackTrace()[0] : "?");
            itens.add(falha(grupo, "Não foi possível concluir esta parte da análise."));
        }
    }

    private static ItemConferencia falha(String grupo, String mensagem) {
        return ItemConferencia.de(grupo, "Análise de " + grupo).apresentado("—").esperado("—").status(Status.ATENCAO)
                .divergencia(mensagem + " Esta verificação não foi concluída; revise manualmente.").build();
    }

    private static CnpjService.ResultadoConsulta semConsulta(String entrada) {
        String c = Documentos.limparCnpj(entrada);
        boolean valido = Documentos.cnpjValido(c);
        return new CnpjService.ResultadoConsulta(c, Documentos.formatarCnpj(c),
                valido ? CnpjService.Situacao.CONSULTA_DESABILITADA : CnpjService.Situacao.CNPJ_INVALIDO,
                valido ? "Consulta cadastral não solicitada: os dados do fornecedor foram informados manualmente e não foram confirmados."
                        : "CNPJ inválido.",
                null, OffsetDateTime.now(), null);
    }

    static String conclusao(EnumMap<Status, Long> c) {
        long div = c.get(Status.DIVERGENTE);
        long at = c.get(Status.ATENCAO);
        long ins = c.get(Status.INFORMACAO_INSUFICIENTE) + c.get(Status.NAO_SUPORTADO_PELO_MOTOR);
        if (div > 0) {
            return div + (div == 1 ? " divergência encontrada" : " divergências encontradas")
                    + ". Revise os itens destacados em vermelho antes de aceitar o documento.";
        }
        if (at > 0 || ins > 0) {
            return "Nenhuma divergência confirmada, mas há " + (at + ins)
                    + " ponto(s) que dependem de verificação ou de informação adicional.";
        }
        return "Todos os itens verificados estão de acordo com as regras aplicadas. A conclusão final cabe ao analista.";
    }
}
