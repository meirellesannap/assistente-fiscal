import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import FichaCadastral, { resumoRegime } from './FichaCadastral';

describe('ficha cadastral', () => {
  it('resume o regime só com o que a fonte informa', () => {
    expect(resumoRegime({ opcaoMei: true, opcaoSimples: true })).toBe('MEI (Simples Nacional)');
    expect(resumoRegime({ opcaoSimples: true })).toBe('Simples Nacional');
    expect(resumoRegime({ opcaoSimples: false, regimesTributarios: [{ ano: 2024, formaTributacao: 'LUCRO PRESUMIDO' }] })).toBe(
      'Não optante pelo Simples — último regime declarado: Lucro Presumido (2024)',
    );
    expect(resumoRegime({ opcaoSimples: false })).toMatch(/a fonte não informa qual/);
    expect(resumoRegime({})).toBe('Não informado pela fonte');
  });

  it('mostra identificação, regime declarado por ano, endereço e sócios (dados fictícios)', () => {
    render(
      <FichaCadastral
        d={{
          razaoSocial: 'EMPRESA FICTÍCIA LTDA',
          situacaoCadastral: 'ATIVA',
          dataInicioAtividade: '2005-11-03',
          capitalSocial: 150000,
          endereco: 'RUA DAS FLORES, 100',
          municipio: 'VITORIA',
          uf: 'ES',
          cep: '29000000',
          opcaoSimples: false,
          dataExclusaoSimples: '2019-12-31',
          regimesTributarios: [
            { ano: 2024, formaTributacao: 'LUCRO REAL' },
            { ano: 2023, formaTributacao: 'LUCRO PRESUMIDO' },
          ],
          socios: [{ nome: 'FULANO FICTÍCIO', qualificacao: 'Sócio-Administrador' }],
        }}
      />,
    );
    expect(screen.getByText(/último regime declarado: Lucro Real \(2024\)/)).toBeInTheDocument();
    expect(screen.getByText(/2023: Lucro Presumido/)).toBeInTheDocument();
    expect(screen.getByText(/excluída em 31\/12\/2019/)).toBeInTheDocument();
    expect(screen.getByText(/CEP 29000-000/)).toBeInTheDocument();
    expect(screen.getByText(/03\/11\/2005/)).toBeInTheDocument();
    expect(screen.getByText(/FULANO FICTÍCIO — Sócio-Administrador/)).toBeInTheDocument();
    expect(screen.getByText(/publica esse dado só no ano seguinte/)).toBeInTheDocument();
  });
});
