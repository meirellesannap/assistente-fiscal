// Estado do formulário de conferência, validação e montagem da requisição.
// Funções puras, testadas em formulario.test.ts. Nada aqui é persistido.
import {
  cnpjValido,
  codigoServicoValido,
  dataParaIso,
  hojeIso,
  limparCnpj,
  percentualParaNumero,
  soDigitos,
  valorParaNumero,
} from '../../util/mascaras';

export type Regime = 'SIMPLES_NACIONAL' | 'MEI' | 'REGIME_REGULAR' | 'NAO_INFORMADO';
export type Resposta = 'SIM' | 'NAO' | 'NAO_SEI';

export interface Formulario {
  cnpj: string;
  razaoSocial: string;
  regime: Regime | '';
  regimeOrigem: 'CONSULTA' | 'MANUAL' | 'XML' | '';
  consultarCadastro: boolean;

  numero: string;
  dataEmissao: string;
  dataFatoGerador: string;
  ufPrestador: string;
  municipioPrestador: string;
  ufPrestacao: string;
  municipioPrestacao: string;
  ufIncidencia: string;
  municipioIncidenciaIss: string;
  codigoServico: string;
  descricaoServico: string;
  valorBruto: string;
  descontos: string;
  deducoes: string;
  baseCalculo: string;
  aliquotaIss: string;
  issDestacado: string;
  issRetido: Resposta | '';
  irrf: string;
  pis: string;
  cofins: string;
  csll: string;
  inss: string;
  outrasRetencoes: string;
  informacoesComplementares: string;

  tomadorPj: Resposta | '';
  ufTomador: string;
  municipioTomador: string;
  /** Código da natureza do rendimento (EFD-Reinf), ou NAO_SUJEITO / NAO_SEI. */
  naturezaRendimento: string;
  cessaoMaoDeObra: Resposta | '';
  aliquotaIssMunicipal: string;

  nbs: string;
  cst: string;
  cClassTrib: string;
  indicadorOperacao: string;
  cbsDestacada: string;
  ibsUfDestacado: string;
  ibsMunDestacado: string;
  aliqCbs: string;
  aliqIbsEstadual: string;
  aliqIbsMunicipal: string;

  opSimpNac: string;
  regApIBSCBSSN: string;
  regApTribSN: string;
  cAtivSN: string;
  fatorR: Resposta | '';
  pCBSSN: string;
  pIBSSN: string;
  tribISSQN: string;
  tpRetISSQN: string;
}

export const FORMULARIO_VAZIO: Formulario = {
  cnpj: '',
  razaoSocial: '',
  regime: '',
  regimeOrigem: '',
  consultarCadastro: true,
  numero: '',
  dataEmissao: '',
  dataFatoGerador: '',
  ufPrestador: '',
  municipioPrestador: '',
  ufPrestacao: '',
  municipioPrestacao: '',
  ufIncidencia: '',
  municipioIncidenciaIss: '',
  codigoServico: '',
  descricaoServico: '',
  valorBruto: '',
  descontos: '',
  deducoes: '',
  baseCalculo: '',
  aliquotaIss: '',
  issDestacado: '',
  issRetido: '',
  irrf: '',
  pis: '',
  cofins: '',
  csll: '',
  inss: '',
  outrasRetencoes: '',
  informacoesComplementares: '',
  tomadorPj: 'SIM',
  ufTomador: '',
  municipioTomador: '',
  naturezaRendimento: '',
  cessaoMaoDeObra: '',
  aliquotaIssMunicipal: '',
  nbs: '',
  cst: '',
  cClassTrib: '',
  indicadorOperacao: '',
  cbsDestacada: '',
  ibsUfDestacado: '',
  ibsMunDestacado: '',
  aliqCbs: '',
  aliqIbsEstadual: '',
  aliqIbsMunicipal: '',
  opSimpNac: '',
  regApIBSCBSSN: '',
  regApTribSN: '',
  cAtivSN: '',
  fatorR: '',
  pCBSSN: '',
  pIBSSN: '',
  tribISSQN: '',
  tpRetISSQN: '',
};

export type Erros = Partial<Record<keyof Formulario, string>>;

/** Data que rege a legislação: fato gerador, se informado; senão, emissão. */
export function dataReferencia(f: Formulario): string | undefined {
  return dataParaIso(f.dataFatoGerador) ?? dataParaIso(f.dataEmissao);
}

export function apartirDe2027(f: Formulario): boolean {
  const d = dataReferencia(f);
  return !!d && d >= '2027-01-01';
}

export function ehSimples(f: Formulario): boolean {
  return f.regime === 'SIMPLES_NACIONAL' || f.regime === 'MEI';
}

export function validarFornecedor(f: Formulario): Erros {
  const e: Erros = {};
  if (!f.cnpj.trim()) e.cnpj = 'Informe o CNPJ do fornecedor.';
  else if (!cnpjValido(f.cnpj)) e.cnpj = 'CNPJ inválido: confira os dígitos.';
  return e;
}

function valorOpcional(e: Erros, f: Formulario, campo: keyof Formulario, rotulo: string) {
  const v = f[campo] as string;
  if (v && valorParaNumero(v) === undefined) e[campo] = `${rotulo}: valor inválido.`;
}

export function validarNota(f: Formulario, hoje = hojeIso()): Erros {
  const e: Erros = {};
  const emissao = dataParaIso(f.dataEmissao);
  if (!f.dataEmissao) e.dataEmissao = 'Informe a data de emissão.';
  else if (!emissao) e.dataEmissao = 'Data inválida. Use o formato dd/mm/aaaa.';
  else if (emissao > hoje) e.dataEmissao = 'A data de emissão não pode ser futura.';
  else if (emissao < '2000-01-01') e.dataEmissao = 'Data de emissão muito antiga.';
  if (f.dataFatoGerador) {
    const fg = dataParaIso(f.dataFatoGerador);
    if (!fg) e.dataFatoGerador = 'Data inválida. Use o formato dd/mm/aaaa.';
    else if (fg < '2000-01-01') e.dataFatoGerador = 'Data muito antiga.';
  }
  if (!f.codigoServico) e.codigoServico = 'Informe o código do serviço (LC 116/2003).';
  else if (!codigoServicoValido(f.codigoServico)) e.codigoServico = 'Use o formato da lista da LC 116, por exemplo 4.03.';
  const bruto = valorParaNumero(f.valorBruto);
  if (bruto === undefined) e.valorBruto = 'Informe o valor bruto.';
  else if (bruto <= 0) e.valorBruto = 'O valor bruto deve ser maior que zero.';
  for (const [c, r] of [
    ['descontos', 'Descontos'],
    ['deducoes', 'Deduções'],
    ['baseCalculo', 'Base de cálculo'],
    ['issDestacado', 'ISS'],
    ['irrf', 'IRRF'],
    ['pis', 'PIS'],
    ['cofins', 'COFINS'],
    ['csll', 'CSLL'],
    ['inss', 'INSS'],
    ['outrasRetencoes', 'Outras retenções'],
  ] as [keyof Formulario, string][]) {
    valorOpcional(e, f, c, r);
  }
  const desc = (valorParaNumero(f.descontos) ?? 0) + (valorParaNumero(f.deducoes) ?? 0);
  if (bruto !== undefined && desc > bruto) e.descontos = 'Descontos e deduções não podem superar o valor bruto.';
  const base = valorParaNumero(f.baseCalculo);
  if (bruto !== undefined && base !== undefined && base > bruto) e.baseCalculo = 'A base de cálculo não pode superar o valor bruto.';
  const aliq = percentualParaNumero(f.aliquotaIss);
  if (f.aliquotaIss && (aliq === undefined || aliq < 0 || aliq > 100)) e.aliquotaIss = 'Alíquota inválida.';
  const aliqMun = percentualParaNumero(f.aliquotaIssMunicipal);
  if (f.aliquotaIssMunicipal && (aliqMun === undefined || aliqMun < 0 || aliqMun > 100)) e.aliquotaIssMunicipal = 'Alíquota inválida.';
  return e;
}

export function validarReforma(f: Formulario): Erros {
  const e: Erros = {};
  if (f.nbs && soDigitos(f.nbs, 9).length !== 9) e.nbs = 'A NBS tem 9 dígitos.';
  if (f.cst && !/^\d{3}$/.test(f.cst)) e.cst = 'O CST tem 3 dígitos.';
  if (f.cClassTrib && !/^\d{6}$/.test(f.cClassTrib)) e.cClassTrib = 'A cClassTrib tem 6 dígitos.';
  if (f.indicadorOperacao && !/^\d{6}$/.test(f.indicadorOperacao)) e.indicadorOperacao = 'O indicador tem 6 dígitos.';
  for (const c of ['cbsDestacada', 'ibsUfDestacado', 'ibsMunDestacado'] as const) valorOpcional(e, f, c, 'Valor');
  for (const c of ['aliqCbs', 'aliqIbsEstadual', 'aliqIbsMunicipal'] as const) {
    const v = percentualParaNumero(f[c]);
    if (f[c] && (v === undefined || v < 0 || v > 100)) e[c] = 'Alíquota inválida.';
  }
  for (const c of ['pCBSSN', 'pIBSSN'] as const) {
    if (f[c] && !/^\d{1,3}(,\d{1,6})?$/.test(f[c])) e[c] = 'Alíquota efetiva inválida (ex.: 2,2154).';
  }
  return e;
}

export function validarTudo(f: Formulario, hoje = hojeIso()): Erros {
  return { ...validarFornecedor(f), ...validarNota(f, hoje), ...validarReforma(f) };
}

const num = valorParaNumero;
const pct = percentualParaNumero;
const vazio = (s: string) => (s && s.trim() ? s.trim() : undefined);
const inteiro = (s: string) => (s ? Number(s) : undefined);
const simNao = (r: Resposta | '') => (r === 'SIM' ? true : r === 'NAO' ? false : undefined);

/** Converte o formulário no corpo esperado por POST /api/conferencia. */
export function montarRequisicao(f: Formulario) {
  const simples = ehSimples(f);
  const reformaPreenchida = !!(f.nbs || f.cst || f.cClassTrib);
  return {
    fornecedor: {
      cnpj: limparCnpj(f.cnpj),
      razaoSocial: vazio(f.razaoSocial),
      regime: f.regime || 'NAO_INFORMADO',
      consultarCadastro: f.consultarCadastro,
    },
    nota: {
      numero: vazio(f.numero),
      dataEmissao: dataParaIso(f.dataEmissao),
      dataFatoGerador: dataParaIso(f.dataFatoGerador),
      municipioPrestador: inteiro(f.municipioPrestador),
      ufPrestador: vazio(f.ufPrestador),
      municipioPrestacao: inteiro(f.municipioPrestacao),
      ufPrestacao: vazio(f.ufPrestacao),
      municipioIncidenciaIss: inteiro(f.municipioIncidenciaIss),
      codigoServico: vazio(f.codigoServico),
      descricaoServico: vazio(f.descricaoServico),
      valorBruto: num(f.valorBruto),
      descontos: num(f.descontos),
      deducoes: num(f.deducoes),
      baseCalculo: num(f.baseCalculo),
      issDestacado: num(f.issDestacado),
      issRetido: simNao(f.issRetido),
      aliquotaIss: pct(f.aliquotaIss),
      irrf: num(f.irrf),
      pis: num(f.pis),
      cofins: num(f.cofins),
      csll: num(f.csll),
      inss: num(f.inss),
      outrasRetencoes: num(f.outrasRetencoes),
      informacoesComplementares: vazio(f.informacoesComplementares),
    },
    tomador: {
      pessoaJuridica: simNao(f.tomadorPj),
      municipio: inteiro(f.municipioTomador),
    },
    retencoes: {
      ...retencoesDaNatureza(f.naturezaRendimento),
      cessaoMaoDeObra: f.cessaoMaoDeObra || undefined,
      aliquotaIssMunicipal: pct(f.aliquotaIssMunicipal),
    },
    reforma: reformaPreenchida
      ? {
          nbs: vazio(soDigitos(f.nbs, 9)),
          cst: vazio(f.cst),
          cClassTrib: vazio(f.cClassTrib),
          indicadorOperacao: vazio(f.indicadorOperacao),
          cbsDestacada: num(f.cbsDestacada),
          ibsUfDestacado: num(f.ibsUfDestacado),
          ibsMunDestacado: num(f.ibsMunDestacado),
          aliquotasNominais:
            !simples && apartirDe2027(f) && (f.aliqCbs || f.aliqIbsEstadual || f.aliqIbsMunicipal)
              ? { cbs: pct(f.aliqCbs), ibsEstadual: pct(f.aliqIbsEstadual), ibsMunicipal: pct(f.aliqIbsMunicipal) }
              : undefined,
          simples: simples
            ? {
                opSimpNac: vazio(f.opSimpNac),
                regApIBSCBSSN: vazio(f.regApIBSCBSSN),
                regApTribSN: vazio(f.regApTribSN),
                cAtivSN: vazio(f.cAtivSN),
                fatorR: simNao(f.fatorR),
                pCBSSN: vazio(f.pCBSSN.replace(',', '.')),
                pIBSSN: vazio(f.pIBSSN.replace(',', '.')),
                tribISSQN: vazio(f.tribISSQN),
                tpRetISSQN: vazio(f.tpRetISSQN),
              }
            : undefined,
        }
      : undefined,
  };
}

/** Converte o campo do erro do backend (ex.: "nota.valorBruto") no campo do formulário. */
export function campoDoBackend(campo: string): keyof Formulario | undefined {
  const fim = campo.split('.').pop() ?? '';
  const mapa: Record<string, keyof Formulario> = {
    cbs: 'aliqCbs',
    ibsEstadual: 'aliqIbsEstadual',
    ibsMunicipal: 'aliqIbsMunicipal',
    pessoaJuridica: 'tomadorPj',
  };
  if (mapa[fim]) return mapa[fim];
  return fim in FORMULARIO_VAZIO ? (fim as keyof Formulario) : undefined;
}

/** A natureza do rendimento define sozinha o IRRF e a CSRF; "não sujeito" e "não sei" valem para os dois. */
export function retencoesDaNatureza(natureza: string): {
  naturezaRendimento?: string;
  naturezaIrrf?: string;
  sujeitoCsrf?: Resposta;
} {
  if (/^\d{5}$/.test(natureza)) return { naturezaRendimento: natureza };
  if (natureza === 'NAO_SUJEITO') return { naturezaIrrf: 'NAO_SUJEITO', sujeitoCsrf: 'NAO' };
  if (natureza === 'NAO_SEI') return { naturezaIrrf: 'NAO_SEI', sujeitoCsrf: 'NAO_SEI' };
  return {};
}
