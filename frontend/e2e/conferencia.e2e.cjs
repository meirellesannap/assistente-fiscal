// Teste ponta a ponta no navegador real: página → backend → motores oficiais.
// Uso: node e2e/conferencia.e2e.cjs [url] [pasta-capturas]   (com backend e motores em execução)
// Dados 100% fictícios.
const { chromium } = require('playwright');
const assert = require('node:assert');

const URL = process.argv[2] || 'http://localhost:8090';
const CAPTURAS = process.argv[3];

(async () => {
  const navegador = await chromium.launch();
  const erros = [];
  const pagina = await navegador.newPage({ viewport: { width: 1360, height: 900 } });
  pagina.on('console', (m) => m.type() === 'error' && erros.push(m.text()));
  pagina.on('pageerror', (e) => erros.push(String(e)));

  await pagina.goto(URL + '/');
  await pagina.getByRole('heading', { name: 'ASSISTENTE FISCAL INTELIGENTE' }).waitFor();
  await pagina.getByText('Motores oficiais disponíveis').waitFor({ timeout: 15000 });
  if (CAPTURAS) await pagina.screenshot({ path: `${CAPTURAS}/01-inicio.png` });

  await pagina.getByRole('link', { name: /Conferência fiscal/ }).first().click();
  await pagina.getByLabel(/CNPJ do fornecedor/).fill('11222333000181');
  await pagina.getByLabel('Regime regular (Lucro Real/Presumido)').check();
  await pagina.getByRole('button', { name: 'Continuar' }).click();

  await pagina.getByLabel(/Data de emissão/).fill('10112026');
  await pagina.getByLabel('UF — Município do prestador').selectOption('ES');
  await pagina.locator('#prestador-mun').selectOption({ label: 'Vitória' });
  await pagina.getByLabel('UF — Município da prestação').selectOption('ES');
  await pagina.locator('#prestacao-mun').selectOption({ label: 'Vitória' });
  await pagina.getByLabel(/Código do serviço/).fill('4.03');
  await pagina.getByText(/Hospitais, clínicas/).first().waitFor();
  await pagina.getByLabel(/Valor bruto/).fill('100000');
  await pagina.getByLabel(/Base de cálculo do ISS/).fill('100000');
  await pagina.getByLabel(/Alíquota do ISS na nota/).fill('5');
  await pagina.getByLabel(/Valor do ISS/).fill('5000');
  await pagina.locator('input[name="issRetido"]').nth(1).check(); // ISS retido: Não
  await pagina.getByLabel(/^IRRF/).fill('1500');
  await pagina.getByLabel(/PIS retido/).fill('650');
  await pagina.getByLabel(/COFINS retida/).fill('3000');
  await pagina.getByLabel(/CSLL retida/).fill('1000');
  await pagina.getByRole('button', { name: 'Continuar' }).click();

  await pagina.locator('#naturezaIrrf').selectOption('PROFISSIONAL');
  await pagina.locator('input[name="sujeitoCsrf"]').first().check();
  await pagina.getByRole('button', { name: 'Continuar' }).click();

  await pagina.getByLabel('NBS', { exact: true }).fill('123012100');
  await pagina.getByRole('button', { name: /CST 200 \/ 200029/ }).click();
  await pagina.getByLabel('CBS (R$)').fill('342');
  await pagina.getByLabel('IBS estadual (R$)').fill('38');
  if (CAPTURAS) await pagina.screenshot({ path: `${CAPTURAS}/02-formulario.png`, fullPage: true });

  await pagina.getByRole('button', { name: 'Conferir nota' }).click();
  await pagina.getByRole('heading', { name: 'Resultado da conferência' }).waitFor({ timeout: 30000 });
  await pagina.getByRole('heading', { name: 'Cálculo de CBS/IBS pelo motor oficial' }).waitFor();
  const texto = await pagina.locator('main').innerText();
  assert.match(texto, /CALCULADO/);
  assert.match(texto, /R\$\s?3,42/);
  assert.match(texto, /R\$\s?950,00/);
  assert.doesNotMatch(texto, /DIVERGENTE\s+Diferença/);
  if (CAPTURAS) {
    await pagina.getByRole('heading', { name: 'Resultado da conferência' }).scrollIntoViewIfNeeded();
    await pagina.screenshot({ path: `${CAPTURAS}/03-resultado.png`, fullPage: true });
  }

  // Nada foi gravado no navegador
  const armazenamento = await pagina.evaluate(() => localStorage.length + sessionStorage.length + document.cookie.length);
  assert.strictEqual(armazenamento, 0, 'nada deve ser gravado no navegador');

  // Demais páginas carregam sem erro
  for (const [rota, titulo] of [
    ['/consulta', 'Consulta tributária'],
    ['/reforma', 'Reforma Tributária do Consumo'],
    ['/legislacao', 'Legislação e fundamentos'],
    ['/atualizacoes', 'Atualizações tributárias'],
    ['/sobre', 'Sobre a ferramenta'],
  ]) {
    await pagina.goto(URL + rota);
    await pagina.getByRole('heading', { name: titulo, level: 1 }).waitFor();
  }
  await pagina.goto(URL + '/reforma');
  await pagina.getByText('Ano de teste').waitFor();
  if (CAPTURAS) await pagina.screenshot({ path: `${CAPTURAS}/04-reforma.png` });

  // Celular
  const movel = await navegador.newPage({ viewport: { width: 390, height: 844 } });
  movel.on('pageerror', (e) => erros.push(String(e)));
  await movel.goto(URL + '/conferencia');
  await movel.getByRole('button', { name: 'Menu' }).click();
  await movel.getByRole('link', { name: /Sobre a ferramenta/ }).waitFor();
  if (CAPTURAS) await movel.screenshot({ path: `${CAPTURAS}/05-celular-menu.png` });

  await navegador.close();
  const relevantes = erros.filter((e) => !/Failed to load resource/.test(e));
  assert.deepStrictEqual(relevantes, [], 'erros no console (inclui violações de CSP): ' + relevantes.join('\n'));
  console.log('E2E OK');
})().catch((e) => {
  console.error(e);
  process.exit(1);
});
