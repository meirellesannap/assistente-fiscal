import type { DadosCadastrais } from '../api';
import { isoParaData } from '../util/mascaras';

function maiusculaInicial(v: string) {
  return v.toLowerCase().replace(/(^|\s)\p{L}/gu, (l) => l.toUpperCase());
}

const NOMES_REGIME = { MEI: 'MEI (Simples Nacional)', SIMPLES_NACIONAL: 'Simples Nacional', REGIME_REGULAR: 'Regime regular' };

/** Regime em linguagem simples, como apurado pelo servidor a partir da fonte cadastral (nada é presumido). */
export function resumoRegime(d: DadosCadastrais): string {
  if (!d.regimeApurado) return 'Não foi possível identificar pela fonte — informe abaixo';
  const ultimo = d.regimesTributarios?.[0];
  const detalhe =
    d.regimeApurado === 'REGIME_REGULAR' && ultimo ? ` — ${maiusculaInicial(ultimo.formaTributacao)}${ultimo.ano ? ` (${ultimo.ano})` : ''}` : '';
  return NOMES_REGIME[d.regimeApurado] + detalhe;
}

/** Dados cadastrais do fornecedor necessários à conferência. */
export default function FichaCadastral({ d }: { d: DadosCadastrais }) {
  const regimes = d.regimesTributarios ?? [];
  return (
    <>
      <dl className="lista-dados">
        <dt>Razão social</dt>
        <dd>{d.razaoSocial ?? '—'}</dd>
        {d.nomeFantasia && (
          <>
            <dt>Nome fantasia</dt>
            <dd>{d.nomeFantasia}</dd>
          </>
        )}
        <dt>Situação cadastral</dt>
        <dd>
          {d.situacaoCadastral ?? '—'}
          {d.dataSituacaoCadastral && ` desde ${isoParaData(d.dataSituacaoCadastral)}`}
          {d.motivoSituacaoCadastral && ` — motivo: ${d.motivoSituacaoCadastral}`}
          {d.situacaoEspecial && ` — situação especial: ${d.situacaoEspecial}`}
        </dd>
        <dt>Município/UF</dt>
        <dd>{[d.municipio, d.uf].filter(Boolean).join('/') || '—'}</dd>
        <dt>Natureza jurídica</dt>
        <dd>{d.naturezaJuridica ?? '—'}</dd>
        <dt>Regime tributário</dt>
        <dd>
          <strong>{resumoRegime(d)}</strong>
          {d.opcaoSimples && d.dataOpcaoSimples && ` — optante desde ${isoParaData(d.dataOpcaoSimples)}`}
          {d.dataExclusaoSimples && ` — excluída do Simples em ${isoParaData(d.dataExclusaoSimples)}`}
          {d.dataExclusaoMei && ` — desenquadrada do MEI em ${isoParaData(d.dataExclusaoMei)}`}
          {regimes.length > 1 && (
            <div className="ficha-nota">
              Declarado à Receita:{' '}
              {regimes
                .slice(0, 3)
                .map((r) => `${r.ano ?? 's/ano'}: ${maiusculaInicial(r.formaTributacao)}`)
                .join('; ')}
              . A Receita publica esse dado só no ano seguinte.
            </div>
          )}
        </dd>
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
    </>
  );
}
