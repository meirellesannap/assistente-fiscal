import { useEffect, useState } from 'react';
import { NavLink, Route, Routes, useLocation } from 'react-router-dom';
import { obter } from './api';
import Inicio from './paginas/Inicio';
import Conferencia from './paginas/conferencia/Conferencia';
import Consulta from './paginas/Consulta';
import Reforma from './paginas/Reforma';
import Legislacao from './paginas/Legislacao';
import Atualizacoes from './paginas/Atualizacoes';
import Sobre from './paginas/Sobre';

export const MENU = [
  { caminho: '/conferencia', rotulo: 'Conferência fiscal' },
  { caminho: '/consulta', rotulo: 'Consulta tributária' },
  { caminho: '/reforma', rotulo: 'Reforma Tributária' },
  { caminho: '/legislacao', rotulo: 'Legislação e pesquisa' },
];

export const MENU_SECUNDARIO = [
  { caminho: '/atualizacoes', rotulo: 'Atualizações' },
  { caminho: '/sobre', rotulo: 'Sobre' },
];

interface StatusResumo {
  motorRegimeRegular?: { disponivel: boolean };
  motorSimplesNacional?: { disponivel: boolean };
}

function Simbolo() {
  return (
    <svg width="20" height="20" viewBox="0 0 32 32" aria-hidden="true">
      <path d="M7 17l6 6 12-14" stroke="#3A734B" strokeWidth="4" fill="none" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

export default function App() {
  const [aberto, setAberto] = useState(false);
  const [status, setStatus] = useState<StatusResumo | null>(null);
  const local = useLocation();

  useEffect(() => {
    setAberto(false);
    window.scrollTo?.(0, 0);
  }, [local.pathname]);

  useEffect(() => {
    obter<StatusResumo>('/api/status').then(setStatus).catch(() => setStatus({}));
  }, []);

  const motoresOk = status?.motorRegimeRegular?.disponivel && status?.motorSimplesNacional?.disponivel;

  return (
    <div className="estrutura">
      <div className="topo-movel">
        <strong style={{ fontSize: '0.85rem', letterSpacing: '0.05em' }}>ASSISTENTE FISCAL INTELIGENTE</strong>
        <button onClick={() => setAberto(!aberto)} aria-expanded={aberto} aria-controls="menu-lateral">
          Menu
        </button>
      </div>
      <aside id="menu-lateral" className={`lateral${aberto ? ' aberta' : ''}`}>
        <NavLink to="/" className="marca">
          <span className="marca-simbolo">
            <Simbolo />
          </span>
          <span className="marca-texto">
            ASSISTENTE FISCAL
            <br />
            INTELIGENTE
          </span>
        </NavLink>
        <nav className="menu" aria-label="Menu principal">
          {MENU.map((m, i) => (
            <NavLink key={m.caminho} to={m.caminho} className={({ isActive }) => (isActive ? 'ativo' : '')}>
              <span className="num">{i + 1}</span>
              {m.rotulo}
            </NavLink>
          ))}
        </nav>
        <nav className="menu-secundario" aria-label="Outras páginas">
          {MENU_SECUNDARIO.map((m) => (
            <NavLink key={m.caminho} to={m.caminho} className={({ isActive }) => (isActive ? 'ativo' : '')}>
              {m.rotulo}
            </NavLink>
          ))}
        </nav>
        <div className="lateral-rodape">
          {status && (
            <div title="Situação das calculadoras oficiais da Receita Federal">
              <span className={`ponto ${motoresOk ? 'on' : 'off'}`} />
              {motoresOk ? 'Motores oficiais disponíveis' : 'Motor oficial indisponível'}
            </div>
          )}
          <div style={{ marginTop: '0.5rem' }}>Nenhum dado de nota é armazenado.</div>
        </div>
      </aside>
      <main className="principal">
        <Routes>
          <Route path="/" element={<Inicio />} />
          <Route path="/conferencia" element={<Conferencia />} />
          <Route path="/consulta/*" element={<Consulta />} />
          <Route path="/reforma" element={<Reforma />} />
          <Route path="/legislacao" element={<Legislacao />} />
          <Route path="/atualizacoes" element={<Atualizacoes />} />
          <Route path="/sobre" element={<Sobre />} />
          <Route path="*" element={<Inicio />} />
        </Routes>
      </main>
    </div>
  );
}
