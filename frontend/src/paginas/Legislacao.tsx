import { useEffect, useState, type FormEvent } from 'react';
import { obter, type AtoNormativo, type RespostaConsulta } from '../api';
import { Cabecalho, Campo, Carregando, ErroRequisicao, Fontes, Mensagem } from '../componentes/Comuns';
import { isoParaData } from '../util/mascaras';

interface Catalogo {
  observacao?: string;
  versaoCatalogo: string;
  atos: AtoNormativo[];
}

interface FundamentacaoMotor {
  codigoClassificacaoTributaria: string;
  codigoSituacaoTributaria: string;
  conjuntoTributo: string;
  descricaoClassificacaoTributaria: string;
  descricaoSituacaoTributaria: string;
  texto: string;
  textoCurto: string;
}

/**
 * Buscas nos sites oficiais. O endereço é montado no próprio navegador e aberto em nova aba: o termo
 * pesquisado não passa pelo servidor desta ferramenta.
 */
export const SITES_OFICIAIS: { nome: string; descricao: string; url: (t: string) => string }[] = [
  {
    nome: 'Planalto',
    descricao: 'Leis, leis complementares e decretos',
    url: (t) => `https://www.google.com/search?q=${encodeURIComponent(`${t} site:planalto.gov.br`)}`,
  },
  {
    nome: 'Receita Federal — normas',
    descricao: 'Instruções normativas, soluções de consulta',
    url: (t) => `https://www.google.com/search?q=${encodeURIComponent(`${t} site:normas.receita.fazenda.gov.br`)}`,
  },
  {
    nome: 'Receita Federal — portal',
    descricao: 'Orientações, perguntas e respostas, Reforma',
    url: (t) => `https://www.google.com/search?q=${encodeURIComponent(`${t} site:gov.br/receitafederal`)}`,
  },
  {
    nome: 'NFS-e Nacional',
    descricao: 'Manuais, notas técnicas e leiautes',
    url: (t) => `https://www.google.com/search?q=${encodeURIComponent(`${t} site:gov.br/nfse`)}`,
  },
  {
    nome: 'Diário Oficial da União',
    descricao: 'Publicações oficiais',
    url: (t) => `https://www.in.gov.br/consulta/-/buscar/dou?q=${encodeURIComponent(t)}`,
  },
  {
    nome: 'LexML',
    descricao: 'Legislação de todas as esferas',
    url: (t) => `https://www.lexml.gov.br/busca/search?keyword=${encodeURIComponent(t)}`,
  },
];

function PesquisaOficial() {
  const [termo, setTermo] = useState('');
  const t = termo.trim();
  return (
    <section className="bloco" aria-labelledby="tit-pesquisa-oficial">
      <h2 id="tit-pesquisa-oficial">Pesquisar nos sites oficiais</h2>
      <p className="texto-suave">
        Digite o assunto ou o número da norma e escolha onde pesquisar. A busca abre em nova aba, direto no site
        oficial.
      </p>
      <Campo id="pesq-oficial" rotulo="O que você procura?" ajuda="Ex.: LC 214/2025 art. 26, retenção CSRF, IN 1234.">
        <input id="pesq-oficial" value={termo} onChange={(e) => setTermo(e.target.value)} maxLength={150} />
      </Campo>
      <div className="sites-oficiais">
        {SITES_OFICIAIS.map((s) => (
          <a
            key={s.nome}
            className={`site-oficial${t ? '' : ' desativado'}`}
            href={t ? s.url(t) : undefined}
            aria-disabled={!t}
            target="_blank"
            rel="noopener noreferrer"
          >
            <strong>{s.nome}</strong>
            <span>{s.descricao}</span>
          </a>
        ))}
      </div>
    </section>
  );
}

const TRIBUTOS = ['ISS', 'IRRF', 'PIS', 'COFINS', 'CSLL', 'INSS', 'CBS', 'IBS', 'IS', 'ICMS'];

export default function Legislacao() {
  const [termo, setTermo] = useState('');
  const [tributo, setTributo] = useState('');
  const [cat, setCat] = useState<Catalogo | null>(null);
  const [erro, setErro] = useState<unknown>(null);
  const [carregando, setCarregando] = useState(false);

  async function pesquisar(t = termo, tr = tributo) {
    setCarregando(true);
    setErro(null);
    try {
      setCat(await obter<Catalogo>('/api/legislacao', { termo: t, tributo: tr }));
    } catch (e) {
      setErro(e);
    } finally {
      setCarregando(false);
    }
  }

  useEffect(() => {
    pesquisar('', '');
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  return (
    <>
      <Cabecalho titulo="Legislação e pesquisa">
        Pesquise nos sites oficiais ou nas normas que a ferramenta usa.
      </Cabecalho>
      <PesquisaOficial />
      <form
        className="bloco"
        aria-label="Normas usadas pela ferramenta"
        onSubmit={(e: FormEvent) => {
          e.preventDefault();
          pesquisar();
        }}
      >
        <h2>Normas usadas pela ferramenta</h2>
        <div className="grade">
          <Campo id="leg-termo" rotulo="Palavra-chave ou número" ajuda="Ex.: 214, 10.833, retenção, Simples.">
            <input id="leg-termo" value={termo} onChange={(e) => setTermo(e.target.value)} maxLength={100} />
          </Campo>
          <Campo id="leg-trib" rotulo="Tributo">
            <select
              id="leg-trib"
              value={tributo}
              onChange={(e) => {
                setTributo(e.target.value);
                pesquisar(termo, e.target.value);
              }}
            >
              <option value="">Todos</option>
              {TRIBUTOS.map((t) => (
                <option key={t}>{t}</option>
              ))}
            </select>
          </Campo>
        </div>
        <div className="botoes">
          <button type="submit" className="primario">
            Pesquisar
          </button>
        </div>
      </form>

      {carregando && <Carregando />}
      <ErroRequisicao erro={erro} />
      {cat && (
        <div className="bloco">
          <div className="bloco-titulo">
            <h2>{cat.atos.length} resultado(s)</h2>
            <span className="subtitulo">Catálogo versão {cat.versaoCatalogo}</span>
          </div>
          {cat.atos.length === 0 ? (
            <p className="texto-suave">Nenhum ato encontrado.</p>
          ) : (
            <div className="tabela-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Norma</th>
                    <th>Órgão</th>
                    <th>Assunto</th>
                    <th>Vigência</th>
                    <th>Situação</th>
                    <th>Tributos</th>
                  </tr>
                </thead>
                <tbody>
                  {cat.atos.map((a) => (
                    <tr key={a.id}>
                      <td>
                        <strong>
                          {a.link ? (
                            <a href={a.link} target="_blank" rel="noopener noreferrer">
                              {a.nome}
                            </a>
                          ) : (
                            a.nome
                          )}
                        </strong>
                        <div className="texto-suave">
                          {a.tipo}
                          {a.numero && ` nº ${a.numero}`}
                          {a.data && `, de ${isoParaData(a.data)}`}
                        </div>
                        {a.linkObservacao && <div className="texto-suave">{a.linkObservacao}</div>}
                      </td>
                      <td>{a.orgao ?? '—'}</td>
                      <td>{a.assunto ?? '—'}</td>
                      <td>
                        {a.vigenciaInicio ? isoParaData(a.vigenciaInicio) : '—'}
                        {a.vigenciaFim ? ` a ${isoParaData(a.vigenciaFim)}` : a.vigenciaInicio ? ' em diante' : ''}
                      </td>
                      <td>{a.situacao ?? '—'}</td>
                      <td>{a.tributos.join(', ')}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          {cat.observacao && <Mensagem tipo="info">{cat.observacao}</Mensagem>}
        </div>
      )}

      <FundamentacoesMotor />
    </>
  );
}

function FundamentacoesMotor() {
  const [r, setR] = useState<RespostaConsulta<FundamentacaoMotor[]> | null>(null);
  const [erro, setErro] = useState<unknown>(null);
  const [filtro, setFiltro] = useState('');
  const [carregando, setCarregando] = useState(false);
  const norm = (s: string) => s.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
  const lista = (r?.dados ?? []).filter((f) => {
    if (!filtro) return true;
    const t = norm(filtro);
    return (
      f.codigoClassificacaoTributaria.includes(t) ||
      norm(f.descricaoClassificacaoTributaria).includes(t) ||
      norm(f.textoCurto).includes(t) ||
      norm(f.texto).includes(t)
    );
  });
  return (
    <section className="bloco">
      <div className="bloco-titulo">
        <h2>Fundamentações legais do IBS/CBS (motor oficial)</h2>
        {!r && (
          <button
            type="button"
            className="secundario"
            onClick={async () => {
              setCarregando(true);
              try {
                setR(await obter('/api/consulta/fundamentacoes'));
              } catch (e) {
                setErro(e);
              } finally {
                setCarregando(false);
              }
            }}
          >
            Carregar fundamentações
          </button>
        )}
      </div>
      <p className="texto-suave">
        Dispositivos da LC 214/2025 vinculados a cada classificação tributária (cClassTrib), conforme a base da
        calculadora oficial.
      </p>
      {carregando && <Carregando />}
      <ErroRequisicao erro={erro} />
      {r && (
        <>
          <Campo id="fund-filtro" rotulo="Filtrar por cClassTrib, artigo ou palavra">
            <input id="fund-filtro" value={filtro} onChange={(e) => setFiltro(e.target.value)} />
          </Campo>
          <div className="tabela-wrap" style={{ maxHeight: 520, overflow: 'auto', marginTop: '0.6rem' }}>
            <table>
              <thead>
                <tr>
                  <th>cClassTrib</th>
                  <th>CST</th>
                  <th>Descrição</th>
                  <th>Dispositivo</th>
                </tr>
              </thead>
              <tbody>
                {lista.slice(0, 200).map((f) => (
                  <tr key={f.codigoClassificacaoTributaria + f.textoCurto}>
                    <td className="mono">{f.codigoClassificacaoTributaria}</td>
                    <td className="mono">{f.codigoSituacaoTributaria}</td>
                    <td>{f.descricaoClassificacaoTributaria}</td>
                    <td>
                      <details>
                        <summary>{f.textoCurto}</summary>
                        <div className="pre">{f.texto}</div>
                      </details>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {lista.length > 200 && <p className="texto-suave">Mostrando 200 de {lista.length}. Refine o filtro.</p>}
          <Fontes fontes={r.fontes} dataReferencia={r.dataReferencia} />
        </>
      )}
    </section>
  );
}
