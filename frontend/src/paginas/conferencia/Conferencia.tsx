import { useEffect, useRef, useState } from 'react';
import { enviar, ErroApi, obter, type ResultadoCnpj, type ResultadoConferencia, type RespostaConsulta } from '../../api';
import {
  Cabecalho,
  Campo,
  Carregando,
  ErroRequisicao,
  Mensagem,
  Opcoes,
  SeletorMunicipio,
  useUfs,
} from '../../componentes/Comuns';
import { lerNfseXml } from './importarXml';
import {
  cnpjValido,
  dataHora,
  mascararCnpj,
  mascararCodigoServico,
  mascararData,
  mascararNbs,
  mascararPercentual,
  mascararValor,
  soDigitos,
  isoParaData,
} from '../../util/mascaras';
import {
  apartirDe2027,
  campoDoBackend,
  dataReferencia,
  ehSimples,
  FORMULARIO_VAZIO,
  montarRequisicao,
  validarFornecedor,
  validarNota,
  validarTudo,
  type Erros,
  type Formulario,
  type Regime,
  type Resposta,
} from './formulario';
import ResultadoView from './Resultado';
import FichaCadastral from '../../componentes/FichaCadastral';
import { ChipsRetencoes, useNaturezas } from '../../componentes/Naturezas';

interface DadosServico {
  servico: { codigo: string; descricao: string };
  nbsRelacionadas: { nbs: string; descricao: string }[];
  localIncidenciaIss: { local: string; regra: string; questionado: boolean };
  tomadorResponsavelPelaLc116: boolean;
}

interface DadosNbs {
  nbs?: { item?: string; posicao?: string };
  classificacoesNfse: {
    codigoSituacaoTributaria: string;
    descricaoSituacaoTributaria: string;
    codigoClassificacaoTributaria: string;
    descricaoClassificacaoTributaria: string;
  }[];
  indicadoresOperacao: { cIndOp: string; tipoOperacao?: string; localIncidencia?: string }[];
}

interface AtividadeSimples {
  codigo: string;
  descricao: string;
  admissivelNoDocumento?: boolean;
  sujeitaFatorR?: boolean;
}

const SIM_NAO_NAOSEI: { valor: Resposta; rotulo: string }[] = [
  { valor: 'SIM', rotulo: 'Sim' },
  { valor: 'NAO', rotulo: 'Não' },
  { valor: 'NAO_SEI', rotulo: 'Não sei' },
];

const REGIMES: { valor: Regime; rotulo: string }[] = [
  { valor: 'REGIME_REGULAR', rotulo: 'Regime regular (Lucro Real/Presumido)' },
  { valor: 'SIMPLES_NACIONAL', rotulo: 'Simples Nacional' },
  { valor: 'MEI', rotulo: 'MEI' },
  { valor: 'NAO_INFORMADO', rotulo: 'Não sei' },
];

export default function Conferencia() {
  const [f, setF] = useState<Formulario>(FORMULARIO_VAZIO);
  const [erros, setErros] = useState<Erros>({});
  const [cadastro, setCadastro] = useState<ResultadoCnpj | null>(null);
  const [consultandoCnpj, setConsultandoCnpj] = useState(false);
  const [servico, setServico] = useState<RespostaConsulta<DadosServico> | null>(null);
  const [nbsInfo, setNbsInfo] = useState<DadosNbs | null>(null);
  const [atividades, setAtividades] = useState<AtividadeSimples[]>([]);
  const [enviando, setEnviando] = useState(false);
  const [erroEnvio, setErroEnvio] = useState<unknown>(null);
  const [resultado, setResultado] = useState<ResultadoConferencia | null>(null);
  const [etapa, setEtapa] = useState(1);
  const topoResultado = useRef<HTMLDivElement>(null);
  const arquivoXml = useRef<HTMLInputElement>(null);
  const ufs = useUfs();
  const [importacao, setImportacao] = useState<{ nome: string; avisos: string[] } | null>(null);
  const [erroXml, setErroXml] = useState('');

  const set = <K extends keyof Formulario>(k: K, v: Formulario[K]) => {
    setF((a) => ({ ...a, [k]: v }));
    if (erros[k]) setErros((e) => ({ ...e, [k]: undefined }));
  };

  const dataRef = dataReferencia(f);
  const simples = ehSimples(f);
  const de2027 = apartirDe2027(f);

  // Código de serviço → descrição oficial, NBS relacionadas e local de incidência do ISS
  useEffect(() => {
    setServico(null);
    if (!/^\d{1,2}\.\d{2}$/.test(f.codigoServico)) return;
    let ativo = true;
    const t = setTimeout(() => {
      obter<RespostaConsulta<DadosServico>>(`/api/consulta/servicos/${f.codigoServico}`, { data: dataRef })
        .then((r) => ativo && setServico(r))
        .catch(() => ativo && setServico(null));
    }, 250);
    return () => {
      ativo = false;
      clearTimeout(t);
    };
  }, [f.codigoServico, dataRef]);

  // NBS → classificações (CST/cClassTrib) admitidas e indicadores de operação, pelo motor oficial
  useEffect(() => {
    setNbsInfo(null);
    const nbs = soDigitos(f.nbs, 9);
    if (nbs.length !== 9) return;
    let ativo = true;
    obter<RespostaConsulta<DadosNbs>>(`/api/consulta/nbs/${nbs}`, { data: dataRef })
      .then((r) => ativo && setNbsInfo(r.dados))
      .catch(() => ativo && setNbsInfo(null));
    return () => {
      ativo = false;
    };
  }, [f.nbs, dataRef]);

  // Atividades do Simples Nacional (motor oficial do Simples), somente a partir de 2027
  useEffect(() => {
    setAtividades([]);
    if (!simples || !de2027) return;
    let ativo = true;
    obter<RespostaConsulta<AtividadeSimples[]>>('/api/consulta/simples/atividades', { data: dataRef, tpDoc: '91' })
      .then((r) => ativo && setAtividades(r.dados.filter((a) => a.admissivelNoDocumento !== false)))
      .catch(() => ativo && setAtividades([]));
    return () => {
      ativo = false;
    };
  }, [simples, de2027, dataRef]);

  async function consultarCnpj() {
    const e = validarFornecedor(f);
    setErros((a) => ({ ...a, ...e, cnpj: e.cnpj }));
    if (e.cnpj) return;
    setConsultandoCnpj(true);
    setCadastro(null);
    try {
      const r = await obter<ResultadoCnpj>(`/api/cnpj/${soDigitosOuLetras(f.cnpj)}`);
      setCadastro(r);
      const d = r.dados;
      if (r.situacao === 'ENCONTRADO' && d) {
        const regime: Regime | '' = (d.regimeApurado as Regime | undefined) ?? '';
        setF((a) => ({
          ...a,
          razaoSocial: d.razaoSocial ?? a.razaoSocial,
          regime: regime || a.regime,
          regimeOrigem: regime ? 'CONSULTA' : a.regimeOrigem,
          ufPrestador: a.ufPrestador || d.uf || '',
          municipioPrestador: a.municipioPrestador || (d.codigoMunicipioIbge ? String(d.codigoMunicipioIbge) : ''),
        }));
      }
    } catch (err) {
      setCadastro({
        cnpj: f.cnpj,
        situacao: 'FONTE_INDISPONIVEL',
        mensagem: err instanceof ErroApi ? err.message : 'Não foi possível consultar o cadastro.',
      });
    } finally {
      setConsultandoCnpj(false);
    }
  }

  function avancar(para: number) {
    const e = para >= 2 ? { ...validarFornecedor(f), ...(para >= 3 ? validarNota(f) : {}) } : {};
    setErros(e);
    if (Object.values(e).some(Boolean)) return;
    setEtapa(Math.max(etapa, para));
    setTimeout(() => document.getElementById(`etapa-${para}`)?.scrollIntoView?.({ behavior: 'smooth' }), 50);
  }

  async function conferir() {
    const e = validarTudo(f);
    setErros(e);
    setErroEnvio(null);
    if (Object.values(e).some(Boolean)) {
      setErroEnvio(new ErroApi(400, 'DADOS_INVALIDOS', 'Corrija os campos destacados antes de conferir.'));
      return;
    }
    setEnviando(true);
    try {
      const r = await enviar<ResultadoConferencia>('/api/conferencia', montarRequisicao(f));
      setResultado(r);
      setTimeout(() => topoResultado.current?.scrollIntoView?.({ behavior: 'smooth' }), 50);
    } catch (err) {
      setErroEnvio(err);
      if (err instanceof ErroApi && err.campos.length) {
        const novo: Erros = {};
        err.campos.forEach((c) => {
          const k = campoDoBackend(c.campo);
          if (k) novo[k] = c.mensagem;
        });
        setErros(novo);
      }
    } finally {
      setEnviando(false);
    }
  }

  async function importarXml(arquivo?: File) {
    setErroXml('');
    setImportacao(null);
    if (!arquivo) return;
    if (arquivo.size > 2_000_000) {
      setErroXml('Arquivo grande demais para uma NFS-e (limite de 2 MB).');
      return;
    }
    try {
      const { campos, avisos } = lerNfseXml(await arquivo.text(), ufs);
      setF({ ...FORMULARIO_VAZIO, ...campos });
      setErros({});
      setCadastro(null);
      setResultado(null);
      setErroEnvio(null);
      setEtapa(campos.nbs || campos.cst ? 4 : 3);
      setImportacao({ nome: arquivo.name, avisos });
    } catch (e) {
      setErroXml(e instanceof Error ? e.message : 'Não foi possível ler o arquivo.');
    }
  }

  function novaConferencia() {
    setImportacao(null);
    setErroXml('');
    setF(FORMULARIO_VAZIO);
    setErros({});
    setCadastro(null);
    setResultado(null);
    setErroEnvio(null);
    setEtapa(1);
    window.scrollTo?.(0, 0);
  }

  const inp = (k: keyof Formulario, mascara?: (v: string) => string, extra?: Record<string, unknown>) => ({
    id: k,
    value: f[k] as string,
    onChange: (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) =>
      set(k, (mascara ? mascara(e.target.value) : e.target.value) as never),
    'aria-invalid': !!erros[k],
    'aria-describedby': erros[k] ? `${k}-erro` : undefined,
    autoComplete: 'off',
    ...extra,
  });
  const valor = (k: keyof Formulario) => inp(k, mascararValor, { inputMode: 'numeric', placeholder: '0,00' });

  return (
    <>
      <Cabecalho titulo="Conferência fiscal">
        Confira uma nota fiscal de serviço (NFS-e). Preencha as etapas: os campos seguintes aparecem conforme as
        informações da operação. Os dados são usados somente nesta conferência e não ficam gravados.
      </Cabecalho>

      <div className="bloco importar-xml">
        <div>
          <strong>Tem o XML da nota?</strong>{' '}
          <span className="texto-suave">Importe e os campos são preenchidos. O arquivo é lido no seu navegador e não é enviado.</span>
        </div>
        <button type="button" className="escuro" onClick={() => arquivoXml.current?.click()}>
          Importar XML da NFS-e
        </button>
        <input
          ref={arquivoXml}
          type="file"
          accept=".xml,text/xml,application/xml"
          hidden
          aria-label="Arquivo XML da NFS-e"
          onChange={(e) => {
            importarXml(e.target.files?.[0]);
            e.target.value = '';
          }}
        />
      </div>
      {erroXml && <Mensagem tipo="erro">{erroXml}</Mensagem>}
      {importacao && (
        <Mensagem tipo="ok">
          <strong>XML “{importacao.nome}” importado.</strong> Confira os campos e escolha a natureza do rendimento na etapa 3.
          {importacao.avisos.length > 0 && (
            <ul>
              {importacao.avisos.map((a) => (
                <li key={a}>{a}</li>
              ))}
            </ul>
          )}
        </Mensagem>
      )}

      {/* ---------------- Etapa 1: Fornecedor ---------------- */}
      <section className="bloco" id="etapa-1">
        <div className="bloco-titulo">
          <h2>
            <span className="etapa-num">1</span>Fornecedor
          </h2>
          <span className="subtitulo">Prestador do serviço</span>
        </div>
        <div className="grade">
          <Campo id="cnpj" rotulo="CNPJ do fornecedor" erro={erros.cnpj} ajuda="Aceita o CNPJ numérico e o alfanumérico.">
            <input {...inp('cnpj', mascararCnpj, { placeholder: '00.000.000/0000-00', maxLength: 18 })} />
          </Campo>
          <div className="campo" style={{ justifyContent: 'flex-end' }}>
            <button type="button" className="escuro" onClick={consultarCnpj} disabled={consultandoCnpj || !cnpjValido(f.cnpj)}>
              {consultandoCnpj ? 'Consultando…' : 'Consultar dados cadastrais'}
            </button>
          </div>
          <Campo id="razaoSocial" rotulo="Razão social" opcional ajuda="Preenchida pela consulta, quando disponível.">
            <input {...inp('razaoSocial', undefined, { maxLength: 200 })} />
          </Campo>
        </div>

        {consultandoCnpj && <Carregando texto="Consultando a fonte cadastral…" />}
        {cadastro && <BlocoCadastro cadastro={cadastro} />}

        <div className="campo" style={{ marginTop: '1rem' }}>
          <label>
            Regime tributário do fornecedor{' '}
            {f.regimeOrigem === 'CONSULTA' ? (
              <span className="etiqueta" title={cadastro?.dados?.baseRegimeApurado ?? undefined}>
                conforme a fonte cadastral
              </span>
            ) : f.regimeOrigem === 'XML' ? (
              <span className="etiqueta nao-confirmado">conforme o XML da nota — não confirmado no cadastro</span>
            ) : f.regime && f.regime !== 'NAO_INFORMADO' ? (
              <span className="etiqueta nao-confirmado">informado manualmente — não confirmado</span>
            ) : null}
          </label>
          <Opcoes
            nome="regime"
            valor={f.regime}
            opcoes={REGIMES}
            aoMudar={(v) => setF((a) => ({ ...a, regime: v, regimeOrigem: 'MANUAL' }))}
          />
          <span className="ajuda">
            {f.regimeOrigem === 'CONSULTA' && cadastro?.dados?.baseRegimeApurado
              ? `Preenchido automaticamente: ${cadastro.dados.baseRegimeApurado}. `
              : ''}
            Define as regras de retenção e qual calculadora oficial será usada (Regime Regular ou Simples Nacional).
          </span>
        </div>
        {etapa === 1 && (
          <div className="botoes">
            <button type="button" className="primario" onClick={() => avancar(2)}>
              Continuar
            </button>
          </div>
        )}
      </section>

      {/* ---------------- Etapa 2: Nota ---------------- */}
      {etapa >= 2 && (
        <section className="bloco" id="etapa-2">
          <div className="bloco-titulo">
            <h2>
              <span className="etapa-num">2</span>Dados da nota
            </h2>
            <span className="subtitulo">Como estão no documento</span>
          </div>
          <h3>Identificação e datas</h3>
          <div className="grade">
            <Campo id="numero" rotulo="Número da nota" opcional>
              <input {...inp('numero', (v) => v.slice(0, 20))} />
            </Campo>
            <Campo id="dataEmissao" rotulo="Data de emissão" erro={erros.dataEmissao}>
              <input {...inp('dataEmissao', mascararData, { placeholder: 'dd/mm/aaaa', inputMode: 'numeric' })} />
            </Campo>
            <Campo
              id="dataFatoGerador"
              rotulo="Data do fato gerador"
              opcional
              erro={erros.dataFatoGerador}
              ajuda="Data da prestação. Se vazia, vale a emissão. É ela que define a legislação vigente."
            >
              <input {...inp('dataFatoGerador', mascararData, { placeholder: 'dd/mm/aaaa', inputMode: 'numeric' })} />
            </Campo>
          </div>
          {dataRef && (
            <p className="texto-suave" style={{ marginTop: '0.6rem' }}>
              Legislação considerada: a vigente em <strong>{isoParaData(dataRef)}</strong>.
            </p>
          )}

          <hr className="separador" />
          <h3>Locais</h3>
          <div className="grade g2">
            <SeletorMunicipio
              id="prestador"
              rotulo="Município do prestador"
              uf={f.ufPrestador}
              municipio={f.municipioPrestador}
              aoMudarUf={(v) => set('ufPrestador', v)}
              aoMudarMunicipio={(v) => set('municipioPrestador', v)}
              ajuda="Estabelecimento que prestou o serviço."
            />
            <SeletorMunicipio
              id="prestacao"
              rotulo="Município da prestação"
              uf={f.ufPrestacao}
              municipio={f.municipioPrestacao}
              aoMudarUf={(v) => set('ufPrestacao', v)}
              aoMudarMunicipio={(v) => set('municipioPrestacao', v)}
              ajuda="Onde o serviço foi executado."
            />
            <SeletorMunicipio
              id="incidencia"
              rotulo="Município de incidência do ISS (na nota)"
              opcional
              uf={f.ufIncidencia}
              municipio={f.municipioIncidenciaIss}
              aoMudarUf={(v) => set('ufIncidencia', v)}
              aoMudarMunicipio={(v) => set('municipioIncidenciaIss', v)}
              ajuda="Município indicado no documento como local de incidência."
            />
          </div>

          <hr className="separador" />
          <h3>Serviço</h3>
          <div className="grade">
            <Campo
              id="codigoServico"
              rotulo="Código do serviço (LC 116/2003)"
              erro={erros.codigoServico}
              ajuda="Subitem da lista, por exemplo 4.03 ou 17.05."
            >
              <input {...inp('codigoServico', mascararCodigoServico, { placeholder: '0.00', inputMode: 'decimal' })} />
            </Campo>
            <Campo id="descricaoServico" rotulo="Descrição do serviço" opcional amplo>
              <input {...inp('descricaoServico', (v) => v.slice(0, 2000))} />
            </Campo>
          </div>
          {servico && (
            <div className="mensagem info">
              <strong>
                {servico.dados.servico.codigo} — {servico.dados.servico.descricao}
              </strong>
              <br />
              Local de incidência do ISS: {servico.dados.localIncidenciaIss.local} ({servico.dados.localIncidenciaIss.regra})
              {servico.dados.localIncidenciaIss.questionado && ' — dispositivo questionado no STF'}
              {servico.dados.tomadorResponsavelPelaLc116 && (
                <>
                  <br />O tomador pessoa jurídica é responsável pelo recolhimento (LC 116/2003, art. 6º, § 2º, II).
                </>
              )}
            </div>
          )}
          {f.codigoServico.length >= 4 && !servico && /^\d{1,2}\.\d{2}$/.test(f.codigoServico) && (
            <p className="texto-suave">Subitem não localizado na base oficial para a data informada.</p>
          )}

          <hr className="separador" />
          <h3>Valores e ISS</h3>
          <div className="grade">
            <Campo id="valorBruto" rotulo="Valor bruto (R$)" erro={erros.valorBruto}>
              <input {...valor('valorBruto')} />
            </Campo>
            <Campo id="descontos" rotulo="Descontos incondicionais (R$)" opcional erro={erros.descontos}>
              <input {...valor('descontos')} />
            </Campo>
            <Campo id="deducoes" rotulo="Deduções (R$)" opcional erro={erros.deducoes} ajuda="Somente as previstas em lei.">
              <input {...valor('deducoes')} />
            </Campo>
            <Campo id="baseCalculo" rotulo="Base de cálculo do ISS (R$)" opcional erro={erros.baseCalculo}>
              <input {...valor('baseCalculo')} />
            </Campo>
            <Campo id="aliquotaIss" rotulo="Alíquota do ISS na nota (%)" opcional erro={erros.aliquotaIss}>
              <input {...inp('aliquotaIss', mascararPercentual, { inputMode: 'decimal', placeholder: '5' })} />
            </Campo>
            <Campo id="issDestacado" rotulo="Valor do ISS (R$)" opcional erro={erros.issDestacado}>
              <input {...valor('issDestacado')} />
            </Campo>
            <div className="campo">
              <label>ISS retido pelo tomador?</label>
              <Opcoes nome="issRetido" valor={f.issRetido} opcoes={SIM_NAO_NAOSEI.slice(0, 2)} aoMudar={(v) => set('issRetido', v)} />
            </div>
          </div>

          <hr className="separador" />
          <h3>Retenções federais na nota</h3>
          <p className="texto-suave">Deixe em branco o que não consta no documento.</p>
          <div className="grade">
            <Campo id="irrf" rotulo="IRRF (R$)" opcional erro={erros.irrf}>
              <input {...valor('irrf')} />
            </Campo>
            <Campo id="pis" rotulo="PIS retido (R$)" opcional erro={erros.pis}>
              <input {...valor('pis')} />
            </Campo>
            <Campo id="cofins" rotulo="COFINS retida (R$)" opcional erro={erros.cofins}>
              <input {...valor('cofins')} />
            </Campo>
            <Campo id="csll" rotulo="CSLL retida (R$)" opcional erro={erros.csll}>
              <input {...valor('csll')} />
            </Campo>
            <Campo id="inss" rotulo="INSS retido (R$)" opcional erro={erros.inss}>
              <input {...valor('inss')} />
            </Campo>
            <Campo id="outrasRetencoes" rotulo="Outras retenções (R$)" opcional erro={erros.outrasRetencoes}>
              <input {...valor('outrasRetencoes')} />
            </Campo>
            <Campo id="informacoesComplementares" rotulo="Informações complementares" opcional amplo>
              <textarea {...inp('informacoesComplementares', (v) => v.slice(0, 2000))} />
            </Campo>
          </div>
          {etapa === 2 && (
            <div className="botoes">
              <button type="button" className="primario" onClick={() => avancar(3)}>
                Continuar
              </button>
            </div>
          )}
        </section>
      )}

      {/* ---------------- Etapa 3: Tomador e retenções ---------------- */}
      {etapa >= 3 && (
        <section className="bloco" id="etapa-3">
          <div className="bloco-titulo">
            <h2>
              <span className="etapa-num">3</span>Tomador e natureza do serviço
            </h2>
            <span className="subtitulo">Necessário para avaliar as retenções</span>
          </div>
          <div className="grade g2">
            <div className="campo">
              <label>O tomador é pessoa jurídica?</label>
              <Opcoes nome="tomadorPj" valor={f.tomadorPj} opcoes={SIM_NAO_NAOSEI} aoMudar={(v) => set('tomadorPj', v)} />
            </div>
            <SeletorMunicipio
              id="tomador"
              rotulo="Município do tomador"
              opcional
              uf={f.ufTomador}
              municipio={f.municipioTomador}
              aoMudarUf={(v) => set('ufTomador', v)}
              aoMudarMunicipio={(v) => set('municipioTomador', v)}
              ajuda="Usado nos serviços em que o ISS é devido no local do tomador."
            />
            <CampoNatureza
              valor={f.naturezaRendimento}
              codigoServico={f.codigoServico}
              aoMudar={(v) => set('naturezaRendimento', v)}
            />
            <div className="campo">
              <label>Há cessão de mão de obra ou empreitada (INSS)?</label>
              <Opcoes nome="cessao" valor={f.cessaoMaoDeObra} opcoes={SIM_NAO_NAOSEI} aoMudar={(v) => set('cessaoMaoDeObra', v)} />
              <span className="ajuda">Lei 8.212/1991, art. 31.</span>
            </div>
            <Campo
              id="aliquotaIssMunicipal"
              rotulo="Alíquota do ISS na lei municipal (%)"
              opcional
              erro={erros.aliquotaIssMunicipal}
              ajuda="Não há base nacional oficial de alíquotas de ISS: informe a da legislação do município, se souber."
            >
              <input {...inp('aliquotaIssMunicipal', mascararPercentual, { inputMode: 'decimal' })} />
            </Campo>
          </div>
          {etapa === 3 && (
            <div className="botoes">
              <button type="button" className="primario" onClick={() => avancar(4)}>
                Continuar
              </button>
            </div>
          )}
        </section>
      )}

      {/* ---------------- Etapa 4: Reforma Tributária ---------------- */}
      {etapa >= 4 && (
        <section className="bloco" id="etapa-4">
          <div className="bloco-titulo">
            <h2>
              <span className="etapa-num">4</span>Reforma Tributária (CBS/IBS)
            </h2>
            <span className="subtitulo">Opcional — calculado pela calculadora oficial da Receita Federal</span>
          </div>
          <p className="texto-suave">
            Preencha com as informações do grupo IBS/CBS da nota. Sem NBS, CST e cClassTrib não é possível calcular
            pelo motor oficial.
          </p>
          <div className="grade">
            <Campo id="nbs" rotulo="NBS" erro={erros.nbs} ajuda="Nomenclatura Brasileira de Serviços (9 dígitos).">
              <input {...inp('nbs', mascararNbs, { placeholder: '0.0000.00.00', inputMode: 'numeric' })} />
            </Campo>
            <Campo id="cst" rotulo="CST do IBS/CBS" erro={erros.cst}>
              <input {...inp('cst', (v) => soDigitos(v, 3), { inputMode: 'numeric', placeholder: '000' })} />
            </Campo>
            <Campo id="cClassTrib" rotulo="cClassTrib" erro={erros.cClassTrib}>
              <input {...inp('cClassTrib', (v) => soDigitos(v, 6), { inputMode: 'numeric', placeholder: '000000' })} />
            </Campo>
            <Campo
              id="indicadorOperacao"
              rotulo="Indicador da operação (cIndOp)"
              opcional
              erro={erros.indicadorOperacao}
              ajuda="Define o local de incidência do IBS/CBS."
            >
              <input {...inp('indicadorOperacao', (v) => soDigitos(v, 6), { inputMode: 'numeric' })} />
            </Campo>
          </div>

          {servico && servico.dados.nbsRelacionadas.length > 0 && !f.nbs && (
            <div className="mensagem info">
              NBS correlacionadas ao subitem {servico.dados.servico.codigo} na base oficial:{' '}
              {servico.dados.nbsRelacionadas.slice(0, 8).map((n, i) => (
                <span key={n.nbs}>
                  {i > 0 && ', '}
                  <button type="button" className="link-botao" onClick={() => set('nbs', mascararNbs(n.nbs))} title={n.descricao}>
                    {mascararNbs(n.nbs)}
                  </button>
                </span>
              ))}
            </div>
          )}
          {nbsInfo && (
            <div className="mensagem info">
              {nbsInfo.nbs?.item && (
                <>
                  <strong>{nbsInfo.nbs.item}</strong>
                  <br />
                </>
              )}
              {nbsInfo.classificacoesNfse.length > 0 ? (
                <>
                  Classificações admitidas para esta NBS na NFS-e (motor oficial):{' '}
                  {nbsInfo.classificacoesNfse.map((c, i) => (
                    <span key={c.codigoClassificacaoTributaria}>
                      {i > 0 && ' · '}
                      <button
                        type="button"
                        className="link-botao"
                        title={c.descricaoClassificacaoTributaria}
                        onClick={() => setF((a) => ({ ...a, cst: c.codigoSituacaoTributaria, cClassTrib: c.codigoClassificacaoTributaria }))}
                      >
                        CST {c.codigoSituacaoTributaria} / {c.codigoClassificacaoTributaria}
                      </button>
                    </span>
                  ))}
                </>
              ) : (
                'Nenhuma classificação tributária vinculada a esta NBS na data.'
              )}
              {nbsInfo.indicadoresOperacao.length > 0 && (
                <>
                  <br />
                  Indicadores de operação:{' '}
                  {nbsInfo.indicadoresOperacao.map((o, i) => (
                    <span key={o.cIndOp}>
                      {i > 0 && ' · '}
                      <button type="button" className="link-botao" title={o.tipoOperacao} onClick={() => set('indicadorOperacao', o.cIndOp)}>
                        {o.cIndOp}
                      </button>
                      {o.localIncidencia && <span className="texto-suave"> ({o.localIncidencia})</span>}
                    </span>
                  ))}
                </>
              )}
            </div>
          )}

          <h3 style={{ marginTop: '1rem' }}>Valores destacados na nota</h3>
          <div className="grade">
            <Campo id="cbsDestacada" rotulo="CBS (R$)" opcional erro={erros.cbsDestacada}>
              <input {...valor('cbsDestacada')} />
            </Campo>
            <Campo id="ibsUfDestacado" rotulo="IBS estadual (R$)" opcional erro={erros.ibsUfDestacado}>
              <input {...valor('ibsUfDestacado')} />
            </Campo>
            <Campo id="ibsMunDestacado" rotulo="IBS municipal (R$)" opcional erro={erros.ibsMunDestacado}>
              <input {...valor('ibsMunDestacado')} />
            </Campo>
          </div>

          {!simples && de2027 && (
            <>
              <h3 style={{ marginTop: '1rem' }}>Alíquotas nominais (a partir de 2027)</h3>
              <Mensagem tipo="atencao">
                A base oficial da calculadora ainda não traz alíquotas de referência para 2027 em diante. Informe as
                alíquotas nominais aplicáveis; o resultado será marcado pelo motor como <strong>cálculo simulado</strong>.
              </Mensagem>
              <div className="grade">
                <Campo id="aliqCbs" rotulo="CBS (%)" erro={erros.aliqCbs}>
                  <input {...inp('aliqCbs', mascararPercentual, { inputMode: 'decimal' })} />
                </Campo>
                <Campo id="aliqIbsEstadual" rotulo="IBS estadual (%)" erro={erros.aliqIbsEstadual}>
                  <input {...inp('aliqIbsEstadual', mascararPercentual, { inputMode: 'decimal' })} />
                </Campo>
                <Campo id="aliqIbsMunicipal" rotulo="IBS municipal (%)" erro={erros.aliqIbsMunicipal}>
                  <input {...inp('aliqIbsMunicipal', mascararPercentual, { inputMode: 'decimal' })} />
                </Campo>
              </div>
            </>
          )}

          {simples && (
            <>
              <h3 style={{ marginTop: '1rem' }}>Simples Nacional</h3>
              {!de2027 ? (
                <Mensagem tipo="info">
                  A calculadora oficial do Simples Nacional calcula CBS/IBS para fatos geradores a partir de 01/01/2027.
                  Para datas anteriores, o resultado indicará que o cálculo não é suportado pelo motor.
                </Mensagem>
              ) : (
                <div className="grade">
                  <Campo id="opSimpNac" rotulo="Situação no Simples (opSimpNac)" opcional>
                    <select id="opSimpNac" value={f.opSimpNac} onChange={(e) => set('opSimpNac', e.target.value)}>
                      <option value="">Automático ({f.regime === 'MEI' ? '2 — MEI' : '3 — ME/EPP'})</option>
                      <option value="2">2 — MEI</option>
                      <option value="3">3 — ME/EPP</option>
                      <option value="4">4 — Opção pendente</option>
                    </select>
                  </Campo>
                  {f.regime !== 'MEI' && (
                    <>
                      <Campo id="regApIBSCBSSN" rotulo="Apuração do IBS/CBS (regApIBSCBSSN)">
                        <select id="regApIBSCBSSN" value={f.regApIBSCBSSN} onChange={(e) => set('regApIBSCBSSN', e.target.value)}>
                          <option value="">Selecione</option>
                          <option value="1">1 — IBS e CBS pelo Simples</option>
                          <option value="2">2 — CBS pelo Simples e IBS pelo regime regular</option>
                          <option value="3">3 — IBS e CBS pelo regime regular</option>
                        </select>
                      </Campo>
                      <Campo id="regApTribSN" rotulo="Apuração dos tributos federais e ISS (regApTribSN)">
                        <select id="regApTribSN" value={f.regApTribSN} onChange={(e) => set('regApTribSN', e.target.value)}>
                          <option value="">Selecione</option>
                          <option value="1">1 — Federais e ISS pelo Simples</option>
                          <option value="2">2 — Federais pelo Simples e ISS fora</option>
                          <option value="3">3 — Federais e ISS fora do Simples</option>
                        </select>
                      </Campo>
                    </>
                  )}
                  <Campo id="cAtivSN" rotulo="Atividade do Simples (cAtivSN)" ajuda="Catálogo oficial vigente na data.">
                    <select id="cAtivSN" value={f.cAtivSN} onChange={(e) => set('cAtivSN', e.target.value)}>
                      <option value="">Selecione</option>
                      {atividades.map((a) => (
                        <option key={a.codigo} value={a.codigo}>
                          {a.codigo} — {a.descricao.length > 90 ? a.descricao.slice(0, 90) + '…' : a.descricao}
                        </option>
                      ))}
                    </select>
                  </Campo>
                  {atividades.find((a) => a.codigo === f.cAtivSN)?.sujeitaFatorR && (
                    <div className="campo">
                      <label>Fator "r" igual ou superior a 28%?</label>
                      <Opcoes nome="fatorR" valor={f.fatorR} opcoes={SIM_NAO_NAOSEI.slice(0, 2)} aoMudar={(v) => set('fatorR', v)} />
                    </div>
                  )}
                  <Campo id="pCBSSN" rotulo="Alíquota efetiva CBS no Simples (%)" erro={erros.pCBSSN} ajuda="Calculada no PGDAS-D.">
                    <input {...inp('pCBSSN', (v) => v.replace(/[^\d,]/g, '').slice(0, 10), { inputMode: 'decimal' })} />
                  </Campo>
                  <Campo id="pIBSSN" rotulo="Alíquota efetiva IBS no Simples (%)" erro={erros.pIBSSN}>
                    <input {...inp('pIBSSN', (v) => v.replace(/[^\d,]/g, '').slice(0, 10), { inputMode: 'decimal' })} />
                  </Campo>
                  <Campo id="tribISSQN" rotulo="Tributação do ISSQN" opcional>
                    <select id="tribISSQN" value={f.tribISSQN} onChange={(e) => set('tribISSQN', e.target.value)}>
                      <option value="">Automático</option>
                      <option value="1">1 — Operação tributável</option>
                      <option value="2">2 — Imunidade</option>
                      <option value="3">3 — Exportação de serviço</option>
                      <option value="4">4 — Não incidência</option>
                    </select>
                  </Campo>
                  <Campo id="tpRetISSQN" rotulo="Retenção do ISSQN" opcional>
                    <select id="tpRetISSQN" value={f.tpRetISSQN} onChange={(e) => set('tpRetISSQN', e.target.value)}>
                      <option value="">Automático (pelo campo “ISS retido”)</option>
                      <option value="1">1 — Não retido</option>
                      <option value="2">2 — Retido pelo tomador</option>
                      <option value="3">3 — Retido pelo intermediário</option>
                    </select>
                  </Campo>
                </div>
              )}
            </>
          )}

          <hr className="separador" />
          <label className="opcao" style={{ display: 'inline-flex' }}>
            <input
              type="checkbox"
              checked={f.consultarCadastro}
              onChange={(e) => set('consultarCadastro', e.target.checked)}
            />
            Consultar o cadastro do fornecedor durante a conferência
          </label>
          <ErroRequisicao erro={erroEnvio} />
          <div className="botoes">
            <button type="button" className="primario" onClick={conferir} disabled={enviando}>
              {enviando ? 'Conferindo…' : 'Conferir nota'}
            </button>
            <button type="button" className="secundario" onClick={novaConferencia}>
              Limpar tudo
            </button>
          </div>
        </section>
      )}

      <div ref={topoResultado} />
      {enviando && <Carregando texto="Conferindo com as regras e as calculadoras oficiais…" />}
      {resultado && <ResultadoView resultado={resultado} aoNovaConferencia={novaConferencia} />}
    </>
  );
}

function soDigitosOuLetras(v: string) {
  return v.toUpperCase().replace(/[^0-9A-Z]/g, '');
}

function BlocoCadastro({ cadastro }: { cadastro: ResultadoCnpj }) {
  const d = cadastro.dados;
  if (cadastro.situacao !== 'ENCONTRADO' || !d) {
    return (
      <Mensagem tipo={cadastro.situacao === 'NAO_ENCONTRADO' || cadastro.situacao === 'CNPJ_INVALIDO' ? 'erro' : 'atencao'}>
        {cadastro.mensagem ?? 'Dados cadastrais não disponíveis.'} Os dados informados manualmente serão marcados como
        não confirmados.
      </Mensagem>
    );
  }
  return (
    <div className="bloco" style={{ marginTop: '1rem', background: '#fafbfb' }}>
      <div className="bloco-titulo">
        <h3>Dados cadastrais</h3>
        <span className="etiqueta tipo">Informação cadastral</span>
      </div>
      <FichaCadastral d={d} />
      {d.aviso && <Mensagem tipo="atencao">{d.aviso}</Mensagem>}
      <div className="fontes">
        <strong>Fonte:</strong>{' '}
        {d.fonte?.url ? (
          <a href={d.fonte.url} target="_blank" rel="noopener noreferrer">
            {d.fonte.nome}
          </a>
        ) : (
          (d.fonte?.nome ?? cadastro.provedor)
        )}
        {' — consultado em '}
        {dataHora(cadastro.consultadoEm)}
      </div>
    </div>
  );
}

/** Uma pergunta só: a natureza do rendimento (Tabela 01 da EFD-Reinf) define o IRRF e a CSRF. */
function CampoNatureza({ valor, codigoServico, aoMudar }: { valor: string; codigoServico: string; aoMudar: (v: string) => void }) {
  const r = useNaturezas();
  const naturezas = r?.dados.naturezas ?? [];
  const sugeridas = (r?.dados.servicos[codigoServico] ?? [])
    .map((c) => naturezas.find((n) => n.codigo === c))
    .filter((n) => n !== undefined);
  const escolhida = naturezas.find((n) => n.codigo === valor);
  return (
    <div className="campo" style={{ gridColumn: '1 / -1' }}>
      <label htmlFor="naturezaRendimento">Natureza do rendimento (EFD-Reinf)</label>
      <select id="naturezaRendimento" value={valor} onChange={(e) => aoMudar(e.target.value)}>
        <option value="">Selecione</option>
        {naturezas.map((n) => (
          <option key={n.codigo} value={n.codigo}>
            {n.codigo} — {n.descricao}
          </option>
        ))}
        <option value="NAO_SUJEITO">Serviço sem retenção de IRRF e de PIS/COFINS/CSLL</option>
        <option value="NAO_SEI">Não sei</option>
      </select>
      {sugeridas.length > 0 && (
        <div className="natureza-sugestoes" aria-label="Sugestões para o código de serviço">
          <span className="ajuda" style={{ margin: 0 }}>
            Sugestão para o serviço {codigoServico}:
          </span>
          {sugeridas.map((n) => (
            <button key={n.codigo} type="button" className={valor === n.codigo ? 'ativa' : ''} onClick={() => aoMudar(n.codigo)}>
              {n.codigo} — {n.descricao.replace(/^Remuneração de serviços de /, '')}
            </button>
          ))}
        </div>
      )}
      {escolhida ? (
        <div className="caixa-retencoes">
          Retenções previstas: <ChipsRetencoes natureza={escolhida} />
          {escolhida.observacao && <div className="ajuda">{escolhida.observacao}</div>}
        </div>
      ) : (
        <span className="ajuda">Define o IRRF e a retenção de PIS/COFINS/CSLL, conforme a Tabela 01 da EFD-Reinf.</span>
      )}
    </div>
  );
}
