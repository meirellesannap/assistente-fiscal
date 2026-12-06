// Máscaras, conversões e validações dos campos (CNPJ, CPF, valores e datas).
// Tudo roda no navegador e nada é armazenado.

/** Remove pontuação do CNPJ, preservando letras (CNPJ alfanumérico, a partir de julho/2026). */
export function limparCnpj(v: string): string {
  return v.toUpperCase().replace(/[^0-9A-Z]/g, '').slice(0, 14);
}

export function mascararCnpj(v: string): string {
  const c = limparCnpj(v);
  let r = c.slice(0, 2);
  if (c.length > 2) r += '.' + c.slice(2, 5);
  if (c.length > 5) r += '.' + c.slice(5, 8);
  if (c.length > 8) r += '/' + c.slice(8, 12);
  if (c.length > 12) r += '-' + c.slice(12, 14);
  return r;
}

/** Validação do CNPJ numérico e alfanumérico (valor de cada caractere = código ASCII − 48; módulo 11). */
export function cnpjValido(v: string): boolean {
  const c = limparCnpj(v);
  if (!/^[0-9A-Z]{12}[0-9]{2}$/.test(c)) return false;
  if (/^(\d)\1{13}$/.test(c)) return false;
  const dv = (base: string) => {
    let soma = 0;
    let peso = 2;
    for (let i = base.length - 1; i >= 0; i--) {
      soma += (base.charCodeAt(i) - 48) * peso;
      peso = peso === 9 ? 2 : peso + 1;
    }
    const resto = soma % 11;
    return resto < 2 ? 0 : 11 - resto;
  };
  const d1 = dv(c.slice(0, 12));
  const d2 = dv(c.slice(0, 12) + d1);
  return c.slice(12) === `${d1}${d2}`;
}

export function mascararCpf(v: string): string {
  const c = v.replace(/\D/g, '').slice(0, 11);
  let r = c.slice(0, 3);
  if (c.length > 3) r += '.' + c.slice(3, 6);
  if (c.length > 6) r += '.' + c.slice(6, 9);
  if (c.length > 9) r += '-' + c.slice(9, 11);
  return r;
}

export function cpfValido(v: string): boolean {
  const c = v.replace(/\D/g, '');
  if (c.length !== 11 || /^(\d)\1{10}$/.test(c)) return false;
  const dv = (n: number) => {
    let soma = 0;
    for (let i = 0; i < n; i++) soma += Number(c[i]) * (n + 1 - i);
    const r = (soma * 10) % 11;
    return r === 10 ? 0 : r;
  };
  return dv(9) === Number(c[9]) && dv(10) === Number(c[10]);
}

/** Máscara monetária brasileira: digita-se apenas números; os dois últimos são centavos. */
export function mascararValor(v: string): string {
  const d = v.replace(/\D/g, '').replace(/^0+(?=\d)/, '').slice(0, 15);
  if (!d) return '';
  const p = d.padStart(3, '0');
  const inteiro = p.slice(0, -2).replace(/\B(?=(\d{3})+(?!\d))/g, '.');
  return `${inteiro},${p.slice(-2)}`;
}

/** Converte "1.234,56" em 1234.56. Vazio vira undefined. */
export function valorParaNumero(v: string): number | undefined {
  if (!v || !v.trim()) return undefined;
  const n = Number(v.replace(/\./g, '').replace(',', '.'));
  return Number.isFinite(n) ? n : undefined;
}

/** Percentual com até 4 casas decimais, aceitando vírgula: "2,5" → "2,5". */
export function mascararPercentual(v: string): string {
  let s = v.replace(/[^\d,]/g, '');
  const i = s.indexOf(',');
  if (i >= 0) s = s.slice(0, i + 1) + s.slice(i + 1).replace(/,/g, '').slice(0, 4);
  return s.slice(0, 9);
}

export function percentualParaNumero(v: string): number | undefined {
  if (!v || !v.trim()) return undefined;
  const n = Number(v.replace(',', '.'));
  return Number.isFinite(n) ? n : undefined;
}

export function mascararData(v: string): string {
  const d = v.replace(/\D/g, '').slice(0, 8);
  let r = d.slice(0, 2);
  if (d.length > 2) r += '/' + d.slice(2, 4);
  if (d.length > 4) r += '/' + d.slice(4, 8);
  return r;
}

/** "31/12/2026" → "2026-12-31" (somente se a data existir no calendário). */
export function dataParaIso(v: string): string | undefined {
  const m = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(v);
  if (!m) return undefined;
  const [, dd, mm, aaaa] = m;
  const d = new Date(Date.UTC(Number(aaaa), Number(mm) - 1, Number(dd)));
  if (d.getUTCFullYear() !== Number(aaaa) || d.getUTCMonth() !== Number(mm) - 1 || d.getUTCDate() !== Number(dd)) {
    return undefined;
  }
  return `${aaaa}-${mm}-${dd}`;
}

export function isoParaData(iso?: string | null): string {
  if (!iso) return '';
  const m = /^(\d{4})-(\d{2})-(\d{2})/.exec(iso);
  return m ? `${m[3]}/${m[2]}/${m[1]}` : iso;
}

export function hojeIso(): string {
  const d = new Date();
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

export function dataHora(iso?: string | null): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' });
}

/** Código de serviço da LC 116 no formato "4.03" ou "17.05". */
export function mascararCodigoServico(v: string): string {
  const s = v.replace(/[^\d.]/g, '');
  if (s.includes('.')) {
    const [a, b] = s.split('.');
    return `${a.slice(0, 2)}.${(b ?? '').slice(0, 2)}`;
  }
  return s.slice(0, 2);
}

export function codigoServicoValido(v: string): boolean {
  return /^\d{1,2}\.\d{2}$/.test(v);
}

/** NBS: 9 dígitos, exibida como 1.2301.21.00 */
export function mascararNbs(v: string): string {
  const d = v.replace(/\D/g, '').slice(0, 9);
  let r = d.slice(0, 1);
  if (d.length > 1) r += '.' + d.slice(1, 5);
  if (d.length > 5) r += '.' + d.slice(5, 7);
  if (d.length > 7) r += '.' + d.slice(7, 9);
  return r;
}

export function soDigitos(v: string, max: number): string {
  return v.replace(/\D/g, '').slice(0, max);
}

export function moeda(n?: number | string | null): string {
  if (n === undefined || n === null || n === '') return '—';
  const v = typeof n === 'string' ? Number(n) : n;
  return Number.isFinite(v) ? v.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' }) : String(n);
}
