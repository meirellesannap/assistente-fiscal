import { useEffect, useState } from 'react';
import { enviar, obter, type Fundamentacao } from '../api';
import {
  Cabecalho,
  Campo,
  Carregando,
  ErroRequisicao,
  ListaFundamentacao,
  Mensagem,
  SeletorMunicipio,
  SeloTipo,
  SeloValidacao,
} from '../componentes/Comuns';
import {
  dataHora,
  dataParaIso,
  mascararData,
  mascararNbs,
  mascararPercentual,
  mascararValor,
  moeda,
  percentualParaNumero,
  soDigitos,
  valorParaNumero,
} from '../util/mascaras';

interface Etapa {
  periodo: string;
  titulo: string;
  cbs?: string;
  ibs?: string;
  impostoSeletivo?: string;
  tributosAtuais?: string;
  destaques?: string[];
}

interface Transicao {
  statusValidacao: string;
  fundamentacao: Fundamentacao[];
  observacao?: string;
  etapas: Etapa[];
}

interface ResultadoSimulacao {
  httpStatus: number;
  simulado: boolean;
  resposta: {
    objetos?: {
      estadoItem: string;
      erros?: { code?: string; title?: string; detail?: string }[];
      tribCalc?: {
        IBSCBS?: {
          CST?: string;
          cClassTrib?: string;
          gIBSCBS?: {
            vBC?: string;
            vIBS?: string;
            gCBS?: { pCBS?: string; vCBS?: string; gRed?: { pRedAliq?: string; pAliqEfet?: string } };
            gIBSUF?: { pIBSUF?: string; vIBSUF?: string; gRed?: { pAliqEfet?: string } };
            gIBSMun?: { pIBSMun?: string; vIBSMun?: string; gRed?: { pAliqEfet?: string } };
          };
          memoriaCalculo?: Record<string, string>;
        };
      };
    }[];
    erros?: { code?: string; title?: string; detail?: string }[];
    detail?: string;
    title?: string;
  };
  fonte: { nome: string; url?: string; consultadoEm?: string };
}

export default function Reforma() {
  const [transicao, setTransicao] = useState<Transicao | null>(null);
  const [erroT, setErroT] = useState<unknown>(null);
  useEffect(() => {
    obter<Transicao>('/api/reforma/transicao').then(setTransicao).catch(setErroT);
  }, []);

  return (
    <>
      <Cabecalho titulo="Reforma Tributária do Consumo">
        Cronograma de transição da EC 132/2023 e da LC 214/2025, e simulação pontual de CBS/IBS na calculadora oficial
        da Receita Federal.
      </Cabecalho>

      <section className="bloco">
        <div className="bloco-titulo">
          <h2>Cronograma de transição</h2>
          {transicao && <SeloValidacao status={transicao.statusValidacao} />}
        </div>
        <ErroRequisicao erro={erroT} />
        {!transicao && !erroT && <Carregando />}
        {transicao && (
          <>
            <div className="linha-tempo">
              {transicao.etapas.map((e) => (
                <div className="etapa-t" key={e.periodo}>
                  <div>
                    <div className="periodo">{e.periodo}</div>
                    <div className="texto-suave">{e.titulo}</div>
                  </div>
                  <div>
                    <dl className="lista-dados">
                      {e.cbs && (
                        <>
                          <dt>CBS</dt>
                          <dd>{e.cbs}</dd>
                        </>
                      )}
                      {e.ibs && (
                        <>
                          <dt>IBS</dt>
                          <dd>{e.ibs}</dd>
                        </>
                      )}
                      {e.impostoSeletivo && (
                        <>
                          <dt>Imposto Seletivo</dt>
                          <dd>{e.impostoSeletivo}</dd>
                        </>
                      )}
                      {e.tributosAtuais && (
                        <>
                          <dt>Tributos atuais</dt>
                          <dd>{e.tributosAtuais}</dd>
                        </>
                      )}
                    </dl>
                    {e.destaques && e.destaques.length > 0 && (
                      <ul style={{ margin: '0.4rem 0 0', paddingLeft: '1.1rem', fontSize: '0.88rem' }}>
                        {e.destaques.map((d, i) => (
                          <li key={i}>{d}</li>
                        ))}
                      </ul>
                    )}
                  </div>
                </div>
              ))}
            </div>
            {transicao.observacao && <Mensagem tipo="info">{transicao.observacao}</Mensagem>}
            <div className="fontes">
              <strong>Fundamentação:</strong>
              <ListaFundamentacao itens={transicao.fundamentacao} />
            </div>
          </>
        )}
      </section>

      <Simulador />
    </>
  );
}

function Simulador() {
  const [s, setS] = useState({
    data: '',
    uf: '',
    municipio: '',
    nbs: '',
    cst: '',
    cClassTrib: '',
    base: '',
    cbs: '',
    ibsUf: '',
    ibsMun: '',
  });
  const [erros, setErros] = useState<Record<string, string>>({});
  const [carregando, setCarregando] = useState(false);
  const [erro, setErro] = useState<unknown>(null);
  const [r, setR] = useState<ResultadoSimulacao | null>(null);
  const set = (k: keyof typeof s, v: string) => setS((a) => ({ ...a, [k]: v }));
  const iso = dataParaIso(s.data);
  const de2027 = !!iso && iso >= '2027-01-01';

  async function simular() {
    const e: Record<string, string> = {};
    if (!iso) e.data = 'Informe uma data válida (dd/mm/aaaa).';
    if (!s.municipio) e.municipio = 'Selecione o município.';
    if (soDigitos(s.nbs, 9).length !== 9) e.nbs = 'A NBS tem 9 dígitos.';
    if (!/^\d{3}$/.test(s.cst)) e.cst = 'O CST tem 3 dígitos.';
    if (!/^\d{6}$/.test(s.cClassTrib)) e.cClassTrib = 'A cClassTrib tem 6 dígitos.';
    if (!valorParaNumero(s.base)) e.base = 'Informe a base de cálculo.';
    if (de2027) {
      for (const k of ['cbs', 'ibsUf', 'ibsMun'] as const) if (percentualParaNumero(s[k]) === undefined) e[k] = 'Informe a alíquota.';
    }
    setErros(e);
    if (Object.keys(e).length) return;
    setCarregando(true);
    setErro(null);
    setR(null);
    try {
      setR(
        await enviar<ResultadoSimulacao>('/api/reforma/simular', {
          data: iso,
          municipio: Number(s.municipio),
          nbs: soDigitos(s.nbs, 9),
          cst: s.cst,
          cClassTrib: s.cClassTrib,
          baseCalculo: valorParaNumero(s.base),
          aliquotaCbs: de2027 ? percentualParaNumero(s.cbs) : undefined,
          aliquotaIbsEstadual: de2027 ? percentualParaNumero(s.ibsUf) : undefined,
          aliquotaIbsMunicipal: de2027 ? percentualParaNumero(s.ibsMun) : undefined,
        }),
      );
    } catch (x) {
      setErro(x);
    } finally {
      setCarregando(false);
    }
  }

  const item = r?.resposta.objetos?.[0];
  const g = item?.tribCalc?.IBSCBS?.gIBSCBS;
  const errosMotor = item?.erros ?? r?.resposta.erros ?? [];
  const pct = (v?: string) => (v ? `${v.replace('.', ',')}%` : '—');

  return (
    <section className="bloco">
      <div className="bloco-titulo">
        <h2>Simulação de CBS/IBS (serviço)</h2>
        <span className="subtitulo">Calculadora RTC oficial — Regime Regular</span>
      </div>
      <div className="grade">
        <Campo id="sim-data" rotulo="Data do fato gerador" erro={erros.data}>
          <input id="sim-data" value={s.data} placeholder="dd/mm/aaaa" inputMode="numeric" onChange={(e) => set('data', mascararData(e.target.value))} />
        </Campo>
        <SeletorMunicipio
          id="sim"
          rotulo="Município de incidência"
          uf={s.uf}
          municipio={s.municipio}
          aoMudarUf={(v) => set('uf', v)}
          aoMudarMunicipio={(v) => set('municipio', v)}
          erro={erros.municipio}
        />
        <Campo id="sim-nbs" rotulo="NBS" erro={erros.nbs}>
          <input id="sim-nbs" value={s.nbs} inputMode="numeric" onChange={(e) => set('nbs', mascararNbs(e.target.value))} />
        </Campo>
        <Campo id="sim-cst" rotulo="CST" erro={erros.cst}>
          <input id="sim-cst" value={s.cst} inputMode="numeric" onChange={(e) => set('cst', soDigitos(e.target.value, 3))} />
        </Campo>
        <Campo id="sim-cct" rotulo="cClassTrib" erro={erros.cClassTrib}>
          <input id="sim-cct" value={s.cClassTrib} inputMode="numeric" onChange={(e) => set('cClassTrib', soDigitos(e.target.value, 6))} />
        </Campo>
        <Campo id="sim-base" rotulo="Base de cálculo (R$)" erro={erros.base}>
          <input id="sim-base" value={s.base} inputMode="numeric" placeholder="0,00" onChange={(e) => set('base', mascararValor(e.target.value))} />
        </Campo>
        {de2027 && (
          <>
            <Campo id="sim-cbs" rotulo="Alíquota CBS (%)" erro={erros.cbs}>
              <input id="sim-cbs" value={s.cbs} inputMode="decimal" onChange={(e) => set('cbs', mascararPercentual(e.target.value))} />
            </Campo>
            <Campo id="sim-ibsuf" rotulo="Alíquota IBS estadual (%)" erro={erros.ibsUf}>
              <input id="sim-ibsuf" value={s.ibsUf} inputMode="decimal" onChange={(e) => set('ibsUf', mascararPercentual(e.target.value))} />
            </Campo>
            <Campo id="sim-ibsmun" rotulo="Alíquota IBS municipal (%)" erro={erros.ibsMun}>
              <input id="sim-ibsmun" value={s.ibsMun} inputMode="decimal" onChange={(e) => set('ibsMun', mascararPercentual(e.target.value))} />
            </Campo>
          </>
        )}
      </div>
      {de2027 && (
        <Mensagem tipo="atencao">
          A partir de 2027 a base oficial ainda não traz alíquotas de referência: informe as alíquotas nominais. O motor
          marcará o resultado como cálculo simulado.
        </Mensagem>
      )}
      <div className="botoes">
        <button type="button" className="primario" onClick={simular} disabled={carregando}>
          {carregando ? 'Calculando…' : 'Simular no motor oficial'}
        </button>
      </div>
      <ErroRequisicao erro={erro} />
      {r && (
        <div style={{ marginTop: '1rem' }}>
          <div className="bloco-titulo">
            <h3>Resultado {item?.estadoItem && <span className="etiqueta">{item.estadoItem.replace(/_/g, ' ')}</span>}</h3>
            <SeloTipo tipo="CONCLUSAO" />
          </div>
          {r.simulado && <Mensagem tipo="atencao">Cálculo simulado com alíquotas informadas.</Mensagem>}
          {errosMotor.length > 0 && (
            <Mensagem tipo="erro">
              <ul>
                {errosMotor.map((e, i) => (
                  <li key={i}>
                    <code>{e.code}</code> {e.title} {e.detail && `— ${e.detail}`}
                  </li>
                ))}
              </ul>
            </Mensagem>
          )}
          {r.resposta.detail && !errosMotor.length && <Mensagem tipo="erro">{r.resposta.detail}</Mensagem>}
          {g && (
            <div className="tabela-wrap" style={{ maxWidth: 640 }}>
              <table>
                <thead>
                  <tr>
                    <th>Tributo</th>
                    <th>Alíquota</th>
                    <th>Alíquota efetiva</th>
                    <th className="td-num">Valor</th>
                  </tr>
                </thead>
                <tbody>
                  <tr>
                    <td>Base de cálculo</td>
                    <td colSpan={2}></td>
                    <td className="td-num">{moeda(g.vBC)}</td>
                  </tr>
                  <tr>
                    <td>CBS</td>
                    <td>{pct(g.gCBS?.pCBS)}</td>
                    <td>{pct(g.gCBS?.gRed?.pAliqEfet ?? g.gCBS?.pCBS)}</td>
                    <td className="td-num">{moeda(g.gCBS?.vCBS)}</td>
                  </tr>
                  <tr>
                    <td>IBS estadual</td>
                    <td>{pct(g.gIBSUF?.pIBSUF)}</td>
                    <td>{pct(g.gIBSUF?.gRed?.pAliqEfet ?? g.gIBSUF?.pIBSUF)}</td>
                    <td className="td-num">{moeda(g.gIBSUF?.vIBSUF)}</td>
                  </tr>
                  <tr>
                    <td>IBS municipal</td>
                    <td>{pct(g.gIBSMun?.pIBSMun)}</td>
                    <td>{pct(g.gIBSMun?.gRed?.pAliqEfet ?? g.gIBSMun?.pIBSMun)}</td>
                    <td className="td-num">{moeda(g.gIBSMun?.vIBSMun)}</td>
                  </tr>
                </tbody>
              </table>
            </div>
          )}
          {item?.tribCalc?.IBSCBS?.memoriaCalculo && (
            <details style={{ marginTop: '0.6rem' }}>
              <summary>Memória de cálculo do motor</summary>
              {Object.entries(item.tribCalc.IBSCBS.memoriaCalculo).map(([k, v]) => (
                <div key={k} style={{ marginTop: '0.4rem' }}>
                  <strong>{k}</strong>
                  <div className="pre">{v}</div>
                </div>
              ))}
            </details>
          )}
          <div className="fontes">
            <strong>Fonte:</strong>{' '}
            <a href={r.fonte.url} target="_blank" rel="noopener noreferrer">
              {r.fonte.nome}
            </a>
            {r.fonte.consultadoEm && <> — {dataHora(r.fonte.consultadoEm)}</>}
          </div>
        </div>
      )}
    </section>
  );
}
