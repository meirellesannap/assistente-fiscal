// Leitura do XML da NFS-e do padrão nacional (leiaute 1.01, gov.br/nfse) para preencher a conferência.
// Roda só no navegador: o arquivo não é enviado ao servidor nem guardado.
import type { Uf } from '../../api';
import { mascararCnpj, mascararNbs, mascararValor } from '../../util/mascaras';
import type { Formulario, Regime } from './formulario';

export interface LeituraXml {
  campos: Partial<Formulario>;
  avisos: string[];
}

/** Primeiro descendente com o nome local informado, em qualquer namespace. */
function primeiro(raiz: Element | null | undefined, nome: string): Element | null {
  return raiz?.getElementsByTagNameNS('*', nome)[0] ?? null;
}

/** Desce por filhos diretos: caminho('valores/vBC') evita confundir com IBSCBS/valores/vBC. */
function caminho(raiz: Element | null | undefined, rota: string): string {
  let atual: Element | null | undefined = raiz;
  for (const nome of rota.split('/')) {
    atual = atual ? Array.from(atual.children).find((c) => c.localName === nome) : null;
  }
  return atual?.textContent?.trim() ?? '';
}

const dinheiro = (v: string) => (v && Number.isFinite(Number(v)) ? mascararValor(Number(v).toFixed(2)) : '');
const percentual = (v: string) => (v && Number.isFinite(Number(v)) ? String(Number(v)).replace('.', ',') : '');
const data = (v: string) => {
  const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(v);
  return m ? `${m[3]}/${m[2]}/${m[1]}` : '';
};

const REGIME: Record<string, Regime> = { '1': 'REGIME_REGULAR', '2': 'MEI', '3': 'SIMPLES_NACIONAL' };
// tpRetPisCofins (leiaute 1.01): códigos em que o PIS e a COFINS foram retidos
const PIS_RETIDO = ['1', '3', '4', '5', '9'];
const COFINS_RETIDA = ['1', '3', '4', '6', '7'];

export function lerNfseXml(texto: string, ufs: Uf[]): LeituraXml {
  const doc = new DOMParser().parseFromString(texto, 'application/xml');
  if (doc.getElementsByTagName('parsererror').length) throw new Error('O arquivo não é um XML válido.');
  const infDPS = primeiro(doc.documentElement, 'infDPS');
  if (!infDPS) {
    throw new Error(
      'Este XML não está no padrão nacional da NFS-e (gov.br/nfse). Notas no padrão próprio da prefeitura ainda não são lidas: preencha manualmente.',
    );
  }
  const infNFSe = primeiro(doc.documentElement, 'infNFSe'); // ausente quando o arquivo é só a DPS
  const avisos: string[] = [];
  const ufDoMunicipio = (cMun: string) => ufs.find((u) => String(u.codigo) === cMun.slice(0, 2))?.sigla ?? '';
  const municipio = (cMun: string) => (/^\d{7}$/.test(cMun) ? { uf: ufDoMunicipio(cMun), mun: cMun } : { uf: '', mun: '' });

  const prest = primeiro(infDPS, 'prest');
  const cnpj = caminho(prest, 'CNPJ') || caminho(infNFSe, 'emit/CNPJ');
  if (!cnpj) avisos.push('O prestador não tem CNPJ na nota (pessoa física ou exterior): informe o CNPJ manualmente, se houver.');
  const regime = REGIME[caminho(prest, 'regTrib/opSimpNac')];

  const prestador = municipio(caminho(infNFSe, 'emit/enderNac/cMun'));
  const prestacao = municipio(caminho(infDPS, 'serv/locPrest/cLocPrestacao'));
  if (!prestacao.mun && caminho(infDPS, 'serv/locPrest/cPaisPrestacao')) avisos.push('Serviço prestado no exterior: confira o local da prestação.');
  const incidencia = municipio(caminho(infNFSe, 'cLocIncid'));

  const cTribNac = caminho(infDPS, 'serv/cServ/cTribNac');
  const trib = primeiro(infDPS, 'trib');
  const tribFed = primeiro(trib, 'tribFed');
  const tpRetPisCofins = caminho(tribFed, 'piscofins/tpRetPisCofins');
  const tpRetIss = caminho(trib, 'tribMun/tpRetISSQN');

  const toma = primeiro(infDPS, 'toma');
  const tomador = municipio(caminho(toma, 'end/endNac/cMun'));

  const ibsCbsDps = primeiro(infDPS, 'IBSCBS');
  const ibsCbsNota = infNFSe ? Array.from(infNFSe.children).find((c) => c.localName === 'IBSCBS') : undefined;

  const campos: Partial<Formulario> = {
    cnpj: cnpj ? mascararCnpj(cnpj) : '',
    razaoSocial: caminho(infNFSe, 'emit/xNome'),
    ...(regime ? { regime, regimeOrigem: 'XML' as const } : {}),
    numero: caminho(infNFSe, 'nNFSe') || caminho(infDPS, 'nDPS'),
    dataEmissao: data(caminho(infDPS, 'dhEmi')),
    dataFatoGerador: data(caminho(infDPS, 'dCompet')),
    ufPrestador: caminho(infNFSe, 'emit/enderNac/UF') || prestador.uf,
    municipioPrestador: prestador.mun,
    ufPrestacao: prestacao.uf,
    municipioPrestacao: prestacao.mun,
    ufIncidencia: incidencia.uf,
    municipioIncidenciaIss: incidencia.mun,
    // cTribNac = item (2) + subitem (2) + desdobro (2): "040301" → "4.03"
    codigoServico: /^\d{6}$/.test(cTribNac) ? `${Number(cTribNac.slice(0, 2))}.${cTribNac.slice(2, 4)}` : '',
    descricaoServico: caminho(infDPS, 'serv/cServ/xDescServ'),
    valorBruto: dinheiro(caminho(infDPS, 'valores/vServPrest/vServ')),
    descontos: dinheiro(caminho(infDPS, 'valores/vDescCondIncond/vDescIncond')),
    deducoes: dinheiro(caminho(infDPS, 'valores/vDedRed/vDR')),
    baseCalculo: dinheiro(caminho(infNFSe, 'valores/vBC')),
    aliquotaIss: percentual(caminho(infNFSe, 'valores/pAliqAplic') || caminho(trib, 'tribMun/pAliq')),
    issDestacado: dinheiro(caminho(infNFSe, 'valores/vISSQN')),
    issRetido: tpRetIss === '1' ? 'NAO' : tpRetIss === '2' || tpRetIss === '3' ? 'SIM' : '',
    irrf: dinheiro(caminho(tribFed, 'vRetIRRF')),
    csll: dinheiro(caminho(tribFed, 'vRetCSLL')),
    inss: dinheiro(caminho(tribFed, 'vRetCP')),
    // vPis/vCofins só são retenção quando tpRetPisCofins indica; senão são da apuração própria do prestador
    pis: PIS_RETIDO.includes(tpRetPisCofins) ? dinheiro(caminho(tribFed, 'piscofins/vPis')) : '',
    cofins: COFINS_RETIDA.includes(tpRetPisCofins) ? dinheiro(caminho(tribFed, 'piscofins/vCofins')) : '',
    tomadorPj: caminho(toma, 'CNPJ') ? 'SIM' : caminho(toma, 'CPF') ? 'NAO' : 'SIM',
    ufTomador: tomador.uf,
    municipioTomador: tomador.mun,
    nbs: mascararNbs(caminho(infDPS, 'serv/cServ/cNBS')),
    cst: caminho(ibsCbsDps, 'valores/trib/gIBSCBS/CST'),
    cClassTrib: caminho(ibsCbsDps, 'valores/trib/gIBSCBS/cClassTrib'),
    indicadorOperacao: caminho(ibsCbsDps, 'cIndOp'),
    cbsDestacada: dinheiro(caminho(ibsCbsNota, 'totCIBS/gCBS/vCBS')),
    ibsUfDestacado: dinheiro(caminho(ibsCbsNota, 'totCIBS/gIBS/gIBSUFTot/vIBSUF')),
    ibsMunDestacado: dinheiro(caminho(ibsCbsNota, 'totCIBS/gIBS/gIBSMunTot/vIBSMun')),
  };
  if (!infNFSe) avisos.push('O arquivo é só a DPS (sem a NFS-e gerada): número da nota, base, ISS e município de incidência não vêm preenchidos.');
  if (tpRetPisCofins === '' && caminho(tribFed, 'piscofins/vPis')) avisos.push('PIS/COFINS da nota não indicam retenção: os campos de retenção ficaram vazios.');
  return { campos, avisos };
}
