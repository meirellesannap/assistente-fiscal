import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import FichaCadastral, { resumoRegime } from './FichaCadastral';

describe('ficha cadastral', () => {
  it('resume o regime apurado pelo servidor', () => {
    expect(resumoRegime({ regimeApurado: 'MEI' })).toBe('MEI (Simples Nacional)');
    expect(resumoRegime({ regimeApurado: 'SIMPLES_NACIONAL' })).toBe('Simples Nacional');
    expect(
      resumoRegime({ regimeApurado: 'REGIME_REGULAR', regimesTributarios: [{ ano: 2024, formaTributacao: 'LUCRO REAL' }] }),
    ).toBe('Regime regular — Lucro Real (2024)');
    expect(resumoRegime({})).toMatch(/informe abaixo/);
  });

  it('mostra só o necessário, sem endereço nem sócios (dados fictícios)', () => {
    render(
      <FichaCadastral
        d={{
          razaoSocial: 'EMPRESA FICTÍCIA LTDA',
          situacaoCadastral: 'ATIVA',
          municipio: 'VITORIA',
          uf: 'ES',
          regimeApurado: 'REGIME_REGULAR',
          regimesTributarios: [
            { ano: 2024, formaTributacao: 'LUCRO REAL' },
            { ano: 2023, formaTributacao: 'LUCRO PRESUMIDO' },
          ],
        }}
      />,
    );
    expect(screen.getByText('Regime regular — Lucro Real (2024)')).toBeInTheDocument();
    expect(screen.getByText(/2023: Lucro Presumido/)).toBeInTheDocument();
    expect(screen.queryByText(/Endereço|sócios/i)).toBeNull();
  });
});
