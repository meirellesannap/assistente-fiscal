package br.assistentefiscal.motor;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;

/** Nomes de UFs e municípios (tabela IBGE da base oficial), com cache em memória. */
@Service
public class MunicipiosService {

    private final MotoresService motores;
    private final Map<Integer, String> siglaPorCodigoUf = new ConcurrentHashMap<>();
    private final Map<Integer, String> nomePorMunicipio = new ConcurrentHashMap<>();

    public MunicipiosService(MotoresService motores) {
        this.motores = motores;
    }

    public Optional<String> siglaUf(int codigoMunicipioOuUf) {
        int uf = codigoMunicipioOuUf > 99 ? codigoMunicipioOuUf / 100000 : codigoMunicipioOuUf;
        if (siglaPorCodigoUf.isEmpty()) {
            try {
                var r = motores.ufs();
                if (r.sucesso()) {
                    for (JsonNode n : r.corpo()) {
                        siglaPorCodigoUf.put(n.path("codigo").asInt(), n.path("sigla").asString());
                    }
                }
            } catch (MotorIndisponivelException e) {
                return Optional.empty();
            }
        }
        return Optional.ofNullable(siglaPorCodigoUf.get(uf));
    }

    /** "Nome/UF (código)" quando conhecido; senão apenas o código. */
    public String descrever(Integer codigo) {
        if (codigo == null) {
            return "Não informado";
        }
        var nome = nome(codigo);
        return nome.map(n -> n + " (IBGE " + codigo + ")").orElse("Código IBGE " + codigo);
    }

    public Optional<String> nome(int codigo) {
        var cache = nomePorMunicipio.get(codigo);
        if (cache != null) {
            return Optional.of(cache);
        }
        var sigla = siglaUf(codigo);
        if (sigla.isEmpty()) {
            return Optional.empty();
        }
        try {
            var r = motores.municipios(sigla.get());
            if (r.sucesso()) {
                for (JsonNode n : r.corpo()) {
                    nomePorMunicipio.put(n.path("codigo").asInt(), n.path("nome").asString() + "/" + sigla.get());
                }
            }
        } catch (MotorIndisponivelException e) {
            return Optional.empty();
        }
        return Optional.ofNullable(nomePorMunicipio.get(codigo));
    }

    public boolean existe(int codigo) {
        return nome(codigo).isPresent();
    }
}
