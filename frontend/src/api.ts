// Cliente da API do próprio backend. Nenhuma chave ou credencial existe no frontend:
// quando a empresa ativa o controle de acesso, o navegador pede usuário e senha (HTTP Basic) ao servidor.

export interface CampoInvalido {
  campo: string;
  mensagem: string;
}

export class ErroApi extends Error {
  status: number;
  codigo: string;
  campos: CampoInvalido[];
  constructor(status: number, codigo: string, mensagem: string, campos: CampoInvalido[] = []) {
    super(mensagem);
    this.status = status;
    this.codigo = codigo;
    this.campos = campos;
  }
}

async function tratar<T>(r: Response): Promise<T> {
  if (r.ok) return (await r.json()) as T;
  let corpo: { erro?: string; mensagem?: string; campos?: CampoInvalido[] } = {};
  try {
    corpo = await r.json();
  } catch {
    /* resposta sem corpo JSON */
  }
  const padrao =
    r.status === 401
      ? 'Acesso não autorizado.'
      : r.status >= 500
        ? 'O serviço está temporariamente indisponível. Tente novamente em instantes.'
        : 'Não foi possível concluir a solicitação.';
  throw new ErroApi(r.status, corpo.erro ?? String(r.status), corpo.mensagem ?? padrao, corpo.campos ?? []);
}

async function requisitar<T>(caminho: string, init?: RequestInit): Promise<T> {
  let r: Response;
  try {
    r = await fetch(caminho, { ...init, cache: 'no-store', credentials: 'same-origin' });
  } catch {
    throw new ErroApi(0, 'SEM_CONEXAO', 'Não foi possível conectar ao servidor da ferramenta.');
  }
  return tratar<T>(r);
}

export function obter<T>(caminho: string, params?: Record<string, string | number | undefined | null>): Promise<T> {
  const q = new URLSearchParams();
  Object.entries(params ?? {}).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '') q.set(k, String(v));
  });
  const s = q.toString();
  return requisitar<T>(s ? `${caminho}?${s}` : caminho);
}

export function enviar<T>(caminho: string, corpo: unknown, cabecalhos?: Record<string, string>): Promise<T> {
  return requisitar<T>(caminho, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', ...cabecalhos },
    body: JSON.stringify(corpo),
  });
}

// ---------- Tipos das respostas ----------

export interface Fonte {
  nome: string;
  url?: string;
  consultadoEm?: string;
  oficial: boolean;
}

export interface RespostaConsulta<T = unknown> {
  tipoInformacao: 'CADASTRAL' | 'NORMATIVA' | 'CONCLUSAO';
  dados: T;
  fontes: Fonte[];
  dataReferencia?: string;
  avisos: string[];
}

export interface Fundamentacao {
  norma: string;
  dispositivo?: string;
  link?: string;
}

export type StatusItem =
  | 'CORRETO'
  | 'DIVERGENTE'
  | 'ATENCAO'
  | 'NAO_APLICAVEL'
  | 'INFORMACAO_INSUFICIENTE'
  | 'NAO_SUPORTADO_PELO_MOTOR';

export interface ItemConferencia {
  grupo: string;
  informacao: string;
  apresentadoNaNota?: string;
  tratamentoEsperado?: string;
  status: StatusItem;
  divergencia?: string;
  explicacao?: { regra?: string; porQueSeAplica?: string; informacaoConfrontada?: string; tratamentoEsperado?: string };
  fundamentacao: Fundamentacao[];
  fonte?: Fonte | null;
  vigencia?: string;
  regraId?: string;
  statusValidacaoRegra?: string;
  informacoesFaltantes: string[];
}

export interface DadosCadastrais {
  razaoSocial?: string;
  nomeFantasia?: string;
  situacaoCadastral?: string;
  dataSituacaoCadastral?: string;
  municipio?: string;
  uf?: string;
  codigoMunicipioIbge?: number;
  opcaoSimples?: boolean | null;
  dataOpcaoSimples?: string;
  opcaoMei?: boolean | null;
  cnaePrincipal?: { codigo: string; descricao?: string };
  cnaesSecundarios?: { codigo: string; descricao?: string }[];
  naturezaJuridica?: string;
  porte?: string;
  dataExclusaoSimples?: string;
  dataInicioAtividade?: string;
  matrizFilial?: string;
  motivoSituacaoCadastral?: string;
  situacaoEspecial?: string;
  dataSituacaoEspecial?: string;
  capitalSocial?: number | null;
  endereco?: string;
  cep?: string;
  dataOpcaoMei?: string;
  dataExclusaoMei?: string;
  regimesTributarios?: { ano?: number | null; formaTributacao: string }[];
  socios?: { nome: string; qualificacao?: string; dataEntrada?: string }[];
  fonte?: Fonte;
  aviso?: string;
}

export interface ResultadoCnpj {
  cnpj: string;
  cnpjFormatado?: string;
  situacao: 'ENCONTRADO' | 'NAO_ENCONTRADO' | 'CNPJ_INVALIDO' | 'FONTE_INDISPONIVEL' | 'CONSULTA_DESABILITADA';
  mensagem?: string;
  dados?: DadosCadastrais;
  consultadoEm?: string;
  provedor?: string;
}

export interface CalculoReforma {
  motor?: string;
  estado: string;
  motivo?: string;
  valores?: Record<string, string>;
  memoria?: Record<string, string>;
  errosMotor?: { code?: string; title?: string; detail?: string; pointer?: string }[];
  avisos?: string[];
  fonte?: Fonte;
  baseCalculoOrigem?: string;
}

export interface ResultadoConferencia {
  resumo: { totalVerificacoes: number; porStatus: Record<StatusItem, number>; conclusao: string };
  dataReferencia: string;
  dataReferenciaOrigem: string;
  cadastroFornecedor?: ResultadoCnpj;
  regimeConsiderado?: string;
  itens: ItemConferencia[];
  calculoReforma?: CalculoReforma;
  informacoesFaltantes: string[];
  avisos: string[];
  processadoEm: string;
  avisoPrivacidade: string;
}

export interface Regra {
  id: string;
  tributo: string;
  titulo: string;
  descricao: string;
  fundamentacao: Fundamentacao[];
  vigenciaInicio?: string;
  vigenciaFim?: string;
  origem: string;
  statusValidacao: string;
  observacao?: string;
  versao: string;
  dataCadastro?: string;
  responsavelAprovacao?: string;
  dataAprovacao?: string;
  historico: { data: string; versao: string; statusValidacao: string; responsavel: string; observacao?: string }[];
}

export interface AtoNormativo {
  id: string;
  tipo: string;
  nome: string;
  numero?: string;
  data?: string;
  orgao?: string;
  assunto?: string;
  link?: string;
  linkObservacao?: string;
  vigenciaInicio?: string;
  vigenciaFim?: string;
  situacao?: string;
  tributos: string[];
  assuntos?: string[];
}

export interface Municipio {
  codigo: number;
  nome: string;
}

export interface Uf {
  codigo: number;
  nome: string;
  sigla: string;
}
