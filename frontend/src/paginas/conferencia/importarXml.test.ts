import { lerNfseXml } from './importarXml';
// Exemplo oficial (dados fictícios) que acompanha a calculadora da Receita Federal.
import EXEMPLO from '../../../../motores/calculadora-rtc-regime-regular/src/test/resources/xml/nfse/valido/nota/nfse_valido_com_IBSCBS.xml?raw';
const UFS = [
  { codigo: 41, nome: 'Paraná', sigla: 'PR' },
  { codigo: 32, nome: 'Espírito Santo', sigla: 'ES' },
];

describe('importação do XML da NFS-e nacional', () => {
  it('preenche os campos a partir do exemplo oficial', () => {
    const { campos } = lerNfseXml(EXEMPLO, UFS);
    expect(campos).toMatchObject({
      cnpj: '11.111.111/0001-11',
      razaoSocial: 'EMPRESA EMITENTE EXEMPLO LTDA',
      regime: 'REGIME_REGULAR',
      numero: '228',
      dataEmissao: '18/05/2026',
      dataFatoGerador: '29/04/2026',
      ufPrestador: 'PR',
      municipioPrestador: '4113700',
      ufPrestacao: 'PR',
      municipioIncidenciaIss: '4113700',
      codigoServico: '1.01',
      valorBruto: '1.000,00',
      baseCalculo: '1.000,00',
      aliquotaIss: '5',
      issDestacado: '50,00',
      issRetido: 'NAO',
      tomadorPj: 'SIM',
      nbs: '1.0101.11.00',
      cst: '000',
      cClassTrib: '000001',
      indicadorOperacao: '070101',
      cbsDestacada: '8,55',
      ibsUfDestacado: '0,95',
      ibsMunDestacado: '0,00',
    });
  });

  it('lê retenções federais e considera PIS/COFINS só quando retidos', () => {
    const comRetencoes = (tp: string) =>
      EXEMPLO.replace('<tpRetISSQN>1</tpRetISSQN>', '<tpRetISSQN>2</tpRetISSQN>').replace(
        '</tribMun>',
        `</tribMun><tribFed><piscofins><CST>01</CST><vPis>6.50</vPis><vCofins>30.00</vCofins><tpRetPisCofins>${tp}</tpRetPisCofins></piscofins><vRetCP>110.00</vRetCP><vRetIRRF>15.00</vRetIRRF><vRetCSLL>10.00</vRetCSLL></tribFed>`,
      );
    const retido = lerNfseXml(comRetencoes('3'), UFS).campos;
    expect(retido).toMatchObject({ issRetido: 'SIM', irrf: '15,00', csll: '10,00', inss: '110,00', pis: '6,50', cofins: '30,00' });
    const naoRetido = lerNfseXml(comRetencoes('2'), UFS).campos;
    expect(naoRetido).toMatchObject({ pis: '', cofins: '' });
  });

  it('recusa XML que não é do padrão nacional', () => {
    expect(() => lerNfseXml('<CompNfse><Nfse/></CompNfse>', UFS)).toThrow(/padrão nacional/);
    expect(() => lerNfseXml('isto não é xml', UFS)).toThrow(/não é um XML válido/);
  });
});
