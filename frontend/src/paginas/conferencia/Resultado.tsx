import { Fragment, useState } from 'react';
import type { ItemConferencia, ResultadoConferencia, StatusItem } from '../../api';
import { Avisos, ListaFundamentacao, Mensagem, ROTULO_STATUS, SeloStatus, SeloValidacao } from '../../componentes/Comuns';
import { dataHora, isoParaData, moeda } from '../../util/mascaras';

const ORDEM: StatusItem[] = [
  'DIVERGENTE',
  'ATENCAO',
  'INFORMACAO_INSUFICIENTE',
  'NAO_SUPORTADO_PELO_MOTOR',
  'CORRETO',
  'NAO_APLICAVEL',
];

export default function ResultadoView({
  resultado,
  aoNovaConferencia,
}: {
  resultado: ResultadoConferencia;
  aoNovaConferencia: () => void;
}) {
  const [filtro, setFiltro] = useState<StatusItem | ''>('');
  const [mostrarOk, setMostrarOk] = useState(false);
  const r = resultado;
  const p = r.resumo.porStatus;
  const tom = p.DIVERGENTE > 0 ? 'erro' : p.ATENCAO + p.INFORMACAO_INSUFICIENTE + p.NAO_SUPORTADO_PELO_MOTOR > 0 ? 'atencao' : 'ok';
  const ehOk = (i: ItemConferencia) => i.status === 'CORRETO' || i.status === 'NAO_APLICAVEL';
  const qtdOk = r.itens.filter(ehOk).length;
  // Sem filtro, os itens corretos ficam recolhidos para a tabela mostrar primeiro o que pede atenção.
  const itens = filtro ? r.itens.filter((i) => i.status === filtro) : mostrarOk ? r.itens : r.itens.filter((i) => !ehOk(i));
  const grupos = [...new Set(itens.map((i) => i.grupo))];

  return (
    <section aria-labelledby="titulo-resultado">
      <div className="bloco">
        <div className="bloco-titulo">
          <h2 id="titulo-resultado">Resultado da conferência</h2>
          <span className="etiqueta tipo">Conclusão da ferramenta</span>
        </div>
        <div className={`conclusao ${tom}`}>{r.resumo.conclusao}</div>
        <div className="resumo-cartoes">
          {ORDEM.map((s) => (
            <button
              type="button"
              key={s}
              className={`cartao ${s}`}
              style={{ textAlign: 'left', cursor: 'pointer', outline: filtro === s ? '2px solid #111' : undefined }}
              onClick={() => setFiltro(filtro === s ? '' : s)}
              aria-pressed={filtro === s}
              title="Filtrar a tabela por este resultado"
            >
              <div className="n">{p[s] ?? 0}</div>
              <div className="r">{ROTULO_STATUS[s]}</div>
            </button>
          ))}
        </div>
        <dl className="lista-dados">
          <dt>Legislação considerada</dt>
          <dd>
            Vigente em {isoParaData(r.dataReferencia)} ({r.dataReferenciaOrigem})
          </dd>
          {r.regimeConsiderado && (
            <>
              <dt>Regime considerado</dt>
              <dd>{r.regimeConsiderado}</dd>
            </>
          )}
          <dt>Processado em</dt>
          <dd>{dataHora(r.processadoEm)}</dd>
        </dl>
        <Avisos avisos={r.avisos} />
        {r.informacoesFaltantes.length > 0 && (
          <Mensagem tipo="info">
            <strong>Informações que permitiriam uma conferência mais completa:</strong>
            <ul>
              {r.informacoesFaltantes.map((i, k) => (
                <li key={k}>{i}</li>
              ))}
            </ul>
          </Mensagem>
        )}
      </div>

      <div className="bloco">
        <div className="bloco-titulo">
          <h2>Tabela de conferência</h2>
          {filtro && (
            <button type="button" className="link-botao" onClick={() => setFiltro('')}>
              Mostrar todos os itens
            </button>
          )}
        </div>
        <div className="tabela-wrap">
          <table className="conferencia">
            <thead>
              <tr>
                <th>Informação analisada</th>
                <th>Na nota</th>
                <th>Esperado</th>
                <th>Resultado</th>
              </tr>
            </thead>
            <tbody>
              {grupos.map((g) => (
                <Fragment key={g}>
                  <tr className="grupo">
                    <td colSpan={4}>{g}</td>
                  </tr>
                  {itens
                    .filter((i) => i.grupo === g)
                    .map((i, k) => (
                      <LinhaItem key={`${g}-${k}`} item={i} />
                    ))}
                </Fragment>
              ))}
              {itens.length === 0 && (
                <tr>
                  <td colSpan={4} className="texto-suave">
                    {filtro ? 'Nenhum item com este resultado.' : 'Nenhum item pede atenção.'}
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
        {!filtro && qtdOk > 0 && (
          <button type="button" className="link-botao" onClick={() => setMostrarOk(!mostrarOk)} aria-expanded={mostrarOk}>
            {mostrarOk ? `Ocultar itens corretos ou não aplicáveis (${qtdOk})` : `Mostrar itens corretos ou não aplicáveis (${qtdOk})`}
          </button>
        )}
      </div>

      {r.calculoReforma && <BlocoCalculo calculo={r.calculoReforma} />}

      <div className="mensagem info">{r.avisoPrivacidade}</div>
      <div className="botoes nao-imprimir">
        <button type="button" className="escuro" onClick={() => window.print()}>
          Imprimir resultado
        </button>
        <button type="button" className="secundario" onClick={aoNovaConferencia}>
          Nova conferência
        </button>
      </div>
    </section>
  );
}

function LinhaItem({ item }: { item: ItemConferencia }) {
  const [aberto, setAberto] = useState(item.status === 'DIVERGENTE');
  const e = item.explicacao;
  return (
    <>
      <tr className={`linha-${item.status}`}>
        <td>
          <strong>{item.informacao}</strong>
          <div style={{ marginTop: '0.3rem', display: 'flex', gap: '0.3rem', flexWrap: 'wrap' }}>
            <SeloValidacao status={item.statusValidacaoRegra} />
          </div>
          <button type="button" className="link-botao" onClick={() => setAberto(!aberto)} aria-expanded={aberto}>
            {aberto ? 'Ocultar explicação' : 'Ver explicação'}
          </button>
        </td>
        <td>{item.apresentadoNaNota ?? '—'}</td>
        <td>{item.tratamentoEsperado ?? '—'}</td>
        <td>
          <SeloStatus status={item.status} />
          {item.divergencia && <div className="texto-suave divergencia">{item.divergencia}</div>}
        </td>
      </tr>
      {aberto && (
        <tr className="detalhe">
          <td colSpan={4}>
            <dl className="explicacao">
              <div>
                <dt>Regra</dt>
                <dd>{e?.regra ?? '—'}</dd>
              </div>
              <div>
                <dt>Por que se aplica</dt>
                <dd>{e?.porQueSeAplica ?? '—'}</dd>
              </div>
              <div>
                <dt>Informação confrontada</dt>
                <dd>{e?.informacaoConfrontada ?? '—'}</dd>
              </div>
              <div>
                <dt>Tratamento esperado</dt>
                <dd>{e?.tratamentoEsperado ?? item.tratamentoEsperado ?? '—'}</dd>
              </div>
              <div>
                <dt>Legislação</dt>
                <dd>
                  <ListaFundamentacao itens={item.fundamentacao} />
                </dd>
              </div>
              <div>
                <dt>Vigência</dt>
                <dd>{item.vigencia ?? '—'}</dd>
              </div>
              {item.fonte && (
                <div>
                  <dt>Fonte</dt>
                  <dd>
                    {item.fonte.url ? (
                      <a href={item.fonte.url} target="_blank" rel="noopener noreferrer">
                        {item.fonte.nome}
                      </a>
                    ) : (
                      item.fonte.nome
                    )}
                  </dd>
                </div>
              )}
            </dl>
            {item.informacoesFaltantes.length > 0 && (
              <Mensagem tipo="info">Faltou: {item.informacoesFaltantes.join('; ')}</Mensagem>
            )}
            {item.statusValidacaoRegra && item.statusValidacaoRegra !== 'OFICIAL' && item.statusValidacaoRegra !== 'VALIDADA' && (
              <p className="texto-suave">
                Regra {item.regraId} cadastrada pela equipe e ainda não validada por especialista tributário. Confirme a
                fundamentação antes de concluir.
              </p>
            )}
          </td>
        </tr>
      )}
    </>
  );
}

function BlocoCalculo({ calculo }: { calculo: NonNullable<ResultadoConferencia['calculoReforma']> }) {
  const simulado = calculo.estado === 'CALCULO_SIMULADO';
  const ok = calculo.estado === 'CALCULADO' || simulado;
  const ehValor = (k: string) => !k.includes('%') && !/regime/i.test(k);
  return (
    <div className="bloco">
      <div className="bloco-titulo">
        <h2>Cálculo de CBS/IBS pelo motor oficial</h2>
        <span className={`etiqueta ${ok ? 'oficial' : 'pendente'}`}>{calculo.estado.replace(/_/g, ' ')}</span>
      </div>
      {calculo.motor && <p className="texto-suave">{calculo.motor}</p>}
      {calculo.motivo && <Mensagem tipo={ok ? 'info' : 'atencao'}>{calculo.motivo}</Mensagem>}
      {simulado && (
        <Mensagem tipo="atencao">
          Cálculo simulado: o motor usou alíquotas informadas, pois a base oficial ainda não tem alíquotas de referência
          para a data.
        </Mensagem>
      )}
      {calculo.valores && Object.keys(calculo.valores).length > 0 && (
        <div className="tabela-wrap" style={{ maxWidth: 560 }}>
          <table>
            <tbody>
              {Object.entries(calculo.valores).map(([k, v]) => (
                <tr key={k}>
                  <td>{k}</td>
                  <td className="td-num">{ehValor(k) && /^-?\d+(\.\d+)?$/.test(v) ? moeda(v) : v.replace('.', ',')}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {calculo.baseCalculoOrigem && <p className="texto-suave" style={{ marginTop: '0.5rem' }}>{calculo.baseCalculoOrigem}</p>}
      {calculo.errosMotor && calculo.errosMotor.length > 0 && (
        <Mensagem tipo="erro">
          <strong>Retorno do motor oficial:</strong>
          <ul>
            {calculo.errosMotor.map((e, i) => (
              <li key={i}>
                {e.code && <code>{e.code}</code>} {e.title} {e.detail && `— ${e.detail}`}
              </li>
            ))}
          </ul>
        </Mensagem>
      )}
      {calculo.memoria && Object.keys(calculo.memoria).length > 0 && (
        <details style={{ marginTop: '0.6rem' }}>
          <summary>Memória de cálculo do motor</summary>
          {Object.entries(calculo.memoria).map(([k, v]) => (
            <div key={k} style={{ marginTop: '0.5rem' }}>
              <strong>{k}</strong>
              <div className="pre">{v}</div>
            </div>
          ))}
        </details>
      )}
      <Avisos avisos={calculo.avisos} />
      {calculo.fonte && (
        <div className="fontes">
          <strong>Fonte:</strong>{' '}
          {calculo.fonte.url ? (
            <a href={calculo.fonte.url} target="_blank" rel="noopener noreferrer">
              {calculo.fonte.nome}
            </a>
          ) : (
            calculo.fonte.nome
          )}
        </div>
      )}
    </div>
  );
}
