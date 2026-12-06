import { useEffect, useState } from 'react';
import { obter } from '../api';
import { Cabecalho, Carregando, ErroRequisicao } from '../componentes/Comuns';

interface Status {
  aplicacao: { nome: string; versao: string };
  motorRegimeRegular: { nome: string; disponivel: boolean; versao?: Record<string, string> };
  motorSimplesNacional: { nome: string; disponivel: boolean; versao?: Record<string, string> };
  baseOficial?: { versao: string; data: string; descricao?: string };
  catalogoRegras: string;
  catalogoLegislacao: string;
  consultaCnpj: string;
  acessoProtegido: boolean;
}

const PROVEDORES: Record<string, string> = {
  brasilapi: 'BrasilAPI (redistribui os dados abertos do CNPJ publicados pela Receita Federal)',
  minhareceita: 'Minha Receita (instalação própria ou pública, a partir dos dados abertos do CNPJ)',
  desabilitado: 'Desabilitada — dados do fornecedor informados manualmente',
};

export default function Sobre() {
  const [s, setS] = useState<Status | null>(null);
  const [erro, setErro] = useState<unknown>(null);
  useEffect(() => {
    obter<Status>('/api/status').then(setS).catch(setErro);
  }, []);

  return (
    <>
      <Cabecalho titulo="Sobre a ferramenta">
        Ferramenta independente de consulta e conferência tributária de notas fiscais de serviço, com cálculo de CBS e
        IBS pelas calculadoras oficiais da Receita Federal.
      </Cabecalho>

      <section className="bloco">
        <h2>Como funciona</h2>
        <ol>
          <li>Você informa os dados da nota no navegador.</li>
          <li>O servidor da ferramenta aplica as regras de conferência (ISS, IRRF, PIS/COFINS/CSLL, INSS).</li>
          <li>
            Para CBS e IBS, o servidor consulta as calculadoras oficiais da Receita Federal (Regime Regular e Simples
            Nacional), executadas na infraestrutura da própria empresa.
          </li>
          <li>O resultado é devolvido ao navegador e os dados são descartados.</li>
        </ol>
        <p>
          A ferramenta não se integra a sistemas internos, ERPs, sistemas financeiros ou emissores de documentos, e não
          usa serviços de inteligência artificial. Todas as conclusões são determinísticas e indicam a regra, a
          fundamentação e a fonte.
        </p>
      </section>

      <section className="bloco">
        <h2>Versões e fontes de dados</h2>
        <ErroRequisicao erro={erro} />
        {!s && !erro && <Carregando />}
        {s && (
          <dl className="lista-dados">
            <dt>Aplicação</dt>
            <dd>
              {s.aplicacao.nome} {s.aplicacao.versao}
            </dd>
            <dt>Calculadora RTC — Regime Regular</dt>
            <dd>
              {s.motorRegimeRegular.disponivel
                ? `versão ${s.motorRegimeRegular.versao?.versaoApp ?? '—'} · base ${s.motorRegimeRegular.versao?.versaoDb ?? '—'} (${s.motorRegimeRegular.versao?.dataVersaoDb ?? ''})`
                : 'indisponível no momento'}
            </dd>
            <dt>Calculadora RTC — Simples Nacional</dt>
            <dd>
              {s.motorSimplesNacional.disponivel
                ? `versão ${s.motorSimplesNacional.versao?.versaoApp ?? '—'} · base ${s.motorSimplesNacional.versao?.versaoDb ?? '—'}`
                : 'indisponível no momento'}
            </dd>
            {s.baseOficial && (
              <>
                <dt>Base de dados oficial</dt>
                <dd>
                  {s.baseOficial.versao} — {s.baseOficial.descricao}
                </dd>
              </>
            )}
            <dt>Catálogo de regras</dt>
            <dd>versão {s.catalogoRegras}</dd>
            <dt>Catálogo de legislação</dt>
            <dd>versão {s.catalogoLegislacao}</dd>
            <dt>Consulta de CNPJ</dt>
            <dd>{PROVEDORES[s.consultaCnpj] ?? s.consultaCnpj}</dd>
            <dt>Controle de acesso</dt>
            <dd>{s.acessoProtegido ? 'Ativo (usuário e senha definidos pela empresa)' : 'Não configurado'}</dd>
          </dl>
        )}
        <p className="texto-suave" style={{ marginTop: '0.8rem' }}>
          As calculadoras oficiais são distribuídas pela Receita Federal do Brasil sob a licença MIT (repositórios
          ReceitaFederal/calculadora-rtc-regime-regular e ReceitaFederal/calculadora-rtc-simples-nacional). Os avisos de
          licença são preservados junto ao código dos motores.
        </p>
      </section>

      <section className="bloco" id="privacidade">
        <h2>Política de privacidade</h2>
        <ul>
          <li>
            <strong>Sem armazenamento de dados fiscais:</strong> os dados digitados (fornecedor, valores, retenções,
            descrições) são processados apenas durante a conferência ou consulta. Não há histórico, consultas salvas,
            anotações ou arquivos gravados, nem no servidor nem no navegador.
          </li>
          <li>
            <strong>Sem registro em logs:</strong> o servidor não registra o conteúdo das notas. Em caso de erro, registra
            apenas o tipo do erro, sem dados da requisição.
          </li>
          <li>
            <strong>Sem inteligência artificial:</strong> nenhum dado é enviado a serviços de IA.
          </li>
          <li>
            <strong>Calculadoras oficiais locais:</strong> os dados necessários ao cálculo de CBS/IBS são enviados apenas
            às calculadoras oficiais executadas na infraestrutura da empresa.
          </li>
          <li>
            <strong>Consulta de CNPJ:</strong> quando a consulta cadastral está ativada, somente o número do CNPJ do
            fornecedor é enviado ao serviço configurado (veja “Consulta de CNPJ” acima). Esse serviço é de terceiros e
            possui política própria; a empresa pode desativá-lo ou usar uma instalação própria.
          </li>
          <li>
            <strong>Hospedagem:</strong> o tratamento dos dados durante o processamento também depende da infraestrutura
            em que a ferramenta for instalada (servidor, rede, provedor de nuvem). Essas condições devem ser avaliadas
            pela empresa no momento da implantação.
          </li>
          <li>
            <strong>Dados técnicos:</strong> são mantidos apenas dados técnicos — versões, estado das fontes monitoradas,
            alterações detectadas na legislação e histórico de validação das regras.
          </li>
        </ul>
      </section>

      <section className="bloco" id="aviso-de-uso">
        <h2>Aviso de uso</h2>
        <p>
          Esta ferramenta é um apoio à análise fiscal. Os resultados dependem das informações fornecidas, das regras
          cadastradas e das bases oficiais disponíveis na data da consulta. Regras indicadas como “pendente de validação”
          ainda não foram revisadas por especialista tributário.
        </p>
        <p>
          A ferramenta não substitui a análise de profissional habilitado, a legislação do município de incidência do ISS
          nem as orientações formais da Receita Federal e das administrações tributárias. Confirme a fundamentação antes
          de tomar decisões.
        </p>
      </section>
    </>
  );
}
