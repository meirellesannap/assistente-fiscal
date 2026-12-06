package br.assistentefiscal.basenormativa;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Leitura direta (somente leitura) da base oficial da Calculadora RTC, gerada pelos scripts Flyway publicados pela
 * Receita Federal. Usada apenas para tabelas que os motores não expõem por API (lista de serviços da LC 116/2003 e o
 * cruzamento oficial LC 116 × NBS × cClassTrib da NFS-e). Nenhum dado é gravado.
 */
@Repository
public class BaseOficialRepository {

    private static final String VIGENTE = " %1$s_INICIO_VIGENCIA <= ? AND (%1$s_FIM_VIGENCIA IS NULL OR %1$s_FIM_VIGENCIA >= ?) ";

    private final JdbcTemplate jdbc;

    public BaseOficialRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record ServicoLc116(String codigo, String descricao, String inicioVigencia, String fimVigencia) {
    }

    public record NbsRelacionada(String nbs, String descricao) {
    }

    public record ClassificacaoRelacionada(String cst, String descricaoCst, String cClassTrib, String descricao,
            String indicadorOperacao, String tipoOperacao) {
    }

    public record VersaoBase(String versao, String data, String descricao) {
    }

    private static String vig(String prefixo) {
        return String.format(VIGENTE, prefixo);
    }

    public List<ServicoLc116> listarServicos(LocalDate data) {
        var d = data.toString();
        return jdbc.query("SELECT LSLC_CD, LSLC_DESCRICAO, LSLC_INICIO_VIGENCIA, LSLC_FIM_VIGENCIA FROM LISTA_SERVICOS_LC_116"
                + " WHERE LSLC_CD <> '' AND" + vig("LSLC"),
                (rs, i) -> new ServicoLc116(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)), d, d)
                .stream().sorted((a, b) -> compararCodigo(a.codigo(), b.codigo())).toList();
    }

    public Optional<ServicoLc116> buscarServico(String codigo, LocalDate data) {
        var d = data.toString();
        return jdbc.query("SELECT LSLC_CD, LSLC_DESCRICAO, LSLC_INICIO_VIGENCIA, LSLC_FIM_VIGENCIA FROM LISTA_SERVICOS_LC_116"
                + " WHERE LSLC_CD = ? AND" + vig("LSLC"),
                (rs, i) -> new ServicoLc116(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)),
                codigo, d, d).stream().findFirst();
    }

    /** NBS que o cruzamento oficial da NFS-e associa a um subitem da LC 116, vigente na data. */
    public List<NbsRelacionada> nbsDoServico(String codigoLc116, LocalDate data) {
        var d = data.toString();
        return jdbc.query("SELECT DISTINCT c.CNIL_NBS_CD, n.NBS_DESCRICAO FROM CLASSIF_NBS_INDOP_LC c"
                + " JOIN NBS n ON n.NBS_CD = c.CNIL_NBS_CD WHERE c.CNIL_LSLC_CD = ? AND" + vig("c.CNIL")
                + " ORDER BY c.CNIL_NBS_CD", (rs, i) -> new NbsRelacionada(rs.getString(1), rs.getString(2)),
                codigoLc116, d, d);
    }

    /** Subitens da LC 116 que o cruzamento oficial associa a uma NBS, vigentes na data. */
    public List<ServicoLc116> servicosDaNbs(String nbs, LocalDate data) {
        var d = data.toString();
        return jdbc.query("SELECT DISTINCT l.LSLC_CD, l.LSLC_DESCRICAO, l.LSLC_INICIO_VIGENCIA, l.LSLC_FIM_VIGENCIA"
                + " FROM CLASSIF_NBS_INDOP_LC c JOIN LISTA_SERVICOS_LC_116 l ON l.LSLC_CD = c.CNIL_LSLC_CD"
                + " WHERE c.CNIL_NBS_CD = ? AND" + vig("c.CNIL"),
                (rs, i) -> new ServicoLc116(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)), nbs, d, d)
                .stream().sorted((a, b) -> compararCodigo(a.codigo(), b.codigo())).toList();
    }

    /** Classificações (CST/cClassTrib) previstas no cruzamento oficial para o par LC 116 × NBS. */
    public List<ClassificacaoRelacionada> classificacoes(String codigoLc116, String nbs, LocalDate data) {
        var d = data.toString();
        return jdbc.query("SELECT DISTINCT s.SITR_CD, s.SITR_DESCRICAO, t.CLTR_CD, t.CLTR_DESCRICAO, i.IOIC_CD, i.IOIC_TIPO_OPERACAO"
                + " FROM CLASSIF_NBS_INDOP_LC c"
                + " JOIN CLASSIFICACAO_TRIBUTARIA t ON t.CLTR_ID = c.CNIL_CLTR_ID"
                + " JOIN SITUACAO_TRIBUTARIA s ON s.SITR_ID = t.CLTR_SITR_ID"
                + " LEFT JOIN INDICADOR_OPERACAO_IBS_CBS i ON i.IOIC_ID = c.CNIL_IOIC_ID"
                + " WHERE c.CNIL_LSLC_CD = ? AND c.CNIL_NBS_CD = ? AND" + vig("c.CNIL") + " ORDER BY t.CLTR_CD, i.IOIC_CD",
                (rs, i) -> new ClassificacaoRelacionada(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getString(4), rs.getString(5), rs.getString(6)),
                codigoLc116, nbs, d, d);
    }

    public Optional<VersaoBase> versao() {
        return jdbc.query("SELECT VRBD_VERSAO_BASE_DADO, VRBD_DATA, VRBD_DESCRICAO FROM VERSAO_BASE_DADO ORDER BY VRBD_ID DESC LIMIT 1",
                (rs, i) -> new VersaoBase(rs.getString(1), rs.getString(2), rs.getString(3))).stream().findFirst();
    }

    /** Ordena códigos como "1.01", "1.02", "10.01" numericamente. */
    static int compararCodigo(String a, String b) {
        var pa = a.split("\\.");
        var pb = b.split("\\.");
        for (int i = 0; i < Math.max(pa.length, pb.length); i++) {
            int x = i < pa.length ? parse(pa[i]) : -1;
            int y = i < pb.length ? parse(pb[i]) : -1;
            if (x != y) {
                return Integer.compare(x, y);
            }
        }
        return a.compareTo(b);
    }

    private static int parse(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
