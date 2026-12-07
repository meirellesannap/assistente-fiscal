import { Link } from 'react-router-dom';

const CARTOES = [
  {
    caminho: '/conferencia',
    titulo: 'Conferência fiscal',
    texto: 'Confira uma nota fiscal de serviço: ISS, IRRF, PIS/COFINS/CSLL, INSS e CBS/IBS pelo motor oficial.',
  },
  {
    caminho: '/consulta',
    titulo: 'Consulta tributária',
    texto: 'Pesquise CNPJ, código de serviço, natureza do rendimento e as retenções previstas em lei.',
  },
  {
    caminho: '/reforma',
    titulo: 'Reforma Tributária',
    texto: 'Cronograma de transição (2026–2033) e simulação de CBS/IBS na calculadora oficial.',
  },
  {
    caminho: '/legislacao',
    titulo: 'Legislação e pesquisa',
    texto: 'Pesquise direto nos sites oficiais ou nas normas que a ferramenta usa.',
  },
];

export default function Inicio() {
  return (
    <>
      <section className="heroi">
        <div className="faixa" />
        <h1>ASSISTENTE FISCAL INTELIGENTE</h1>
        <p>Central de consulta, interpretação e conferência tributária</p>
      </section>
      <div className="cartoes-inicio">
        {CARTOES.map((c, i) => (
          <Link key={c.caminho} to={c.caminho} className="cartao-inicio">
            <h3>
              <span className="etapa-num">{i + 1}</span>
              {c.titulo}
            </h3>
            <p>{c.texto}</p>
          </Link>
        ))}
      </div>
      <div className="mensagem info" style={{ marginTop: '1.5rem' }}>
        Os cálculos de CBS e IBS são feitos pelas calculadoras oficiais da Receita Federal, executadas na própria
        infraestrutura da empresa. Os dados digitados são usados apenas durante a conferência e descartados em seguida.
        O resultado é um apoio à análise e não substitui a avaliação de um profissional da área tributária.
      </div>
    </>
  );
}
