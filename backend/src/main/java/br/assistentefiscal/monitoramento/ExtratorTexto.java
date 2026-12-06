package br.assistentefiscal.monitoramento;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Converte páginas HTML em texto comparável, calcula hash e resume diferenças entre versões. */
public final class ExtratorTexto {

    private static final Pattern CHARSET_META = Pattern.compile("charset=[\"']?([A-Za-z0-9_-]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern DATA_EXTENSO = Pattern.compile(
            "\\b(\\d{1,2})[ºo]?\\s+de\\s+(janeiro|fevereiro|março|marco|abril|maio|junho|julho|agosto|setembro|outubro|novembro|dezembro)\\s+de\\s+(\\d{4})\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern DATA_NUMERICA = Pattern.compile("\\b(\\d{2}/\\d{2}/\\d{4})\\b");
    static final List<String> TRIBUTOS = List.of("CBS", "IBS", "Imposto Seletivo", "ISS", "ISSQN", "IRRF", "PIS", "COFINS",
            "CSLL", "Simples Nacional", "NFS-e", "cClassTrib", "CST", "NBS", "alíquota", "vigência");

    private ExtratorTexto() {
    }

    public static Charset detectarCharset(String contentType, byte[] corpo) {
        if (contentType != null) {
            Matcher m = CHARSET_META.matcher(contentType);
            if (m.find()) {
                return charsetOu(m.group(1));
            }
        }
        String inicio = new String(corpo, 0, Math.min(corpo.length, 4096), StandardCharsets.ISO_8859_1);
        Matcher m = CHARSET_META.matcher(inicio);
        return m.find() ? charsetOu(m.group(1)) : StandardCharsets.UTF_8;
    }

    private static Charset charsetOu(String nome) {
        try {
            return Charset.forName(nome);
        } catch (RuntimeException e) {
            return StandardCharsets.UTF_8;
        }
    }

    /** Remove scripts, estilos e marcação; decodifica entidades comuns; normaliza espaços, uma linha por bloco. */
    public static String htmlParaTexto(String html) {
        String s = html.replaceAll("(?is)<(script|style|noscript)[^>]*>.*?</\\1>", " ")
                .replaceAll("(?is)<!--.*?-->", " ")
                .replaceAll("(?i)<\\s*(br|/p|/div|/li|/tr|/h[1-6]|/td|/table)[^>]*>", "\n")
                .replaceAll("(?s)<[^>]+>", " ");
        s = decodificarEntidades(s);
        var linhas = new ArrayList<String>();
        for (String l : s.split("\\r?\\n")) {
            String t = l.replace(' ', ' ').replaceAll("[ \\t]+", " ").trim();
            if (!t.isEmpty()) {
                linhas.add(t);
            }
        }
        return String.join("\n", linhas);
    }

    static String decodificarEntidades(String s) {
        Matcher m = Pattern.compile("&#(x?[0-9a-fA-F]+);").matcher(s);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String g = m.group(1);
            int cp;
            try {
                cp = g.startsWith("x") || g.startsWith("X") ? Integer.parseInt(g.substring(1), 16) : Integer.parseInt(g);
            } catch (NumberFormatException e) {
                cp = '?';
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(cp))));
        }
        m.appendTail(sb);
        return sb.toString().replace("&nbsp;", " ").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&ordm;", "º").replace("&ordf;", "ª").replace("&sect;", "§").replace("&amp;", "&");
    }

    public static String sha256(String texto) {
        try {
            var md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public record Diferenca(List<String> incluidas, List<String> removidas) {
    }

    /** Diferença por conjunto de linhas (adequada para resumir alterações em textos legais longos). */
    public static Diferenca diferenca(String anterior, String novo) {
        Set<String> a = new LinkedHashSet<>(List.of(anterior.split("\n")));
        Set<String> n = new LinkedHashSet<>(List.of(novo.split("\n")));
        var incl = n.stream().filter(l -> !a.contains(l)).toList();
        var rem = a.stream().filter(l -> !n.contains(l)).toList();
        return new Diferenca(incl, rem);
    }

    public static List<String> tributosCitados(List<String> linhas) {
        String t = String.join(" ", linhas);
        String lower = t.toLowerCase(Locale.ROOT);
        return TRIBUTOS.stream().filter(x -> x.chars().allMatch(Character::isUpperCase) || x.contains("-")
                ? Pattern.compile("\\b" + Pattern.quote(x) + "\\b").matcher(t).find()
                : lower.contains(x.toLowerCase(Locale.ROOT))).toList();
    }

    public static List<String> datasCitadas(List<String> linhas) {
        var datas = new LinkedHashSet<String>();
        for (String l : linhas) {
            Matcher m = DATA_EXTENSO.matcher(l);
            while (m.find()) {
                datas.add(m.group(0));
            }
            m = DATA_NUMERICA.matcher(l);
            while (m.find()) {
                datas.add(m.group(1));
            }
        }
        return datas.stream().limit(15).toList();
    }
}
