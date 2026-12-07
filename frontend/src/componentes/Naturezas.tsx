import { useEffect, useState } from 'react';
import { obter, type RespostaConsulta } from '../api';

export interface RetencaoPrevista {
  tributo: string;
  aliquota: string;
}

export interface NaturezaRendimento {
  codigo: string;
  descricao: string;
  observacao?: string;
  retencoes: RetencaoPrevista[];
}

interface DadosNaturezas {
  naturezas: NaturezaRendimento[];
  servicos: Record<string, string[]>;
}

/** Tabela 01 da EFD-Reinf (grupo 15) e sugestões por subitem. Carregada uma vez e mantida só em memória. */
let cache: Promise<RespostaConsulta<DadosNaturezas>> | null = null;

export function useNaturezas(): RespostaConsulta<DadosNaturezas> | null {
  const [r, setR] = useState<RespostaConsulta<DadosNaturezas> | null>(null);
  useEffect(() => {
    if (!cache) cache = obter<RespostaConsulta<DadosNaturezas>>('/api/consulta/naturezas-rendimento').catch((e) => ((cache = null), Promise.reject(e)));
    cache.then(setR).catch(() => setR(null));
  }, []);
  return r;
}

/** Retenções em uma linha: "IRRF 1,5% · CSLL 1% · COFINS 3% · PIS/Pasep 0,65%". */
export function textoRetencoes(n: NaturezaRendimento): string {
  if (n.retencoes.length === 0) return 'Sem retenção na fonte prevista na tabela';
  return n.retencoes.map((r) => `${r.tributo} ${r.aliquota}`).join(' · ');
}

export function ChipsRetencoes({ natureza }: { natureza: NaturezaRendimento }) {
  if (natureza.retencoes.length === 0) return <span className="texto-suave">Sem retenção na fonte prevista na tabela</span>;
  return (
    <span className="chips">
      {natureza.retencoes.map((r) => (
        <span key={r.tributo} className="chip">
          <b>{r.tributo}</b> {r.aliquota}
        </span>
      ))}
    </span>
  );
}
