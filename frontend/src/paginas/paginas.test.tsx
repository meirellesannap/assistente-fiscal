import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import App from '../App';
import ResultadoView from './conferencia/Resultado';
import type { ResultadoConferencia } from '../api';

type Rota = { metodo?: string; resposta: unknown; status?: number };

/** Substitui o fetch por respostas fictícias, registrando as chamadas. */
function simularApi(rotas: Record<string, Rota>) {
  const chamadas: { url: string; init?: RequestInit }[] = [];
  vi.stubGlobal(
    'fetch',
    vi.fn(async (url: string, init?: RequestInit) => {
      chamadas.push({ url, init });
      const caminho = url.split('?')[0];
      const rota = rotas[caminho];
      if (!rota) return new Response(JSON.stringify({ erro: 'NAO_ENCONTRADO', mensagem: 'x' }), { status: 404 });
      return new Response(JSON.stringify(rota.resposta), { status: rota.status ?? 200, headers: { 'Content-Type': 'application/json' } });
    }),
  );
  return chamadas;
}

const STATUS = { motorRegimeRegular: { disponivel: true }, motorSimplesNacional: { disponivel: true } };

afterEach(() => {
  vi.unstubAllGlobals();
  localStorage.clear();
  sessionStorage.clear();
});

function abrir(caminho: string) {
  return render(
    <MemoryRouter initialEntries={[caminho]}>
      <App />
    </MemoryRouter>,
  );
}

describe('página inicial e menu', () => {
  it('exibe título, subtítulo e os itens do menu', async () => {
    simularApi({ '/api/status': { resposta: STATUS } });
    abrir('/');
    expect(screen.getByRole('heading', { name: 'ASSISTENTE FISCAL INTELIGENTE' })).toBeInTheDocument();
    expect(screen.getByText('Central de consulta, interpretação e conferência tributária')).toBeInTheDocument();
    const menu = screen.getByRole('navigation', { name: 'Menu principal' });
    for (const item of [
      'Conferência fiscal',
      'Consulta tributária',
      'Reforma Tributária',
      'Legislação e pesquisa',
    ]) {
      expect(within(menu).getByText(item)).toBeInTheDocument();
    }
    const outras = screen.getByRole('navigation', { name: 'Outras páginas' });
    expect(within(outras).getByText('Atualizações')).toBeInTheDocument();
    expect(within(outras).getByText('Sobre')).toBeInTheDocument();
    expect(await screen.findByText('Motores oficiais disponíveis')).toBeInTheDocument();
  });

  it('indica motor indisponível', async () => {
    simularApi({ '/api/status': { resposta: { motorRegimeRegular: { disponivel: false }, motorSimplesNacional: { disponivel: true } } } });
    abrir('/');
    expect(await screen.findByText('Motor oficial indisponível')).toBeInTheDocument();
  });
});

describe('conferência', () => {
  it('valida o CNPJ e libera as etapas progressivamente', async () => {
    const u = userEvent.setup();
    simularApi({ '/api/status': { resposta: STATUS } });
    abrir('/conferencia');
    expect(screen.queryByText('Dados da nota')).not.toBeInTheDocument();
    await u.type(screen.getByLabelText(/CNPJ do fornecedor/), '11222333000180');
    await u.click(screen.getByRole('button', { name: 'Continuar' }));
    expect(screen.getByText('CNPJ inválido: confira os dígitos.')).toBeInTheDocument();
    expect(screen.queryByText('Dados da nota')).not.toBeInTheDocument();

    await u.clear(screen.getByLabelText(/CNPJ do fornecedor/));
    await u.type(screen.getByLabelText(/CNPJ do fornecedor/), '11222333000181');
    expect(screen.getByLabelText(/CNPJ do fornecedor/)).toHaveValue('11.222.333/0001-81');
    await u.click(screen.getByRole('button', { name: 'Continuar' }));
    expect(screen.getByText('Dados da nota')).toBeInTheDocument();

    // Etapa 2 exige data e valor
    await u.click(screen.getByRole('button', { name: 'Continuar' }));
    expect(screen.getByText('Informe a data de emissão.')).toBeInTheDocument();
    expect(screen.getByText('Informe o valor bruto.')).toBeInTheDocument();
  });

  it('marca dados manuais como não confirmados quando a fonte cadastral está indisponível', async () => {
    const u = userEvent.setup();
    simularApi({
      '/api/status': { resposta: STATUS },
      '/api/cnpj/11222333000181': {
        resposta: { cnpj: '11222333000181', situacao: 'FONTE_INDISPONIVEL', mensagem: 'A fonte de dados cadastrais não respondeu.' },
      },
    });
    abrir('/conferencia');
    await u.type(screen.getByLabelText(/CNPJ do fornecedor/), '11222333000181');
    await u.click(screen.getByRole('button', { name: 'Consultar dados cadastrais' }));
    expect(await screen.findByText(/A fonte de dados cadastrais não respondeu/)).toBeInTheDocument();
    await u.click(screen.getByLabelText('Simples Nacional'));
    expect(screen.getByText(/informado manualmente — não confirmado/)).toBeInTheDocument();
  });

  it('preenche o regime a partir da fonte cadastral e mostra a fonte e a data', async () => {
    const u = userEvent.setup();
    simularApi({
      '/api/status': { resposta: STATUS },
      '/api/cnpj/11222333000181': {
        resposta: {
          cnpj: '11222333000181',
          situacao: 'ENCONTRADO',
          consultadoEm: '2026-12-06T10:00:00Z',
          dados: {
            razaoSocial: 'EMPRESA FICTÍCIA LTDA',
            situacaoCadastral: 'ATIVA',
            opcaoSimples: true,
            opcaoMei: false,
            regimeApurado: 'SIMPLES_NACIONAL',
            fonte: { nome: 'BrasilAPI (dados abertos do CNPJ)', oficial: false },
          },
        },
      },
    });
    abrir('/conferencia');
    await u.type(screen.getByLabelText(/CNPJ do fornecedor/), '11222333000181');
    await u.click(screen.getByRole('button', { name: 'Consultar dados cadastrais' }));
    expect(await screen.findByText('EMPRESA FICTÍCIA LTDA')).toBeInTheDocument();
    expect(screen.getByText('conforme a fonte cadastral')).toBeInTheDocument();
    expect(screen.getByLabelText('Simples Nacional')).toBeChecked();
    expect(screen.getByText(/BrasilAPI \(dados abertos do CNPJ\)/)).toBeInTheDocument();
    expect(screen.getByLabelText(/Razão social/)).toHaveValue('EMPRESA FICTÍCIA LTDA');
  });

  it('não grava nada no navegador durante a conferência', async () => {
    const u = userEvent.setup();
    simularApi({ '/api/status': { resposta: STATUS } });
    abrir('/conferencia');
    await u.type(screen.getByLabelText(/CNPJ do fornecedor/), '11222333000181');
    await u.click(screen.getByRole('button', { name: 'Continuar' }));
    await u.type(screen.getByLabelText(/Data de emissão/), '10112026');
    await u.type(screen.getByLabelText(/Valor bruto/), '100000');
    expect(screen.getByLabelText(/Valor bruto/)).toHaveValue('1.000,00');
    expect(localStorage.length).toBe(0);
    expect(sessionStorage.length).toBe(0);
    expect(document.cookie).toBe('');
  });
});

const RESULTADO: ResultadoConferencia = {
  resumo: {
    totalVerificacoes: 3,
    porStatus: { CORRETO: 1, DIVERGENTE: 1, ATENCAO: 0, NAO_APLICAVEL: 0, INFORMACAO_INSUFICIENTE: 1, NAO_SUPORTADO_PELO_MOTOR: 0 },
    conclusao: '1 divergência encontrada.',
  },
  dataReferencia: '2026-11-10',
  dataReferenciaOrigem: 'data de emissão',
  regimeConsiderado: 'Regime regular',
  itens: [
    {
      grupo: 'ISS',
      informacao: 'Local de incidência do ISS',
      apresentadoNaNota: 'Vila Velha/ES',
      tratamentoEsperado: 'Cariacica/ES',
      status: 'DIVERGENTE',
      divergencia: 'Município diferente do local da prestação',
      explicacao: { regra: 'Obras: ISS no local da prestação', porQueSeAplica: 'Subitem 7.02', informacaoConfrontada: 'Município', tratamentoEsperado: 'Cariacica/ES' },
      fundamentacao: [{ norma: 'LC 116/2003', dispositivo: 'art. 3º, inciso III', link: 'https://www.planalto.gov.br/ccivil_03/leis/lcp/lcp116.htm' }],
      fonte: { nome: 'Catálogo de regras da ferramenta', oficial: false },
      vigencia: 'A partir de 01/08/2003',
      regraId: 'ISS-LOCAL-EXCECAO',
      statusValidacaoRegra: 'PENDENTE_VALIDACAO',
      informacoesFaltantes: [],
    },
    {
      grupo: 'ISS',
      informacao: 'Valor do ISS',
      status: 'CORRETO',
      fundamentacao: [],
      informacoesFaltantes: [],
    },
    {
      grupo: 'IRRF',
      informacao: 'IRRF',
      status: 'INFORMACAO_INSUFICIENTE',
      fundamentacao: [],
      informacoesFaltantes: ['Natureza do serviço'],
    },
  ],
  calculoReforma: {
    motor: 'Calculadora RTC oficial — Regime Regular v1.7.3',
    estado: 'CALCULADO',
    valores: { 'Base de cálculo': '950.00', CBS: '3.42', 'Alíquota CBS (%)': '0.90' },
    memoria: { cbs: 'Memória fictícia' },
  },
  informacoesFaltantes: ['Natureza do serviço para o IRRF'],
  avisos: [],
  processadoEm: '2026-12-06T10:00:00Z',
  avisoPrivacidade: 'Os dados desta conferência não foram armazenados.',
};

describe('resultado da conferência', () => {
  it('exibe a tabela com as colunas exigidas, status, fundamentação e cálculo', async () => {
    const u = userEvent.setup();
    render(<ResultadoView resultado={RESULTADO} aoNovaConferencia={() => {}} />);
    for (const col of ['Informação analisada', 'Na nota', 'Esperado', 'Resultado']) {
      expect(screen.getByRole('columnheader', { name: col })).toBeInTheDocument();
    }
    expect(screen.getAllByRole('columnheader')).toHaveLength(4);
    // a divergência aparece junto do resultado
    expect(screen.getByText('Município diferente do local da prestação')).toBeInTheDocument();
    // itens corretos ficam recolhidos
    const tabela0 = screen.getAllByRole('table')[0];
    expect(within(tabela0).queryByText('Valor do ISS')).not.toBeInTheDocument();
    await u.click(screen.getByRole('button', { name: /Mostrar itens corretos ou não aplicáveis \(1\)/ }));
    expect(within(tabela0).getByText('Valor do ISS')).toBeInTheDocument();
    expect(screen.getByText('1 divergência encontrada.')).toBeInTheDocument();
    const tabela = screen.getAllByRole('table')[0];
    expect(within(tabela).getAllByText('DIVERGENTE').length).toBeGreaterThan(0);
    expect(within(tabela).getByText('INFORMAÇÃO INSUFICIENTE')).toBeInTheDocument();
    expect(screen.getAllByText('Regra pendente de validação').length).toBeGreaterThan(0);
    // item divergente já vem com a explicação aberta
    expect(screen.getByText('Obras: ISS no local da prestação')).toBeInTheDocument();
    expect(screen.getAllByRole('link', { name: 'LC 116/2003' })[0]).toHaveAttribute('href', expect.stringContaining('planalto.gov.br'));
    expect(screen.getByText('Catálogo de regras da ferramenta')).toBeInTheDocument();
    // cálculo do motor com valores em reais
    expect(screen.getByText('R$ 3,42')).toBeInTheDocument();
    expect(screen.getByText('0,90')).toBeInTheDocument();
    // filtro pelos cartões de resumo
    await u.click(screen.getByRole('button', { name: /^1\s*CORRETO$/ }));
    await waitFor(() => expect(within(tabela).queryByText('Local de incidência do ISS')).not.toBeInTheDocument());
    expect(screen.getByText('Os dados desta conferência não foram armazenados.')).toBeInTheDocument();
  });
});

describe('legislação', () => {
  it('pesquisa e mostra o link oficial', async () => {
    const chamadas = simularApi({
      '/api/status': { resposta: STATUS },
      '/api/legislacao': {
        resposta: {
          versaoCatalogo: '1.0.0',
          atos: [
            {
              id: 'LC-214-2025',
              tipo: 'Lei Complementar',
              nome: 'Lei Complementar nº 214/2025',
              numero: '214',
              data: '2025-01-16',
              orgao: 'Presidência da República',
              assunto: 'IBS, CBS e IS',
              link: 'https://www.planalto.gov.br/ccivil_03/leis/lcp/lcp214.htm',
              vigenciaInicio: '2025-01-16',
              situacao: 'Em vigor',
              tributos: ['CBS', 'IBS', 'IS'],
            },
          ],
        },
      },
    });
    abrir('/legislacao');
    const link = await screen.findByRole('link', { name: 'Lei Complementar nº 214/2025' });
    expect(link).toHaveAttribute('href', 'https://www.planalto.gov.br/ccivil_03/leis/lcp/lcp214.htm');
    expect(link).toHaveAttribute('rel', expect.stringContaining('noopener'));
    expect(screen.getByRole('heading', { name: 'Legislação e pesquisa', level: 1 })).toBeInTheDocument();
    await userEvent.setup().type(screen.getByLabelText(/Palavra-chave/), '214{enter}');
    await waitFor(() => expect(chamadas.some((c) => c.url.includes('termo=214'))).toBe(true));
  });
});

describe('erros da API', () => {
  it('mostra mensagem clara quando o motor está indisponível', async () => {
    const u = userEvent.setup();
    simularApi({
      '/api/status': { resposta: STATUS },
      '/api/consulta/cclasstrib/200029': {
        status: 503,
        resposta: { erro: 'MOTOR_INDISPONIVEL', mensagem: 'A calculadora oficial não respondeu.' },
      },
    });
    abrir('/consulta');
    await u.click(screen.getByRole('tab', { name: 'CST / cClassTrib' }));
    await u.type(screen.getByLabelText('cClassTrib'), '200029');
    await u.click(screen.getByRole('button', { name: 'Consultar' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('A calculadora oficial não respondeu.');
  });
});

describe('pesquisa nos sites oficiais', () => {
  it('monta os links de busca no navegador, sem passar pelo servidor', async () => {
    const chamadas = simularApi({ '/api/status': { resposta: STATUS }, '/api/legislacao': { resposta: { versaoCatalogo: '1', atos: [] } } });
    abrir('/legislacao');
    const u = userEvent.setup();
    await u.type(screen.getByLabelText(/O que você procura/), 'retenção CSRF');
    const planalto = screen.getByRole('link', { name: /Planalto/ });
    expect(planalto).toHaveAttribute('href', expect.stringContaining('site%3Aplanalto.gov.br'));
    expect(planalto).toHaveAttribute('target', '_blank');
    expect(screen.getByRole('link', { name: /LexML/ })).toHaveAttribute('href', 'https://www.lexml.gov.br/busca/search?keyword=reten%C3%A7%C3%A3o%20CSRF');
    expect(chamadas.some((c) => c.url.includes('CSRF'))).toBe(false);
  });
});

describe('natureza do rendimento', () => {
  it('lista as naturezas com as retenções previstas', async () => {
    const u = userEvent.setup();
    simularApi({
      '/api/status': { resposta: STATUS },
      '/api/consulta/naturezas-rendimento': {
        resposta: {
          tipoInformacao: 'NORMATIVA',
          fontes: [],
          avisos: [],
          dados: {
            servicos: { '17.19': ['15015'] },
            naturezas: [
              {
                codigo: '15015',
                descricao: 'Rendimento de serviços de contabilidade',
                retencoes: [
                  { tributo: 'IRRF', aliquota: '1,5%' },
                  { tributo: 'CSLL', aliquota: '1%' },
                ],
              },
              { codigo: '15049', descricao: 'Natureza sem retenção', retencoes: [] },
            ],
          },
        },
      },
    });
    abrir('/consulta');
    await u.click(screen.getByRole('tab', { name: 'Natureza do rendimento' }));
    expect(await screen.findByText('Rendimento de serviços de contabilidade')).toBeInTheDocument();
    expect(screen.getByText('IRRF')).toBeInTheDocument();
    await u.type(screen.getByLabelText(/Filtrar por código/), 'contab');
    expect(screen.queryByText('Natureza sem retenção')).not.toBeInTheDocument();
  });
});

describe('importação do XML na conferência', () => {
  it('preenche o formulário e abre as etapas', async () => {
    const u = userEvent.setup();
    simularApi({ '/api/status': { resposta: STATUS }, '/api/consulta/ufs': { resposta: [{ codigo: 41, nome: 'Paraná', sigla: 'PR' }] } });
    abrir('/conferencia');
    const xml = `<NFSe xmlns="http://www.sped.fazenda.gov.br/nfse"><infNFSe><nNFSe>77</nNFSe><emit><CNPJ>11222333000181</CNPJ><xNome>FORNECEDOR FICTICIO LTDA</xNome></emit>
      <DPS><infDPS><dhEmi>2026-11-10T10:00:00-03:00</dhEmi><prest><CNPJ>11222333000181</CNPJ><regTrib><opSimpNac>3</opSimpNac></regTrib></prest>
      <serv><cServ><cTribNac>170101</cTribNac></cServ></serv><valores><vServPrest><vServ>2500.00</vServ></vServPrest></valores></infDPS></DPS></infNFSe></NFSe>`;
    await u.upload(screen.getByLabelText('Arquivo XML da NFS-e'), new File([xml], 'nota.xml', { type: 'text/xml' }));
    expect(await screen.findByText(/XML “nota.xml” importado/)).toBeInTheDocument();
    expect(screen.getByLabelText(/CNPJ do fornecedor/)).toHaveValue('11.222.333/0001-81');
    expect(screen.getByLabelText(/Valor bruto/)).toHaveValue('2.500,00');
    expect(screen.getByLabelText(/Código do serviço/)).toHaveValue('17.01');
    expect(screen.getByText('Dados da nota')).toBeInTheDocument();
  });

  it('avisa quando o XML não é do padrão nacional', async () => {
    const u = userEvent.setup();
    simularApi({ '/api/status': { resposta: STATUS } });
    abrir('/conferencia');
    await u.upload(screen.getByLabelText('Arquivo XML da NFS-e'), new File(['<CompNfse/>'], 'abrasf.xml', { type: 'text/xml' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/padrão nacional/);
  });
});
