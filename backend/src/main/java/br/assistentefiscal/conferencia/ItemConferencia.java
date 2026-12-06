package br.assistentefiscal.conferencia;

import java.util.ArrayList;
import java.util.List;

import br.assistentefiscal.basenormativa.Regra;
import br.assistentefiscal.comum.Fonte;

/**
 * Uma linha do quadro de conferência, com a explicação didática exigida: regra aplicável, por que se aplica,
 * informação confrontada, tratamento esperado, fundamentação, vigência e fonte oficial.
 */
public record ItemConferencia(String grupo, String informacao, String apresentadoNaNota, String tratamentoEsperado,
        Status status, String divergencia, Explicacao explicacao, List<Regra.Fundamentacao> fundamentacao, Fonte fonte,
        String vigencia, String regraId, String statusValidacaoRegra, List<String> informacoesFaltantes) {

    public record Explicacao(String regra, String porQueSeAplica, String informacaoConfrontada, String tratamentoEsperado) {
    }

    public ItemConferencia comFaltantes(List<String> faltantes) {
        var todos = new ArrayList<>(informacoesFaltantes);
        faltantes.stream().filter(f -> !todos.contains(f)).forEach(todos::add);
        return new ItemConferencia(grupo, informacao, apresentadoNaNota, tratamentoEsperado, status, divergencia,
                explicacao, fundamentacao, fonte, vigencia, regraId, statusValidacaoRegra, List.copyOf(todos));
    }

    public static Builder de(String grupo, String informacao) {
        return new Builder(grupo, informacao);
    }

    /** Montador para deixar os analisadores legíveis. */
    public static final class Builder {
        private final String grupo;
        private final String informacao;
        private String apresentado;
        private String esperado;
        private Status status;
        private String divergencia;
        private String regraTexto;
        private String porque;
        private String confrontada;
        private List<Regra.Fundamentacao> fundamentacao = new ArrayList<>();
        private Fonte fonte;
        private String vigencia;
        private String regraId;
        private String statusValidacao;
        private final List<String> faltantes = new ArrayList<>();

        private Builder(String grupo, String informacao) {
            this.grupo = grupo;
            this.informacao = informacao;
        }

        public Builder apresentado(String v) {
            this.apresentado = v;
            return this;
        }

        public Builder esperado(String v) {
            this.esperado = v;
            return this;
        }

        public Builder status(Status s) {
            this.status = s;
            return this;
        }

        public Builder divergencia(String v) {
            this.divergencia = v;
            return this;
        }

        public Builder porque(String v) {
            this.porque = v;
            return this;
        }

        public Builder confrontada(String v) {
            this.confrontada = v;
            return this;
        }

        public Builder regraTexto(String v) {
            this.regraTexto = v;
            return this;
        }

        public Builder fonte(Fonte f) {
            this.fonte = f;
            return this;
        }

        public Builder vigencia(String v) {
            this.vigencia = v;
            return this;
        }

        public Builder fundamentacao(Regra.Fundamentacao f) {
            this.fundamentacao.add(f);
            return this;
        }

        public Builder faltando(String campo) {
            if (campo != null && !faltantes.contains(campo)) {
                this.faltantes.add(campo);
            }
            return this;
        }

        /** Aplica título, descrição, fundamentação, vigência e status de validação de uma regra do catálogo. */
        public Builder regra(Regra r) {
            this.regraId = r.id();
            this.regraTexto = r.titulo() + ". " + r.descricao();
            this.fundamentacao = new ArrayList<>(r.fundamentacao());
            this.vigencia = r.vigenciaTexto();
            this.statusValidacao = r.statusValidacao();
            return this;
        }

        public ItemConferencia build() {
            var exp = new Explicacao(regraTexto, porque, confrontada, esperado);
            return new ItemConferencia(grupo, informacao, apresentado, esperado, status, divergencia, exp,
                    List.copyOf(fundamentacao), fonte, vigencia, regraId, statusValidacao, List.copyOf(faltantes));
        }
    }
}
