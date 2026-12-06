import {
  apartirDe2027,
  campoDoBackend,
  FORMULARIO_VAZIO,
  montarRequisicao,
  validarFornecedor,
  validarNota,
  validarReforma,
  type Formulario,
} from './formulario';

// Cenário fictício — nenhum dado real
const BASE: Formulario = {
  ...FORMULARIO_VAZIO,
  cnpj: '11.222.333/0001-81',
  regime: 'REGIME_REGULAR',
  regimeOrigem: 'MANUAL',
  dataEmissao: '10/11/2026',
  codigoServico: '4.03',
  valorBruto: '1.000,00',
  baseCalculo: '1.000,00',
  aliquotaIss: '5',
  issDestacado: '50,00',
  issRetido: 'NAO',
  irrf: '15,00',
  municipioPrestador: '3205309',
  ufPrestador: 'ES',
  naturezaIrrf: 'PROFISSIONAL',
  sujeitoCsrf: 'SIM',
  nbs: '1.2301.21.00',
  cst: '200',
  cClassTrib: '200029',
};

const HOJE = '2026-12-06';

describe('validação', () => {
  it('aceita um cenário completo', () => {
    expect(validarFornecedor(BASE)).toEqual({});
    expect(validarNota(BASE, HOJE)).toEqual({});
    expect(validarReforma(BASE)).toEqual({});
  });
  it('CNPJ ausente ou inválido', () => {
    expect(validarFornecedor({ ...BASE, cnpj: '' }).cnpj).toMatch(/Informe/);
    expect(validarFornecedor({ ...BASE, cnpj: '11.222.333/0001-80' }).cnpj).toMatch(/inválido/);
  });
  it('datas: futura, inválida e fato gerador', () => {
    expect(validarNota({ ...BASE, dataEmissao: '01/01/2030' }, HOJE).dataEmissao).toMatch(/futura/);
    expect(validarNota({ ...BASE, dataEmissao: '31/02/2026' }, HOJE).dataEmissao).toMatch(/inválida/);
    expect(validarNota({ ...BASE, dataFatoGerador: '99/99/2026' }, HOJE).dataFatoGerador).toMatch(/inválida/);
  });
  it('valores inválidos e incoerentes', () => {
    expect(validarNota({ ...BASE, valorBruto: '' }, HOJE).valorBruto).toBeDefined();
    expect(validarNota({ ...BASE, valorBruto: '0,00' }, HOJE).valorBruto).toMatch(/maior que zero/);
    expect(validarNota({ ...BASE, descontos: '900,00', deducoes: '200,00' }, HOJE).descontos).toMatch(/superar/);
    expect(validarNota({ ...BASE, baseCalculo: '2.000,00' }, HOJE).baseCalculo).toMatch(/superar/);
    expect(validarNota({ ...BASE, aliquotaIss: '150' }, HOJE).aliquotaIss).toBeDefined();
  });
  it('código de serviço e códigos da reforma', () => {
    expect(validarNota({ ...BASE, codigoServico: '403' }, HOJE).codigoServico).toMatch(/4.03/);
    expect(validarReforma({ ...BASE, nbs: '1.23' }).nbs).toBeDefined();
    expect(validarReforma({ ...BASE, cst: '20' }).cst).toBeDefined();
    expect(validarReforma({ ...BASE, cClassTrib: '2000' }).cClassTrib).toBeDefined();
  });
});

describe('montagem da requisição', () => {
  it('converte máscaras em números e datas ISO', () => {
    const r = montarRequisicao(BASE);
    expect(r.fornecedor.cnpj).toBe('11222333000181');
    expect(r.nota.dataEmissao).toBe('2026-11-10');
    expect(r.nota.valorBruto).toBe(1000);
    expect(r.nota.issDestacado).toBe(50);
    expect(r.nota.issRetido).toBe(false);
    expect(r.nota.municipioPrestador).toBe(3205309);
    expect(r.reforma?.nbs).toBe('123012100');
    expect(r.reforma?.aliquotasNominais).toBeUndefined();
    expect(r.reforma?.simples).toBeUndefined();
    expect(r.tomador.pessoaJuridica).toBe(true);
  });
  it('sem dados da reforma não envia o grupo', () => {
    expect(montarRequisicao({ ...BASE, nbs: '', cst: '', cClassTrib: '' }).reforma).toBeUndefined();
  });
  it('alíquotas nominais somente a partir de 2027 no regime regular', () => {
    const f = { ...BASE, dataFatoGerador: '15/03/2027', aliqCbs: '8,8', aliqIbsEstadual: '0,05', aliqIbsMunicipal: '0,05' };
    expect(apartirDe2027(f)).toBe(true);
    expect(montarRequisicao(f).reforma?.aliquotasNominais).toEqual({ cbs: 8.8, ibsEstadual: 0.05, ibsMunicipal: 0.05 });
    expect(montarRequisicao({ ...f, dataFatoGerador: '' }).reforma?.aliquotasNominais).toBeUndefined();
  });
  it('dados do Simples Nacional apenas para optantes', () => {
    const f: Formulario = { ...BASE, regime: 'SIMPLES_NACIONAL', cAtivSN: '07', pCBSSN: '2,2154', regApIBSCBSSN: '1' };
    const r = montarRequisicao(f);
    expect(r.reforma?.simples?.cAtivSN).toBe('07');
    expect(r.reforma?.simples?.pCBSSN).toBe('2.2154');
    expect(montarRequisicao({ ...f, regime: 'REGIME_REGULAR' }).reforma?.simples).toBeUndefined();
  });
  it('regime não informado e campos vazios', () => {
    const r = montarRequisicao({ ...BASE, regime: '', irrf: '', numero: '  ' });
    expect(r.fornecedor.regime).toBe('NAO_INFORMADO');
    expect(r.nota.irrf).toBeUndefined();
    expect(r.nota.numero).toBeUndefined();
  });
});

describe('erros vindos do servidor', () => {
  it('mapeia o campo para o formulário', () => {
    expect(campoDoBackend('nota.valorBruto')).toBe('valorBruto');
    expect(campoDoBackend('reforma.aliquotasNominais.cbs')).toBe('aliqCbs');
    expect(campoDoBackend('desconhecido.x')).toBeUndefined();
  });
});
