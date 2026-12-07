package br.assistentefiscal.cnpj;

import java.util.List;
import java.util.Locale;

/**
 * Apura o regime do fornecedor a partir apenas do que a fonte cadastral informa.
 * <ol>
 * <li>Opção pelo MEI ou pelo Simples Nacional registrada na fonte: usada diretamente.</li>
 * <li>Sem registro de opção pelo Simples, mas com Lucro Real, Presumido, Arbitrado ou Imune/Isenta declarado à Receita
 * (ECF) num dos últimos anos publicados: regime regular. Optantes do Simples não entregam ECF, e quem optou depois
 * aparece como optante na própria fonte.</li>
 * <li>Qualquer outro caso: não apurado (o analista informa).</li>
 * </ol>
 */
public final class RegimeCadastral {

    /** Anos aceitos entre o ano atual e a última declaração publicada (a Receita publica com até ~2 anos de atraso). */
    static final int ANOS_ACEITOS = 3;

    public record Apuracao(String regime, String base) {
    }

    private RegimeCadastral() {
    }

    public static Apuracao apurar(Boolean simples, Boolean mei, List<DadosCadastrais.RegimeAno> regimes, int anoAtual) {
        if (Boolean.TRUE.equals(mei)) {
            return new Apuracao("MEI", "opção pelo MEI registrada na fonte cadastral");
        }
        if (Boolean.TRUE.equals(simples)) {
            return new Apuracao("SIMPLES_NACIONAL", "opção pelo Simples Nacional registrada na fonte cadastral");
        }
        if (Boolean.FALSE.equals(simples)) {
            return new Apuracao("REGIME_REGULAR", "fonte cadastral indica que não é optante pelo Simples Nacional");
        }
        if (regimes != null) {
            for (var r : regimes) { // ordenados do mais recente para o mais antigo
                if (r.ano() == null || anoAtual - r.ano() > ANOS_ACEITOS) {
                    break;
                }
                String forma = r.formaTributacao().toUpperCase(Locale.ROOT);
                if (forma.contains("LUCRO") || forma.contains("IMUNE") || forma.contains("ISENT")) {
                    return new Apuracao("REGIME_REGULAR", "sem opção pelo Simples na fonte cadastral e "
                            + r.formaTributacao().toLowerCase(Locale.ROOT) + " declarado à Receita em " + r.ano());
                }
                break;
            }
        }
        return null;
    }
}
