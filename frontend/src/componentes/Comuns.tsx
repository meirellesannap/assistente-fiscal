import { useEffect, useState, type ReactNode } from 'react';
import { ErroApi, obter, type Fonte, type Fundamentacao, type Municipio, type StatusItem, type Uf } from '../api';
import { dataHora, isoParaData } from '../util/mascaras';

export const ROTULO_STATUS: Record<StatusItem, string> = {
  CORRETO: 'CORRETO',
  DIVERGENTE: 'DIVERGENTE',
  ATENCAO: 'ATENÇÃO',
  NAO_APLICAVEL: 'NÃO APLICÁVEL',
  INFORMACAO_INSUFICIENTE: 'INFORMAÇÃO INSUFICIENTE',
  NAO_SUPORTADO_PELO_MOTOR: 'NÃO SUPORTADO PELO MOTOR',
};

export function SeloStatus({ status }: { status: StatusItem }) {
  return <span className={`selo s-${status}`}>{ROTULO_STATUS[status] ?? status}</span>;
}

const ROTULO_VALIDACAO: Record<string, string> = {
  OFICIAL: 'Fonte oficial',
  PENDENTE_VALIDACAO: 'Regra pendente de validação',
  EM_ANALISE: 'Regra em análise',
  VALIDADA: 'Regra validada',
  REJEITADA: 'Regra rejeitada',
  SUSPENSA: 'Regra suspensa',
};

export function SeloValidacao({ status }: { status?: string }) {
  if (!status) return null;
  const classe = status === 'OFICIAL' || status === 'VALIDADA' ? 'oficial' : 'pendente';
  return (
    <span className={`etiqueta ${classe}`} title="Situação de validação da regra pela equipe tributária">
      {ROTULO_VALIDACAO[status] ?? status}
    </span>
  );
}

const ROTULO_TIPO = { CADASTRAL: 'Informação cadastral', NORMATIVA: 'Informação normativa', CONCLUSAO: 'Conclusão da ferramenta' };

export function SeloTipo({ tipo }: { tipo: keyof typeof ROTULO_TIPO }) {
  return <span className="etiqueta tipo">{ROTULO_TIPO[tipo]}</span>;
}

export function Cabecalho({ titulo, children }: { titulo: string; children?: ReactNode }) {
  return (
    <header className="cabecalho-pagina">
      <h1>{titulo}</h1>
      {children && <p>{children}</p>}
    </header>
  );
}

export function Mensagem({ tipo, children }: { tipo: 'erro' | 'atencao' | 'info' | 'ok'; children: ReactNode }) {
  return (
    <div className={`mensagem ${tipo}`} role={tipo === 'erro' ? 'alert' : 'status'}>
      {children}
    </div>
  );
}

export function ErroRequisicao({ erro }: { erro: unknown }) {
  if (!erro) return null;
  if (erro instanceof ErroApi) {
    return (
      <Mensagem tipo="erro">
        <strong>{erro.message}</strong>
        {erro.campos.length > 0 && (
          <ul>
            {erro.campos.map((c, i) => (
              <li key={i}>{c.mensagem}</li>
            ))}
          </ul>
        )}
      </Mensagem>
    );
  }
  return <Mensagem tipo="erro">Ocorreu um erro inesperado. Tente novamente.</Mensagem>;
}

export function Carregando({ texto = 'Consultando…' }: { texto?: string }) {
  return <div className="carregando">{texto}</div>;
}

export function Avisos({ avisos }: { avisos?: string[] }) {
  if (!avisos || avisos.length === 0) return null;
  return (
    <Mensagem tipo="atencao">
      {avisos.length === 1 ? (
        avisos[0]
      ) : (
        <ul>
          {avisos.map((a, i) => (
            <li key={i}>{a}</li>
          ))}
        </ul>
      )}
    </Mensagem>
  );
}

export function Fontes({ fontes, dataReferencia }: { fontes?: Fonte[]; dataReferencia?: string }) {
  if (!fontes || fontes.length === 0) return null;
  return (
    <div className="fontes">
      <strong>Fonte{fontes.length > 1 ? 's' : ''}:</strong>{' '}
      {fontes.map((f, i) => (
        <span key={i}>
          {i > 0 && ' · '}
          {f.url ? (
            <a href={f.url} target="_blank" rel="noopener noreferrer">
              {f.nome}
            </a>
          ) : (
            f.nome
          )}
          {f.oficial ? '' : ' (não oficial)'}
          {f.consultadoEm && <> — consultado em {dataHora(f.consultadoEm)}</>}
        </span>
      ))}
      {dataReferencia && <> · Data de referência: {isoParaData(dataReferencia)}</>}
    </div>
  );
}

export function ListaFundamentacao({ itens }: { itens?: Fundamentacao[] }) {
  if (!itens || itens.length === 0) return <span className="texto-suave">Fundamentação não confirmada.</span>;
  const unicos = itens.filter(
    (f, i) => itens.findIndex((g) => g.norma === f.norma && g.dispositivo === f.dispositivo) === i,
  );
  return (
    <ul className="fund-lista">
      {unicos.map((f, i) => (
        <li key={i}>
          {f.link ? (
            <a href={f.link} target="_blank" rel="noopener noreferrer">
              {f.norma}
            </a>
          ) : (
            f.norma
          )}
          {f.dispositivo && <>, {f.dispositivo}</>}
        </li>
      ))}
    </ul>
  );
}

interface CampoProps {
  id: string;
  rotulo: string;
  ajuda?: string;
  erro?: string;
  opcional?: boolean;
  amplo?: boolean;
  children: ReactNode;
}

export function Campo({ id, rotulo, ajuda, erro, opcional, amplo, children }: CampoProps) {
  return (
    <div className={`campo${erro ? ' invalido' : ''}${amplo ? ' amplo' : ''}`}>
      <label htmlFor={id}>
        {rotulo} {opcional && <span className="opcional">(opcional)</span>}
      </label>
      {children}
      {erro ? (
        <span className="erro-campo" id={`${id}-erro`}>
          {erro}
        </span>
      ) : (
        ajuda && <span className="ajuda">{ajuda}</span>
      )}
    </div>
  );
}

interface OpcoesProps<T extends string> {
  nome: string;
  valor: T | '';
  opcoes: { valor: T; rotulo: string }[];
  aoMudar: (v: T) => void;
}

export function Opcoes<T extends string>({ nome, valor, opcoes, aoMudar }: OpcoesProps<T>) {
  return (
    <div className="opcoes" role="radiogroup">
      {opcoes.map((o) => (
        <label key={o.valor} className={`opcao${valor === o.valor ? ' marcada' : ''}`}>
          <input type="radio" name={nome} checked={valor === o.valor} onChange={() => aoMudar(o.valor)} />
          {o.rotulo}
        </label>
      ))}
    </div>
  );
}

/** Lista de UFs e municípios vinda do motor oficial (códigos IBGE). Mantida apenas em memória. */
let cacheUfs: Promise<Uf[]> | null = null;
const cacheMunicipios = new Map<string, Promise<Municipio[]>>();

export function useUfs(): Uf[] {
  const [ufs, setUfs] = useState<Uf[]>([]);
  useEffect(() => {
    if (!cacheUfs) cacheUfs = obter<Uf[]>('/api/consulta/ufs').catch(() => ((cacheUfs = null), []));
    cacheUfs.then((l) => setUfs([...l].sort((a, b) => a.sigla.localeCompare(b.sigla))));
  }, []);
  return ufs;
}

export function useMunicipios(uf: string): { municipios: Municipio[]; carregando: boolean } {
  const [municipios, setMunicipios] = useState<Municipio[]>([]);
  const [carregando, setCarregando] = useState(false);
  useEffect(() => {
    if (!uf) {
      setMunicipios([]);
      return;
    }
    let p = cacheMunicipios.get(uf);
    if (!p) {
      p = obter<Municipio[]>('/api/consulta/municipios', { uf }).catch(() => {
        cacheMunicipios.delete(uf);
        return [];
      });
      cacheMunicipios.set(uf, p);
    }
    setCarregando(true);
    let ativo = true;
    p.then((l) => ativo && setMunicipios([...l].sort((a, b) => a.nome.localeCompare(b.nome, 'pt-BR')))).finally(
      () => ativo && setCarregando(false),
    );
    return () => {
      ativo = false;
    };
  }, [uf]);
  return { municipios, carregando };
}

interface SeletorMunicipioProps {
  id: string;
  rotulo: string;
  ajuda?: string;
  uf: string;
  municipio: string;
  aoMudarUf: (uf: string) => void;
  aoMudarMunicipio: (codigo: string) => void;
  opcional?: boolean;
  erro?: string;
}

export function SeletorMunicipio(p: SeletorMunicipioProps) {
  const ufs = useUfs();
  const { municipios, carregando } = useMunicipios(p.uf);
  return (
    <Campo id={`${p.id}-mun`} rotulo={p.rotulo} ajuda={p.ajuda} opcional={p.opcional} erro={p.erro}>
      <div style={{ display: 'grid', gridTemplateColumns: '84px 1fr', gap: '0.4rem' }}>
        <select
          aria-label={`UF — ${p.rotulo}`}
          value={p.uf}
          onChange={(e) => {
            p.aoMudarUf(e.target.value);
            p.aoMudarMunicipio('');
          }}
        >
          <option value="">UF</option>
          {ufs.map((u) => (
            <option key={u.sigla} value={u.sigla}>
              {u.sigla}
            </option>
          ))}
        </select>
        <select
          id={`${p.id}-mun`}
          value={p.municipio}
          disabled={!p.uf || carregando}
          onChange={(e) => p.aoMudarMunicipio(e.target.value)}
        >
          <option value="">{carregando ? 'Carregando…' : p.uf ? 'Selecione o município' : 'Escolha a UF'}</option>
          {municipios.map((m) => (
            <option key={m.codigo} value={m.codigo}>
              {m.nome}
            </option>
          ))}
        </select>
      </div>
    </Campo>
  );
}
