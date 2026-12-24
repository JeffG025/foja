import { useEffect, useRef, useState } from 'react';
import { Icono } from './componentes/Icono.tsx';
import { Mensajes } from './componentes/Mensaje.tsx';
import { Ajustes } from './pantallas/Ajustes.tsx';
import { Documentos } from './pantallas/Documentos.tsx';
import { Gastos } from './pantallas/Gastos.tsx';
import { Precision } from './pantallas/Precision.tsx';
import { Revisar } from './pantallas/Revisar.tsx';
import { DEMO } from './servidor.ts';
import { idioma, ponerIdioma, t } from './textos.ts';
import { useTema } from './tema.ts';

const PANTALLAS = ['documentos', 'gastos', 'precision', 'ajustes'] as const;
const leerRuta = () => location.hash.replace(/^#\/?/, '').split('/');

export function App() {
  const [ruta, setRuta] = useState(leerRuta);
  const [lengua, setLengua] = useState(idioma);
  const [tema, alternar] = useTema();
  const principal = useRef<HTMLElement>(null);
  const primera = useRef(true);
  useEffect(() => {
    const cambio = () => { setRuta(leerRuta()); scrollTo(0, 0); };
    addEventListener('hashchange', cambio);
    return () => removeEventListener('hashchange', cambio);
  }, []);
  const pantalla = PANTALLAS.find((p) => p === ruta[0]) ?? 'documentos';
  const id = pantalla === 'documentos' && /^\d+$/.test(ruta[1] ?? '') ? Number(ruta[1]) : null;
  // Quien usa lector de pantalla se entera de que cambió la página
  useEffect(() => { if (primera.current) primera.current = false; else principal.current?.focus({ preventScroll: true }); }, [pantalla, id]);
  useEffect(() => { document.title = `${t.menu[pantalla]} · Foja`; }, [pantalla, lengua]);
  return (
    <>
      <a className="saltar" href="#principal" onClick={(e) => { e.preventDefault(); principal.current?.focus(); }}>{t.saltar}</a>
      <header className="cabeza">
        <a className="marca" href="#/documentos"><img src="./foja.svg" alt="" width="26" height="26" />Foja</a>
        <nav>{PANTALLAS.map((p) => <a key={p} href={`#/${p}`} aria-current={p === pantalla ? 'page' : undefined}>{t.menu[p]}</a>)}</nav>
        <div className="cabeza-fin">
          <button type="button" className="plano" title={t.ponerIdioma} onClick={() => { const i = lengua === 'es' ? 'en' : 'es'; ponerIdioma(i); setLengua(i); }}>{t.otroIdioma}</button>
          <button type="button" className="solo-icono" aria-label={t.tema} title={t.tema} onClick={alternar}><Icono de={tema === 'claro' ? 'luna' : 'sol'} /></button>
        </div>
      </header>
      {DEMO && <p className="franja">{t.demo.aviso} <a href="https://github.com/JeffG025/foja">{t.demo.codigo}</a></p>}
      <main id="principal" ref={principal} tabIndex={-1} key={lengua}>
        {id !== null ? <Revisar key={id} id={id} /> : pantalla === 'documentos' ? <Documentos /> : pantalla === 'gastos' ? <Gastos /> : pantalla === 'precision' ? <Precision /> : <Ajustes />}
      </main>
      <Mensajes />
    </>
  );
}
