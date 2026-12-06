import type { DadosCadastrais } from '../api';
import { isoParaData, moeda } from '../util/mascaras';

const simNao = (b?: boolean | null) => (b === true ? 'Sim' : b === false ? 'Não' : 'Não informado pela fonte');

function maiusculaInicial(v: string) {
  return v.toLowerCase().replace(/(^|\s)\p{L}/gu, (l) => l.toUpperCase());
}

/** Regime em linguagem simples, a partir apenas do que a fonte informa (nada é presumido). */
export function resumoRegime(d: DadosCadastrais): string {
  if (d.opcaoMei === true) return 'MEI (Simples Nacional)';
  if (d.opcaoSimples === true) return 'Simples Nacional';
  if (d.opcaoSimples === false) {
    const ultimo = d.regimesTributarios?.[0];
    return ultimo
      ? `Não optante pelo Simples — último regime declarado: ${maiusculaInicial(ultimo.formaTributacao)}${ultimo.ano ? ` (${ultimo.ano})` : ''}`
      : 'Não optante pelo Simples (Lucro Real, Presumido ou Arbitrado — a fonte não informa qual)';
  }
  return 'Não informado pela fonte';
}

function cep(v?: string) {
  const d = (v ?? '').replace(/\D/g, '');
  return d.length === 8 ? `${d.slice(0, 5)}-${d.slice(5)}` : v;
}

/** Situação cadastral completa do fornecedor, como devolvida pela fonte de dados abertos do CNPJ. */
export default function FichaCadastral({ d }: { d: DadosCadastrais }) {
  const regimes = d.regimesTributarios ?? [];
  const socios = d.socios ?? [];
  const endereco = [d.endereco, [d.municipio, d.uf].filter(Boolean).join('/'), d.cep && `CEP ${cep(d.cep)}`]
    .filter(Boolean)
    .join(' — ');
  return (
    <>
      <h4 className="ficha-secao">Identificação</h4>
      <dl className="lista-dados">
        <dt>Razão social</dt>
        <dd>{d.razaoSocial ?? '—'}</dd>
        {d.nomeFantasia && (
          <>
            <dt>Nome fantasia</dt>
            <dd>{d.nomeFantasia}</dd>
          </>
        )}
        {d.matrizFilial && (
          <>
            <dt>Estabelecimento</dt>
            <dd>{maiusculaInicial(d.matrizFilial)}</dd>
          </>
        )}
        <dt>Situação cadastral</dt>
        <dd>
          {d.situacaoCadastral ?? '—'}
          {d.dataSituacaoCadastral && ` desde ${isoParaData(d.dataSituacaoCadastral)}`}
          {d.motivoSituacaoCadastral && ` — motivo: ${d.motivoSituacaoCadastral}`}
        </dd>
        {d.situacaoEspecial && (
          <>
            <dt>Situação especial</dt>
            <dd>
              {d.situacaoEspecial}
              {d.dataSituacaoEspecial && ` desde ${isoParaData(d.dataSituacaoEspecial)}`}
            </dd>
          </>
        )}
        {d.dataInicioAtividade && (
          <>
            <dt>Início das atividades</dt>
            <dd>{isoParaData(d.dataInicioAtividade)}</dd>
          </>
        )}
        <dt>Natureza jurídica</dt>
        <dd>{d.naturezaJuridica ?? '—'}</dd>
        {d.porte && (
          <>
            <dt>Porte</dt>
            <dd>{d.porte}</dd>
          </>
        )}
        {d.capitalSocial != null && (
          <>
            <dt>Capital social</dt>
            <dd>{moeda(d.capitalSocial)}</dd>
          </>
        )}
        <dt>Endereço</dt>
        <dd>{endereco || '—'}</dd>
      </dl>

      <h4 className="ficha-secao">Regime tributário</h4>
      <dl className="lista-dados">
        <dt>Regime</dt>
        <dd>
          <strong>{resumoRegime(d)}</strong>
        </dd>
        <dt>Optante pelo Simples</dt>
        <dd>
          {simNao(d.opcaoSimples)}
          {d.opcaoSimples && d.dataOpcaoSimples && ` (desde ${isoParaData(d.dataOpcaoSimples)})`}
          {d.dataExclusaoSimples && ` — excluída em ${isoParaData(d.dataExclusaoSimples)}`}
        </dd>
        <dt>MEI</dt>
        <dd>
          {simNao(d.opcaoMei)}
          {d.opcaoMei && d.dataOpcaoMei && ` (desde ${isoParaData(d.dataOpcaoMei)})`}
          {d.dataExclusaoMei && ` — desenquadrada em ${isoParaData(d.dataExclusaoMei)}`}
        </dd>
        {regimes.length > 0 && (
          <>
            <dt>Declarado à Receita</dt>
            <dd>
              {regimes.slice(0, 5).map((r, i) => (
                <span key={i}>
                  {i > 0 && '; '}
                  {r.ano ?? 's/ano'}: {maiusculaInicial(r.formaTributacao)}
                </span>
              ))}
              {regimes.length > 5 && ` e mais ${regimes.length - 5} anos`}
            </dd>
          </>
        )}
      </dl>
      {regimes.length > 0 && (
        <p className="ficha-nota">
          Lucro Real, Presumido ou Arbitrado é o que a própria empresa declarou na escrituração fiscal (ECF) de cada
          ano. A Receita publica esse dado só no ano seguinte, então o regime do ano atual pode ser diferente.
        </p>
      )}

      <h4 className="ficha-secao">Atividades</h4>
      <dl className="lista-dados">
        <dt>CNAE principal</dt>
        <dd>{d.cnaePrincipal ? `${d.cnaePrincipal.codigo} — ${d.cnaePrincipal.descricao ?? ''}` : '—'}</dd>
      </dl>
      {d.cnaesSecundarios && d.cnaesSecundarios.length > 0 && (
        <details>
          <summary>CNAEs secundários ({d.cnaesSecundarios.length})</summary>
          <ul>
            {d.cnaesSecundarios.map((c) => (
              <li key={c.codigo}>
                {c.codigo} — {c.descricao ?? ''}
              </li>
            ))}
          </ul>
        </details>
      )}
      {socios.length > 0 && (
        <details>
          <summary>Quadro de sócios e administradores ({socios.length})</summary>
          <ul>
            {socios.map((s, i) => (
              <li key={i}>
                {s.nome}
                {s.qualificacao && ` — ${s.qualificacao}`}
                {s.dataEntrada && ` (desde ${isoParaData(s.dataEntrada)})`}
              </li>
            ))}
          </ul>
        </details>
      )}
    </>
  );
}
