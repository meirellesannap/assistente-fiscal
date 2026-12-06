import {
  cnpjValido,
  codigoServicoValido,
  cpfValido,
  dataParaIso,
  isoParaData,
  mascararCnpj,
  mascararCodigoServico,
  mascararCpf,
  mascararData,
  mascararNbs,
  mascararPercentual,
  mascararValor,
  percentualParaNumero,
  valorParaNumero,
} from './mascaras';

describe('CNPJ', () => {
  it('aplica a máscara progressivamente', () => {
    expect(mascararCnpj('11222333000181')).toBe('11.222.333/0001-81');
    expect(mascararCnpj('112')).toBe('11.2');
    expect(mascararCnpj('11.222.333/0001-81xyz')).toBe('11.222.333/0001-81');
  });
  it('valida CNPJ numérico (fictício)', () => {
    expect(cnpjValido('11.222.333/0001-81')).toBe(true);
    expect(cnpjValido('11.222.333/0001-82')).toBe(false);
    expect(cnpjValido('00000000000000')).toBe(false);
    expect(cnpjValido('123')).toBe(false);
  });
  it('valida CNPJ alfanumérico (exemplo oficial da Receita Federal)', () => {
    expect(mascararCnpj('12abc34501de35')).toBe('12.ABC.345/01DE-35');
    expect(cnpjValido('12.ABC.345/01DE-35')).toBe(true);
    expect(cnpjValido('12.ABC.345/01DE-36')).toBe(false);
  });
});

describe('CPF', () => {
  it('máscara e validação', () => {
    expect(mascararCpf('52998224725')).toBe('529.982.247-25');
    expect(cpfValido('529.982.247-25')).toBe(true);
    expect(cpfValido('529.982.247-24')).toBe(false);
    expect(cpfValido('111.111.111-11')).toBe(false);
  });
});

describe('Valores', () => {
  it('máscara monetária com centavos', () => {
    expect(mascararValor('123456')).toBe('1.234,56');
    expect(mascararValor('5')).toBe('0,05');
    expect(mascararValor('000100')).toBe('1,00');
    expect(mascararValor('abc')).toBe('');
  });
  it('conversão para número', () => {
    expect(valorParaNumero('1.234,56')).toBe(1234.56);
    expect(valorParaNumero('')).toBeUndefined();
  });
  it('percentual', () => {
    expect(mascararPercentual('2,55555')).toBe('2,5555');
    expect(mascararPercentual('5a')).toBe('5');
    expect(percentualParaNumero('2,5')).toBe(2.5);
  });
});

describe('Datas', () => {
  it('máscara e conversão', () => {
    expect(mascararData('10112026')).toBe('10/11/2026');
    expect(dataParaIso('10/11/2026')).toBe('2026-11-10');
    expect(isoParaData('2026-11-10')).toBe('10/11/2026');
  });
  it('rejeita datas inexistentes', () => {
    expect(dataParaIso('31/02/2026')).toBeUndefined();
    expect(dataParaIso('29/02/2027')).toBeUndefined();
    expect(dataParaIso('29/02/2028')).toBe('2028-02-29');
    expect(dataParaIso('1/1/2026')).toBeUndefined();
  });
});

describe('Códigos', () => {
  it('código de serviço da LC 116', () => {
    expect(mascararCodigoServico('4.03')).toBe('4.03');
    expect(mascararCodigoServico('17.051')).toBe('17.05');
    expect(codigoServicoValido('4.03')).toBe(true);
    expect(codigoServicoValido('403')).toBe(false);
  });
  it('NBS', () => {
    expect(mascararNbs('123012100')).toBe('1.2301.21.00');
  });
});
