import { useEffect, useState } from 'react';
import { enviar, obter, type Regra } from '../api';
import { Cabecalho, Campo, Carregando, ErroRequisicao, Mensagem } from '../componentes/Comuns';
import { dataHora } from '../util/mascaras';
import { TabelaRegras } from './Consulta';

interface FonteMonitorada {
  id: string;
  nome: string;
  tipo: string;
  url: string;
  tributos: string[];
  assunto?: string;
}

interface EstadoFonte {
  ultimaVerificacao?: string;
  ultimaVerificacaoComSucesso?: string;
  situacao?: string;
  mensagem?: string;
  referencia?: string;
}

interface Publicacao {
  id: string;
  fonteNome: string;
  link: string;
  detectadaEm: string;
  linhasIncluidas: number;
  linhasRemovidas: number;
  trechosIncluidos: string[];
  trechosRemovidos: string[];
  tributosPotenciais: string[];
  datasCitadas: string[];
  resumo: string;
  status: string;
  historico: { data: string; status: string; responsavel: string; observacao?: string }[];
}

interface Painel {
  habilitado: boolean;
  revisaoHabilitada: boolean;
  fontes: { fonte: FonteMonitorada; estado?: EstadoFonte }[];
  publicacoes: Publicacao[];
}

const ETAPAS = ['DETECTADA', 'EM_ANALISE', 'VALIDADA', 'PUBLICADA'];
const ROTULO: Record<string, string> = {
  DETECTADA: 'Detectada',
  EM_ANALISE: 'Em análise',
  VALIDADA: 'Validada',
  PUBLICADA: 'Publicada',
  DESCARTADA: 'Descartada',
};

export default function Atualizacoes() {
  const [painel, setPainel] = useState<Painel | null>(null);
  const [regras, setRegras] = useState<Regra[] | null>(null);
  const [erro, setErro] = useState<unknown>(null);

  const carregar = () => {
    obter<Painel>('/api/monitoramento').then(setPainel).catch(setErro);
    obter<{ regras: Regra[] }>('/api/regras').then((r) => setRegras(r.regras)).catch(setErro);
  };
  useEffect(carregar, []);

  return (
    <>
      <Cabecalho titulo="Atualizações tributárias">
        Monitoramento das fontes oficiais. Alterações detectadas entram na fila de revisão e só passam a valer depois de
        analisadas, validadas e publicadas por um responsável. Nenhuma regra é alterada automaticamente.
      </Cabecalho>
      <ErroRequisicao erro={erro} />
      {!painel && !erro && <Carregando />}
      {painel && (
        <>
          <section className="bloco">
            <div className="bloco-titulo">
              <h2>Fontes monitoradas</h2>
              <span className="subtitulo">{painel.habilitado ? 'Verificação automática diária ativa' : 'Verificação automática desativada'}</span>
            </div>
            <div className="tabela-wrap">
              <table>
                <thead>
                  <tr>
                    <th>Fonte</th>
                    <th>Tributos</th>
                    <th>Situação</th>
                    <th>Última verificação</th>
                    <th>Última atualização com sucesso</th>
                  </tr>
                </thead>
                <tbody>
                  {painel.fontes.map(({ fonte, estado }) => (
                    <tr key={fonte.id}>
                      <td>
                        <a href={fonte.url} target="_blank" rel="noopener noreferrer">
                          {fonte.nome}
                        </a>
                        <div className="texto-suave">{fonte.assunto}</div>
                      </td>
                      <td>{fonte.tributos.join(', ')}</td>
                      <td>
                        {!estado ? (
                          <span className="etiqueta">Ainda não verificada</span>
                        ) : estado.situacao === 'INDISPONIVEL' ? (
                          <span className="selo s-ATENCAO" title={estado.mensagem}>
                            Indisponível
                          </span>
                        ) : (
                          <span className="selo s-CORRETO">{estado.situacao === 'ALTERADA' ? 'Alteração detectada' : 'Disponível'}</span>
                        )}
                        {estado?.situacao === 'INDISPONIVEL' && estado.mensagem && <div className="texto-suave">{estado.mensagem}</div>}
                      </td>
                      <td>{dataHora(estado?.ultimaVerificacao)}</td>
                      <td>{dataHora(estado?.ultimaVerificacaoComSucesso)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <p className="texto-suave" style={{ marginTop: '0.6rem' }}>
              Quando uma fonte está indisponível, a ferramenta mantém e exibe a última atualização obtida com sucesso.
            </p>
          </section>

          <section className="bloco">
            <div className="bloco-titulo">
              <h2>Alterações detectadas</h2>
              <span className="subtitulo">Detectada → Em análise → Validada → Publicada</span>
            </div>
            {painel.publicacoes.length === 0 ? (
              <p className="texto-suave">Nenhuma alteração detectada até o momento.</p>
            ) : (
              painel.publicacoes.map((p) => (
                <PublicacaoView key={p.id} p={p} revisao={painel.revisaoHabilitada} aoAtualizar={carregar} />
              ))
            )}
          </section>

          {painel.revisaoHabilitada && <PainelRevisao aoAtualizar={carregar} regras={regras ?? []} />}
        </>
      )}

      {regras && (
        <section className="bloco">
          <div className="bloco-titulo">
            <h2>Regras e situação de validação</h2>
            <span className="subtitulo">
              {regras.filter((r) => r.statusValidacao === 'PENDENTE_VALIDACAO').length} pendente(s) de validação
            </span>
          </div>
          <Mensagem tipo="info">
            Regras de origem “oficial” vêm das calculadoras da Receita Federal. As demais foram cadastradas pela equipe e
            precisam ser validadas por especialista tributário; enquanto isso, aparecem nos resultados com o aviso
            “Regra pendente de validação”.
          </Mensagem>
          <TabelaRegras regras={regras} />
        </section>
      )}
    </>
  );
}

function PublicacaoView({ p, revisao, aoAtualizar }: { p: Publicacao; revisao: boolean; aoAtualizar: () => void }) {
  const idx = ETAPAS.indexOf(p.status);
  return (
    <div className="bloco" style={{ background: '#fafbfb' }}>
      <div className="bloco-titulo">
        <h3>
          <a href={p.link} target="_blank" rel="noopener noreferrer">
            {p.fonteNome}
          </a>
        </h3>
        <span className={`selo ${p.status === 'PUBLICADA' ? 's-CORRETO' : p.status === 'DESCARTADA' ? 's-NAO_APLICAVEL' : 's-ATENCAO'}`}>
          {ROTULO[p.status] ?? p.status}
        </span>
      </div>
      <div className="opcoes" style={{ marginBottom: '0.6rem' }}>
        {ETAPAS.map((e, i) => (
          <span key={e} className={`etiqueta ${i <= idx ? 'oficial' : ''}`}>
            {i + 1}. {ROTULO[e]}
          </span>
        ))}
      </div>
      <p>{p.resumo}</p>
      <p className="texto-suave">
        Detectada em {dataHora(p.detectadaEm)} · {p.linhasIncluidas} trecho(s) incluído(s), {p.linhasRemovidas} removido(s)
        {p.tributosPotenciais.length > 0 && ` · Tributos citados: ${p.tributosPotenciais.join(', ')}`}
        {p.datasCitadas.length > 0 && ` · Datas citadas: ${p.datasCitadas.slice(0, 5).join(', ')}`}
      </p>
      <details>
        <summary>Ver diferenças</summary>
        {p.trechosIncluidos.length > 0 && (
          <>
            <strong>Incluído:</strong>
            <div className="pre" style={{ borderLeft: '3px solid var(--verde)' }}>
              {p.trechosIncluidos.join('\n')}
            </div>
          </>
        )}
        {p.trechosRemovidos.length > 0 && (
          <>
            <strong>Removido:</strong>
            <div className="pre" style={{ borderLeft: '3px solid var(--vermelho)' }}>
              {p.trechosRemovidos.join('\n')}
            </div>
          </>
        )}
      </details>
      {p.historico.length > 0 && (
        <details>
          <summary>Histórico</summary>
          <ul>
            {p.historico.map((h, i) => (
              <li key={i}>
                {dataHora(h.data)} — {ROTULO[h.status] ?? h.status} — {h.responsavel}
                {h.observacao && `: ${h.observacao}`}
              </li>
            ))}
          </ul>
        </details>
      )}
      {revisao && p.status !== 'PUBLICADA' && p.status !== 'DESCARTADA' && <AcaoPublicacao p={p} aoAtualizar={aoAtualizar} />}
    </div>
  );
}

function proximas(status: string): string[] {
  const i = ETAPAS.indexOf(status);
  return i >= 0 && i < ETAPAS.length - 1 ? [ETAPAS[i + 1], 'DESCARTADA'] : [];
}

/** Credenciais da revisão: mantidas apenas na memória da página (não são salvas no navegador). */
let tokenRevisao = '';

function AcaoPublicacao({ p, aoAtualizar }: { p: Publicacao; aoAtualizar: () => void }) {
  const [status, setStatus] = useState(proximas(p.status)[0] ?? '');
  const [responsavel, setResponsavel] = useState('');
  const [obs, setObs] = useState('');
  const [token, setToken] = useState(tokenRevisao);
  const [erro, setErro] = useState<unknown>(null);
  return (
    <div style={{ borderTop: '1px dashed var(--borda)', marginTop: '0.8rem', paddingTop: '0.8rem' }}>
      <div className="grade">
        <Campo id={`st-${p.id}`} rotulo="Mover para">
          <select id={`st-${p.id}`} value={status} onChange={(e) => setStatus(e.target.value)}>
            {proximas(p.status).map((s) => (
              <option key={s} value={s}>
                {ROTULO[s]}
              </option>
            ))}
          </select>
        </Campo>
        <Campo id={`resp-${p.id}`} rotulo="Responsável">
          <input id={`resp-${p.id}`} value={responsavel} onChange={(e) => setResponsavel(e.target.value)} maxLength={120} />
        </Campo>
        <Campo id={`obs-${p.id}`} rotulo="Observação" opcional>
          <input id={`obs-${p.id}`} value={obs} onChange={(e) => setObs(e.target.value)} maxLength={500} />
        </Campo>
        <Campo id={`tk-${p.id}`} rotulo="Chave de revisão" ajuda="Fornecida pelo administrador da ferramenta.">
          <input id={`tk-${p.id}`} type="password" value={token} onChange={(e) => setToken(e.target.value)} autoComplete="off" />
        </Campo>
      </div>
      <ErroRequisicao erro={erro} />
      <div className="botoes">
        <button
          type="button"
          className="escuro"
          onClick={async () => {
            setErro(null);
            try {
              tokenRevisao = token;
              await enviar(`/api/admin/monitoramento/publicacoes/${p.id}/status`, { status, responsavel, observacao: obs }, { 'X-Admin-Token': token });
              aoAtualizar();
            } catch (e) {
              setErro(e);
            }
          }}
        >
          Registrar
        </button>
      </div>
    </div>
  );
}

function PainelRevisao({ aoAtualizar, regras }: { aoAtualizar: () => void; regras: Regra[] }) {
  const [token, setToken] = useState(tokenRevisao);
  const [erro, setErro] = useState<unknown>(null);
  const [ok, setOk] = useState('');
  const [verificando, setVerificando] = useState(false);
  const [regra, setRegra] = useState('');
  const [status, setStatus] = useState('VALIDADA');
  const [responsavel, setResponsavel] = useState('');
  const [obs, setObs] = useState('');
  const editaveis = regras.filter((r) => r.origem !== 'OFICIAL_MOTOR');

  return (
    <section className="bloco">
      <div className="bloco-titulo">
        <h2>Área de revisão</h2>
        <span className="subtitulo">Restrita a quem tem a chave de revisão</span>
      </div>
      <div className="grade">
        <Campo id="rev-token" rotulo="Chave de revisão" ajuda="Não é armazenada no navegador.">
          <input id="rev-token" type="password" value={token} onChange={(e) => setToken(e.target.value)} autoComplete="off" />
        </Campo>
      </div>
      <div className="botoes">
        <button
          type="button"
          className="secundario"
          disabled={verificando}
          onClick={async () => {
            setErro(null);
            setOk('');
            setVerificando(true);
            try {
              tokenRevisao = token;
              await enviar('/api/admin/monitoramento/verificar', {}, { 'X-Admin-Token': token });
              setOk('Verificação das fontes concluída.');
              aoAtualizar();
            } catch (e) {
              setErro(e);
            } finally {
              setVerificando(false);
            }
          }}
        >
          {verificando ? 'Verificando fontes…' : 'Verificar fontes agora'}
        </button>
      </div>

      <hr className="separador" />
      <h3>Registrar validação de regra</h3>
      <div className="grade">
        <Campo id="rev-regra" rotulo="Regra">
          <select id="rev-regra" value={regra} onChange={(e) => setRegra(e.target.value)}>
            <option value="">Selecione</option>
            {editaveis.map((r) => (
              <option key={r.id} value={r.id}>
                {r.id} — {r.titulo.slice(0, 60)}
              </option>
            ))}
          </select>
        </Campo>
        <Campo id="rev-status" rotulo="Nova situação">
          <select id="rev-status" value={status} onChange={(e) => setStatus(e.target.value)}>
            <option value="EM_ANALISE">Em análise</option>
            <option value="VALIDADA">Validada</option>
            <option value="REJEITADA">Rejeitada</option>
            <option value="SUSPENSA">Suspensa</option>
          </select>
        </Campo>
        <Campo id="rev-resp" rotulo="Responsável">
          <input id="rev-resp" value={responsavel} onChange={(e) => setResponsavel(e.target.value)} maxLength={120} />
        </Campo>
        <Campo id="rev-obs" rotulo="Observação" opcional>
          <input id="rev-obs" value={obs} onChange={(e) => setObs(e.target.value)} maxLength={500} />
        </Campo>
      </div>
      <div className="botoes">
        <button
          type="button"
          className="escuro"
          disabled={!regra}
          onClick={async () => {
            setErro(null);
            setOk('');
            try {
              tokenRevisao = token;
              await enviar(`/api/admin/regras/${regra}/validacao`, { status, responsavel, observacao: obs }, { 'X-Admin-Token': token });
              setOk(`Situação da regra ${regra} registrada.`);
              aoAtualizar();
            } catch (e) {
              setErro(e);
            }
          }}
        >
          Registrar validação
        </button>
      </div>
      <ErroRequisicao erro={erro} />
      {ok && <Mensagem tipo="ok">{ok}</Mensagem>}
    </section>
  );
}
