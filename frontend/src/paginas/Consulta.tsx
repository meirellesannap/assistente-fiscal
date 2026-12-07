import { useState, type FormEvent, type ReactNode } from 'react';
import FichaCadastral from '../componentes/FichaCadastral';
import { ChipsRetencoes, useNaturezas, type NaturezaRendimento } from '../componentes/Naturezas';
import { obter, type Regra, type RespostaConsulta, type ResultadoCnpj } from '../api';
import {
  Avisos,
  Cabecalho,
  Campo,
  Carregando,
  ErroRequisicao,
  Fontes,
  ListaFundamentacao,
  Mensagem,
  SeletorMunicipio,
  SeloTipo,
  SeloValidacao,
} from '../componentes/Comuns';
import {
  cnpjValido,
  dataHora,
  dataParaIso,
  isoParaData,
  limparCnpj,
  mascararCnpj,
  mascararCodigoServico,
  mascararData,
  mascararNbs,
  soDigitos,
} from '../util/mascaras';

type Aba = 'cnpj' | 'cnae' | 'servico' | 'natureza' | 'nbs' | 'ncm' | 'cst' | 'aliquotas' | 'simples' | 'tributo';

/** As consultas mais usadas ficam sempre visíveis; as demais, em "Mais consultas". */
const ABAS: { id: Aba; rotulo: string }[] = [
  { id: 'cnpj', rotulo: 'CNPJ' },
  { id: 'servico', rotulo: 'Código de serviço' },
  { id: 'natureza', rotulo: 'Natureza do rendimento' },
  { id: 'nbs', rotulo: 'NBS' },
  { id: 'cst', rotulo: 'CST / cClassTrib' },
];
const MAIS_ABAS: { id: Aba; rotulo: string }[] = [
  { id: 'cnae', rotulo: 'CNAE' },
  { id: 'ncm', rotulo: 'NCM' },
  { id: 'aliquotas', rotulo: 'Município e alíquotas' },
  { id: 'simples', rotulo: 'Simples Nacional' },
  { id: 'tributo', rotulo: 'Tributo e regras' },
];

export default function Consulta() {
  const [aba, setAba] = useState<Aba>('cnpj');
  const [mais, setMais] = useState(false);
  const visiveis = mais || MAIS_ABAS.some((a) => a.id === aba) ? [...ABAS, ...MAIS_ABAS] : ABAS;
  return (
    <>
      <Cabecalho titulo="Consulta tributária">Escolha o que quer consultar. Cada resposta mostra a fonte e a data.</Cabecalho>
      <div className="abas" role="tablist">
        {visiveis.map((a) => (
          <button key={a.id} role="tab" aria-selected={aba === a.id} className={aba === a.id ? 'ativa' : ''} onClick={() => setAba(a.id)}>
            {a.rotulo}
          </button>
        ))}
        {visiveis === ABAS && (
          <button type="button" className="mais-abas" onClick={() => setMais(true)}>
            Mais consultas ▾
          </button>
        )}
      </div>
      {aba === 'cnpj' && <ConsultaCnpj />}
      {aba === 'cnae' && <ConsultaCnae />}
      {aba === 'servico' && <ConsultaServico />}
      {aba === 'natureza' && <ConsultaNatureza />}
      {aba === 'nbs' && <ConsultaNbs />}
      {aba === 'ncm' && <ConsultaNcm />}
      {aba === 'cst' && <ConsultaCst />}
      {aba === 'aliquotas' && <ConsultaAliquotas />}
      {aba === 'simples' && <ConsultaSimples />}
      {aba === 'tributo' && <ConsultaTributo />}
    </>
  );
}

/** Hook simples de consulta: guarda apenas o último resultado em memória. */
function useConsulta<T>() {
  const [dados, setDados] = useState<T | null>(null);
  const [erro, setErro] = useState<unknown>(null);
  const [carregando, setCarregando] = useState(false);
  async function executar(p: Promise<T>) {
    setCarregando(true);
    setErro(null);
    setDados(null);
    try {
      setDados(await p);
    } catch (e) {
      setErro(e);
    } finally {
      setCarregando(false);
    }
  }
  return { dados, erro, carregando, executar };
}

function CampoData({ valor, aoMudar, erro }: { valor: string; aoMudar: (v: string) => void; erro?: string }) {
  return (
    <Campo id="data-ref" rotulo="Vigência em" opcional erro={erro} ajuda="Data de referência. Vazio = hoje.">
      <input id="data-ref" value={valor} placeholder="dd/mm/aaaa" inputMode="numeric" onChange={(e) => aoMudar(mascararData(e.target.value))} />
    </Campo>
  );
}

function Formulario({ aoEnviar, children, rotulo = 'Consultar' }: { aoEnviar: () => void; children: ReactNode; rotulo?: string }) {
  return (
    <form
      className="bloco"
      onSubmit={(e: FormEvent) => {
        e.preventDefault();
        aoEnviar();
      }}
    >
      <div className="grade">{children}</div>
      <div className="botoes">
        <button type="submit" className="primario">
          {rotulo}
        </button>
      </div>
    </form>
  );
}

function Resposta<T>({ r, children }: { r: RespostaConsulta<T>; children: ReactNode }) {
  return (
    <div className="bloco">
      <div className="bloco-titulo">
        <h3>Resultado</h3>
        <SeloTipo tipo={r.tipoInformacao} />
      </div>
      {children}
      <Avisos avisos={r.avisos} />
      <Fontes fontes={r.fontes} dataReferencia={r.dataReferencia} />
    </div>
  );
}

function useData() {
  const [data, setData] = useState('');
  const iso = data ? dataParaIso(data) : undefined;
  const erro = data && !iso ? 'Data inválida.' : undefined;
  return { data, setData, iso, erro };
}

// ---------------- CNPJ ----------------
function ConsultaCnpj() {
  const [cnpj, setCnpj] = useState('');
  const [erroCampo, setErroCampo] = useState<string>();
  const c = useConsulta<ResultadoCnpj>();
  return (
    <>
      <Formulario
        aoEnviar={() => {
          if (!cnpjValido(cnpj)) return setErroCampo('CNPJ inválido: confira os dígitos.');
          setErroCampo(undefined);
          c.executar(obter<ResultadoCnpj>(`/api/cnpj/${limparCnpj(cnpj)}`));
        }}
      >
        <Campo id="q-cnpj" rotulo="CNPJ" erro={erroCampo} ajuda="Numérico ou alfanumérico.">
          <input id="q-cnpj" value={cnpj} maxLength={18} placeholder="00.000.000/0000-00" onChange={(e) => setCnpj(mascararCnpj(e.target.value))} />
        </Campo>
      </Formulario>
      {c.carregando && <Carregando />}
      <ErroRequisicao erro={c.erro} />
      {c.dados && (
        <div className="bloco">
          <div className="bloco-titulo">
            <h3>{c.dados.cnpjFormatado ?? c.dados.cnpj}</h3>
            <SeloTipo tipo="CADASTRAL" />
          </div>
          {c.dados.situacao !== 'ENCONTRADO' || !c.dados.dados ? (
            <Mensagem tipo="atencao">{c.dados.mensagem}</Mensagem>
          ) : (
            <>
              <FichaCadastral d={c.dados.dados} />
              {c.dados.dados.aviso && <Mensagem tipo="atencao">{c.dados.dados.aviso}</Mensagem>}
            </>
          )}
          <div className="fontes">
            <strong>Fonte:</strong> {c.dados.dados?.fonte?.nome ?? c.dados.provedor ?? '—'} — consultado em {dataHora(c.dados.consultadoEm)}
          </div>
        </div>
      )}
    </>
  );
}

// ---------------- CNAE ----------------
interface RespostaCnae {
  codigo: string;
  encontrado: boolean;
  descricao?: string;
  classe?: string;
  secao?: string;
  atividades?: string[];
  fonte: { nome: string; url?: string; consultadoEm?: string; oficial: boolean };
  mensagem?: string;
}

function ConsultaCnae() {
  const [codigo, setCodigo] = useState('');
  const c = useConsulta<RespostaCnae>();
  return (
    <>
      <Formulario aoEnviar={() => soDigitos(codigo, 7).length >= 5 && c.executar(obter(`/api/consulta/cnae/${soDigitos(codigo, 7)}`))}>
        <Campo id="q-cnae" rotulo="Código CNAE" ajuda="Subclasse com 7 dígitos (ex.: 8630503).">
          <input id="q-cnae" value={codigo} inputMode="numeric" onChange={(e) => setCodigo(soDigitos(e.target.value, 7))} />
        </Campo>
      </Formulario>
      {c.carregando && <Carregando />}
      <ErroRequisicao erro={c.erro} />
      {c.dados && (
        <div className="bloco">
          <div className="bloco-titulo">
            <h3>CNAE {c.dados.codigo}</h3>
            <SeloTipo tipo="CADASTRAL" />
          </div>
          {!c.dados.encontrado ? (
            <Mensagem tipo="atencao">{c.dados.mensagem ?? 'CNAE não encontrado.'}</Mensagem>
          ) : (
            <dl className="lista-dados">
              <dt>Descrição</dt>
              <dd>{c.dados.descricao}</dd>
              {c.dados.classe && (
                <>
                  <dt>Classe</dt>
                  <dd>{c.dados.classe}</dd>
                </>
              )}
              {c.dados.secao && (
                <>
                  <dt>Seção</dt>
                  <dd>{c.dados.secao}</dd>
                </>
              )}
              {c.dados.atividades && c.dados.atividades.length > 0 && (
                <>
                  <dt>Atividades compreendidas</dt>
                  <dd>{c.dados.atividades.slice(0, 15).join('; ')}</dd>
                </>
              )}
            </dl>
          )}
          {c.dados.encontrado && c.dados.mensagem && <Mensagem tipo="info">{c.dados.mensagem}</Mensagem>}
          <Fontes fontes={[c.dados.fonte]} />
        </div>
      )}
    </>
  );
}

// ---------------- Serviço LC 116 ----------------
interface DadosServico {
  servico: { codigo: string; descricao: string; inicioVigencia?: string; fimVigencia?: string };
  nbsRelacionadas: { nbs: string; descricao: string }[];
  localIncidenciaIss: { local: string; regra: string; questionado: boolean };
  tomadorResponsavelPelaLc116: boolean;
  retencoes?: {
    iss: string;
    naturezas: NaturezaRendimento[];
    observacaoNatureza?: string;
    inss: string;
    simples: string;
  };
}

function ConsultaServico() {
  const [codigo, setCodigo] = useState('');
  const [busca, setBusca] = useState('');
  const d = useData();
  const c = useConsulta<RespostaConsulta<DadosServico>>();
  const lista = useConsulta<RespostaConsulta<{ codigo: string; descricao: string }[]>>();
  const termo = busca.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
  const filtrados = (lista.dados?.dados ?? []).filter(
    (s) => !termo || s.codigo.startsWith(termo) || s.descricao.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().includes(termo),
  );
  return (
    <>
      <Formulario aoEnviar={() => /^\d{1,2}\.\d{2}$/.test(codigo) && c.executar(obter(`/api/consulta/servicos/${codigo}`, { data: d.iso }))}>
        <Campo id="q-serv" rotulo="Subitem da LC 116/2003" ajuda="Ex.: 4.03, 7.02, 17.05.">
          <input id="q-serv" value={codigo} onChange={(e) => setCodigo(mascararCodigoServico(e.target.value))} />
        </Campo>
        <CampoData valor={d.data} aoMudar={d.setData} erro={d.erro} />
      </Formulario>
      {c.carregando && <Carregando />}
      <ErroRequisicao erro={c.erro} />
      {c.dados && (
        <Resposta r={c.dados}>
          <dl className="lista-dados">
            <dt>Subitem</dt>
            <dd>
              <strong>{c.dados.dados.servico.codigo}</strong> — {c.dados.dados.servico.descricao}
            </dd>
            <dt>Local do ISS</dt>
            <dd>
              {c.dados.dados.localIncidenciaIss.local}
              <span className="texto-suave"> ({c.dados.dados.localIncidenciaIss.regra})</span>
              {c.dados.dados.localIncidenciaIss.questionado && <span className="etiqueta pendente">Questionado no STF</span>}
            </dd>
          </dl>
          {c.dados.dados.retencoes && <RetencoesDoServico r={c.dados.dados.retencoes} />}
          {c.dados.dados.nbsRelacionadas.length > 0 && (
            <details style={{ marginTop: '0.8rem' }}>
              <summary>NBS correlacionadas ({c.dados.dados.nbsRelacionadas.length})</summary>
              <div className="tabela-wrap">
                <table>
                  <tbody>
                    {c.dados.dados.nbsRelacionadas.map((n) => (
                      <tr key={n.nbs}>
                        <td className="mono" style={{ width: 120 }}>
                          {mascararNbs(n.nbs)}
                        </td>
                        <td>{n.descricao}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </details>
          )}
        </Resposta>
      )}
      <div className="bloco">
        <div className="bloco-titulo">
          <h3>Lista de serviços</h3>
          {!lista.dados && (
            <button type="button" className="secundario" onClick={() => lista.executar(obter('/api/consulta/servicos', { data: d.iso }))}>
              Carregar a lista completa
            </button>
          )}
        </div>
        {lista.carregando && <Carregando />}
        <ErroRequisicao erro={lista.erro} />
        {lista.dados && (
          <>
            <Campo id="q-serv-busca" rotulo="Filtrar por palavra ou código">
              <input id="q-serv-busca" value={busca} onChange={(e) => setBusca(e.target.value)} />
            </Campo>
            <div className="tabela-wrap" style={{ maxHeight: 420, overflow: 'auto', marginTop: '0.6rem' }}>
              <table>
                <tbody>
                  {filtrados.map((s) => (
                    <tr key={s.codigo} className={s.codigo.includes('.') ? '' : 'grupo'}>
                      <td className="mono" style={{ width: 70 }}>
                        {s.codigo}
                      </td>
                      <td>{s.descricao}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Fontes fontes={lista.dados.fontes} />
          </>
        )}
      </div>
    </>
  );
}

/** Quais tributos o tomador pessoa jurídica retém por lei neste serviço. */
function RetencoesDoServico({ r }: { r: NonNullable<DadosServico['retencoes']> }) {
  return (
    <div className="caixa-retencoes" style={{ marginTop: '0.9rem' }}>
      <h4 style={{ margin: '0 0 0.5rem' }}>Retenções na fonte (tomador pessoa jurídica)</h4>
      <dl className="lista-dados">
        <dt>ISS</dt>
        <dd>{r.iss}</dd>
        <dt>Federais</dt>
        <dd>
          {r.naturezas.length === 0 ? (
            <span>
              Dependem da natureza do rendimento, que não foi identificada automaticamente para este serviço. Veja a tabela
              completa na aba "Natureza do rendimento".
            </span>
          ) : (
            r.naturezas.map((n) => (
              <div key={n.codigo} style={{ marginBottom: '0.45rem' }}>
                <div>
                  Natureza <strong>{n.codigo}</strong> — {n.descricao}
                </div>
                <ChipsRetencoes natureza={n} />
                {n.observacao && <div className="ajuda">{n.observacao}</div>}
              </div>
            ))
          )}
          {r.observacaoNatureza && <div className="ajuda">{r.observacaoNatureza}</div>}
        </dd>
        <dt>INSS</dt>
        <dd>{r.inss}</dd>
      </dl>
      <p className="ajuda" style={{ margin: '0.4rem 0 0' }}>
        {r.simples}. A natureza é sugerida pelo código de serviço: confirme pelo serviço efetivamente contratado.
      </p>
    </div>
  );
}

// ---------------- Natureza do rendimento ----------------
function ConsultaNatureza() {
  const r = useNaturezas();
  const [busca, setBusca] = useState('');
  const termo = busca.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase();
  const lista = (r?.dados.naturezas ?? []).filter(
    (n) => !termo || n.codigo.includes(termo) || n.descricao.normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().includes(termo),
  );
  if (!r) return <Carregando />;
  return (
    <Resposta r={r}>
      <Campo id="q-nat" rotulo="Filtrar por código ou palavra" ajuda="Ex.: contabilidade, limpeza, 15015.">
        <input id="q-nat" value={busca} onChange={(e) => setBusca(e.target.value)} />
      </Campo>
      <div className="tabela-wrap" style={{ marginTop: '0.6rem' }}>
        <table>
          <thead>
            <tr>
              <th style={{ width: 80 }}>Código</th>
              <th>Natureza do rendimento</th>
              <th style={{ width: '34%' }}>Retenções previstas</th>
            </tr>
          </thead>
          <tbody>
            {lista.map((n) => (
              <tr key={n.codigo}>
                <td className="mono">{n.codigo}</td>
                <td>
                  {n.descricao}
                  {n.observacao && <div className="ajuda">{n.observacao}</div>}
                </td>
                <td>
                  <ChipsRetencoes natureza={n} />
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </Resposta>
  );
}

// ---------------- NBS ----------------
interface DadosNbs {
  codigo: string;
  nbs: Record<string, unknown>;
  classificacoesNfse: {
    codigoSituacaoTributaria: string;
    descricaoSituacaoTributaria: string;
    codigoClassificacaoTributaria: string;
    descricaoClassificacaoTributaria: string;
  }[];
  indicadoresOperacao: Record<string, string>[];
  servicosLc116: { codigo: string; descricao: string }[];
}

function ConsultaNbs() {
  const [nbs, setNbs] = useState('');
  const d = useData();
  const c = useConsulta<RespostaConsulta<DadosNbs>>();
  return (
    <>
      <Formulario aoEnviar={() => soDigitos(nbs, 9).length === 9 && c.executar(obter(`/api/consulta/nbs/${soDigitos(nbs, 9)}`, { data: d.iso }))}>
        <Campo id="q-nbs" rotulo="NBS" ajuda="9 dígitos, ex.: 1.2301.21.00">
          <input id="q-nbs" value={nbs} inputMode="numeric" onChange={(e) => setNbs(mascararNbs(e.target.value))} />
        </Campo>
        <CampoData valor={d.data} aoMudar={d.setData} erro={d.erro} />
      </Formulario>
      {c.carregando && <Carregando />}
      <ErroRequisicao erro={c.erro} />
      {c.dados && (
        <Resposta r={c.dados}>
          <TabelaChaveValor obj={c.dados.dados.nbs} />
          <h4 style={{ marginTop: '1rem' }}>Classificações tributárias admitidas na NFS-e</h4>
          {c.dados.dados.classificacoesNfse.length === 0 ? (
            <p className="texto-suave">Nenhuma na data.</p>
          ) : (
            <div className="tabela-wrap">
              <table>
                <thead>
                  <tr>
                    <th>CST</th>
                    <th>cClassTrib</th>
                    <th>Descrição</th>
                  </tr>
                </thead>
                <tbody>
                  {c.dados.dados.classificacoesNfse.map((k) => (
                    <tr key={k.codigoClassificacaoTributaria}>
                      <td>
                        {k.codigoSituacaoTributaria} — {k.descricaoSituacaoTributaria}
                      </td>
                      <td className="mono">{k.codigoClassificacaoTributaria}</td>
                      <td>{k.descricaoClassificacaoTributaria}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          {c.dados.dados.indicadoresOperacao.length > 0 && (
            <>
              <h4 style={{ marginTop: '1rem' }}>Indicadores de operação (local de incidência do IBS/CBS)</h4>
              <div className="tabela-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>cIndOp</th>
                      <th>Tipo de operação</th>
                      <th>Local de incidência</th>
                      <th>Local de fornecimento</th>
                    </tr>
                  </thead>
                  <tbody>
                    {c.dados.dados.indicadoresOperacao.map((o) => (
                      <tr key={o.cIndOp}>
                        <td className="mono">{o.cIndOp}</td>
                        <td>{o.tipoOperacao}</td>
                        <td>{o.localIncidencia}</td>
                        <td>{o.localFornecimento}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </>
          )}
          {c.dados.dados.servicosLc116.length > 0 && (
            <p style={{ marginTop: '1rem' }}>
              <strong>Subitens da LC 116 correlacionados:</strong>{' '}
              {c.dados.dados.servicosLc116.map((s) => `${s.codigo} (${s.descricao.slice(0, 60)}${s.descricao.length > 60 ? '…' : ''})`).join('; ')}
            </p>
          )}
        </Resposta>
      )}
    </>
  );
}

// ---------------- NCM ----------------
function ConsultaNcm() {
  const [ncm, setNcm] = useState('');
  const d = useData();
  const c = useConsulta<RespostaConsulta<Record<string, unknown>>>();
  return (
    <>
      <Formulario aoEnviar={() => ncm.length === 8 && c.executar(obter(`/api/consulta/ncm/${ncm}`, { data: d.iso }))}>
        <Campo id="q-ncm" rotulo="NCM" ajuda="8 dígitos (mercadorias).">
          <input id="q-ncm" value={ncm} inputMode="numeric" onChange={(e) => setNcm(soDigitos(e.target.value, 8))} />
        </Campo>
        <CampoData valor={d.data} aoMudar={d.setData} erro={d.erro} />
      </Formulario>
      {c.carregando && <Carregando />}
      <ErroRequisicao erro={c.erro} />
      {c.dados && (
        <Resposta r={c.dados}>
          <TabelaChaveValor obj={c.dados.dados} />
        </Resposta>
      )}
    </>
  );
}

// ---------------- CST / cClassTrib ----------------
interface Cst {
  codigo: string;
  descricao: string;
  classificacoesTributarias: { codigo?: string; descricao?: string }[] | string[];
}

function ConsultaCst() {
  const [cclass, setCclass] = useState('');
  const d = useData();
  const lista = useConsulta<RespostaConsulta<Cst[]>>();
  const c = useConsulta<RespostaConsulta<{ classificacao: Record<string, unknown>; fundamentacao?: Record<string, string> }>>();
  return (
    <>
      <Formulario aoEnviar={() => cclass.length === 6 && c.executar(obter(`/api/consulta/cclasstrib/${cclass}`, { data: d.iso }))}>
        <Campo id="q-cct" rotulo="cClassTrib" ajuda="6 dígitos, ex.: 200029.">
          <input id="q-cct" value={cclass} inputMode="numeric" onChange={(e) => setCclass(soDigitos(e.target.value, 6))} />
        </Campo>
        <CampoData valor={d.data} aoMudar={d.setData} erro={d.erro} />
      </Formulario>
      {c.carregando && <Carregando />}
      <ErroRequisicao erro={c.erro} />
      {c.dados && (
        <Resposta r={c.dados}>
          <TabelaChaveValor obj={c.dados.dados.classificacao} />
          {c.dados.dados.fundamentacao && (
            <>
              <h4 style={{ marginTop: '1rem' }}>Fundamentação legal (motor oficial)</h4>
              <p>
                <strong>{c.dados.dados.fundamentacao.textoCurto}</strong> — {c.dados.dados.fundamentacao.conjuntoTributo}
              </p>
              <div className="pre">{c.dados.dados.fundamentacao.texto}</div>
            </>
          )}
        </Resposta>
      )}
      <div className="bloco">
        <div className="bloco-titulo">
          <h3>Situações tributárias (CST) do IBS/CBS</h3>
          {!lista.dados && (
            <button type="button" className="secundario" onClick={() => lista.executar(obter('/api/consulta/cst', { data: d.iso }))}>
              Listar CST
            </button>
          )}
        </div>
        {lista.carregando && <Carregando />}
        <ErroRequisicao erro={lista.erro} />
        {lista.dados && (
          <>
            <div className="tabela-wrap">
              <table>
                <thead>
                  <tr>
                    <th>CST</th>
                    <th>Descrição</th>
                    <th>cClassTrib vinculadas</th>
                  </tr>
                </thead>
                <tbody>
                  {lista.dados.dados.map((s) => (
                    <tr key={s.codigo}>
                      <td className="mono">{s.codigo}</td>
                      <td>{s.descricao}</td>
                      <td className="mono" style={{ fontSize: '0.8rem' }}>
                        {(s.classificacoesTributarias as unknown[])
                          .map((k) => (typeof k === 'string' ? k : (k as { codigo?: string }).codigo))
                          .join(', ')}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Fontes fontes={lista.dados.fontes} dataReferencia={lista.dados.dataReferencia} />
          </>
        )}
      </div>
    </>
  );
}

// ---------------- Alíquotas por município ----------------
function ConsultaAliquotas() {
  const [uf, setUf] = useState('');
  const [mun, setMun] = useState('');
  const d = useData();
  const c = useConsulta<RespostaConsulta<{ cbs?: number | null; ibsEstadual?: number | null; ibsMunicipal?: number | null }>>();
  const fmt = (v?: number | null) => (v == null ? 'Não publicada na base oficial' : `${String(v).replace('.', ',')}%`);
  return (
    <>
      <Formulario aoEnviar={() => mun && c.executar(obter('/api/consulta/aliquotas', { municipio: mun, data: d.iso }))}>
        <SeletorMunicipio id="q-mun" rotulo="Município" uf={uf} municipio={mun} aoMudarUf={setUf} aoMudarMunicipio={setMun} />
        <CampoData valor={d.data} aoMudar={d.setData} erro={d.erro} />
      </Formulario>
      {c.carregando && <Carregando />}
      <ErroRequisicao erro={c.erro} />
      {c.dados && (
        <Resposta r={c.dados}>
          <dl className="lista-dados">
            <dt>CBS (União)</dt>
            <dd>{fmt(c.dados.dados.cbs)}</dd>
            <dt>IBS estadual</dt>
            <dd>{fmt(c.dados.dados.ibsEstadual)}</dd>
            <dt>IBS municipal</dt>
            <dd>{fmt(c.dados.dados.ibsMunicipal)}</dd>
            <dt>Código IBGE</dt>
            <dd className="mono">{mun}</dd>
          </dl>
        </Resposta>
      )}
    </>
  );
}

// ---------------- Simples Nacional ----------------
interface Atividade {
  codigo: string;
  descricao: string;
  rotuloAnexo?: string;
  sujeitaFatorR?: boolean;
  tpDocsAdmissiveis?: string[];
}

function ConsultaSimples() {
  const d = useData();
  const c = useConsulta<RespostaConsulta<Atividade[]>>();
  return (
    <>
      <Formulario aoEnviar={() => c.executar(obter('/api/consulta/simples/atividades', { data: d.iso ?? '2027-01-01', tpDoc: '91' }))} rotulo="Listar atividades">
        <CampoData valor={d.data} aoMudar={d.setData} erro={d.erro} />
        <div className="campo amplo">
          <span className="ajuda">
            Atividades do Simples Nacional admitidas na NFS-e, segundo a calculadora oficial do Simples. O cálculo de
            CBS/IBS no Simples vale para fatos geradores a partir de 01/01/2027 (sem data, consulta-se 01/01/2027).
          </span>
        </div>
      </Formulario>
      {c.carregando && <Carregando />}
      <ErroRequisicao erro={c.erro} />
      {c.dados && (
        <Resposta r={c.dados}>
          {c.dados.dados.length === 0 ? (
            <p className="texto-suave">Nenhuma atividade vigente na data.</p>
          ) : (
            <div className="tabela-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Código</th>
                    <th>Atividade</th>
                    <th>Anexo</th>
                    <th>Fator r</th>
                    <th>Documentos</th>
                  </tr>
                </thead>
                <tbody>
                  {c.dados.dados.map((a) => (
                    <tr key={a.codigo}>
                      <td className="mono">{a.codigo}</td>
                      <td>{a.descricao}</td>
                      <td>{a.rotuloAnexo ?? '—'}</td>
                      <td>{a.sujeitaFatorR ? 'Sim' : 'Não'}</td>
                      <td>{(a.tpDocsAdmissiveis ?? []).join(', ') || 'Todos'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </Resposta>
      )}
    </>
  );
}

// ---------------- Tributo e regras ----------------
function ConsultaTributo() {
  const [tributo, setTributo] = useState('');
  const d = useData();
  const c = useConsulta<{ regras: Regra[]; versaoCatalogo: string }>();
  const ref = d.iso;
  const vigente = (r: Regra) => !ref || ((!r.vigenciaInicio || r.vigenciaInicio <= ref) && (!r.vigenciaFim || r.vigenciaFim >= ref));
  const regras = (c.dados?.regras ?? []).filter((r) => (!tributo || r.tributo.includes(tributo)) && vigente(r));
  return (
    <>
      <Formulario aoEnviar={() => c.executar(obter('/api/regras'))} rotulo="Ver regras">
        <Campo id="q-trib" rotulo="Tributo">
          <select id="q-trib" value={tributo} onChange={(e) => setTributo(e.target.value)}>
            <option value="">Todos</option>
            {['ISS', 'IRRF', 'PIS', 'COFINS', 'CSLL', 'INSS', 'CBS', 'IBS'].map((t) => (
              <option key={t}>{t}</option>
            ))}
          </select>
        </Campo>
        <CampoData valor={d.data} aoMudar={d.setData} erro={d.erro} />
      </Formulario>
      {c.carregando && <Carregando />}
      <ErroRequisicao erro={c.erro} />
      {c.dados && (
        <div className="bloco">
          <div className="bloco-titulo">
            <h3>Regras aplicadas pela ferramenta ({regras.length})</h3>
            <SeloTipo tipo="NORMATIVA" />
          </div>
          <TabelaRegras regras={regras} />
          <p className="fontes">Catálogo de regras versão {c.dados.versaoCatalogo}.</p>
        </div>
      )}
    </>
  );
}

export function TabelaRegras({ regras }: { regras: Regra[] }) {
  return (
    <div className="tabela-wrap">
      <table>
        <thead>
          <tr>
            <th>Regra</th>
            <th>Tributo</th>
            <th>Descrição</th>
            <th>Fundamentação</th>
            <th>Vigência</th>
            <th>Validação</th>
          </tr>
        </thead>
        <tbody>
          {regras.map((r) => (
            <tr key={r.id}>
              <td>
                <strong>{r.titulo}</strong>
                <div className="mono texto-suave">
                  {r.id} · v{r.versao}
                </div>
              </td>
              <td>{r.tributo}</td>
              <td>{r.descricao}</td>
              <td>
                <ListaFundamentacao itens={r.fundamentacao} />
              </td>
              <td>
                {isoParaData(r.vigenciaInicio) || '—'}
                {r.vigenciaFim ? ` a ${isoParaData(r.vigenciaFim)}` : ' em diante'}
              </td>
              <td>
                <SeloValidacao status={r.statusValidacao} />
                {r.responsavelAprovacao && (
                  <div className="texto-suave">
                    {r.responsavelAprovacao} {r.dataAprovacao && `em ${isoParaData(r.dataAprovacao)}`}
                  </div>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

const ROTULOS: Record<string, string> = {
  capitulo: 'Capítulo',
  item: 'Item',
  posicao: 'Posição',
  subposicao: 'Subposição',
  descricao: 'Descrição',
  codigo: 'Código',
  temAliquotaAdValorem: 'Tem alíquota ad valorem',
  tributadoPeloImpostoSeletivo: 'Tributado pelo Imposto Seletivo',
  descricaoTratamentoTributario: 'Tratamento tributário',
  percentualReducaoCbs: 'Redução CBS (%)',
  percentualReducaoIbsUf: 'Redução IBS estadual (%)',
  percentualReducaoIbsMun: 'Redução IBS municipal (%)',
  creditoOperacaoAntecedente: 'Crédito da operação antecedente',
  dataAtualizacao: 'Atualizado em',
  nomenclatura: 'Nomenclatura',
  inicioVigencia: 'Início da vigência',
  fimVigencia: 'Fim da vigência',
};

function TabelaChaveValor({ obj }: { obj: Record<string, unknown> }) {
  const formatar = (v: unknown): string => {
    if (v === true) return 'Sim';
    if (v === false) return 'Não';
    if (v == null) return '—';
    if (typeof v === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(v)) return isoParaData(v);
    if (typeof v === 'object') return JSON.stringify(v);
    return String(v);
  };
  return (
    <dl className="lista-dados">
      {Object.entries(obj ?? {})
        .filter(([, v]) => v !== null && v !== undefined && v !== '')
        .map(([k, v]) => (
          <div key={k} style={{ display: 'contents' }}>
            <dt>{ROTULOS[k] ?? k.replace(/([A-Z])/g, ' $1').replace(/^./, (s) => s.toUpperCase())}</dt>
            <dd>{formatar(v)}</dd>
          </div>
        ))}
    </dl>
  );
}
