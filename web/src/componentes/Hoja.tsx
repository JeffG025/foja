import { useEffect, useRef, useState } from 'react';
import { pagina } from '../servidor.ts';
import { t } from '../textos.ts';
import type { Palabra } from '../tipos.ts';
import { Icono } from './Icono.tsx';

const ZOOMS = [1, 1.5, 2, 3];

// La página del documento, con lo que se está revisando marcado encima
export function Hoja({ id, paginas, marcas }: { id: number; paginas: number; marcas: Palabra[] }) {
  const [numero, setNumero] = useState(1);
  const [zoom, setZoom] = useState(0);
  const caja = useRef<HTMLDivElement>(null);
  const primera = marcas[0];
  useEffect(() => { if (primera) setNumero(primera.pagina + 1); }, [primera]);
  useEffect(() => {
    const c = caja.current;
    if (!c || !primera || primera.pagina + 1 !== numero) return;
    const hoja = c.firstElementChild as HTMLElement;
    const quieto = matchMedia('(prefers-reduced-motion: reduce)').matches;
    c.scrollTo({ left: primera.x * hoja.offsetWidth - c.clientWidth / 2, top: primera.y * hoja.offsetHeight - c.clientHeight / 2, behavior: quieto ? 'auto' : 'smooth' });
  }, [primera, numero, zoom]);
  return (
    <div className="visor">
      <div className="visor-barra">
        {paginas > 1 ? (
          <div className="paso">
            <button type="button" className="solo-icono" aria-label={t.revisar.anterior} disabled={numero === 1} onClick={() => setNumero(numero - 1)}><Icono de="izquierda" /></button>
            <span>{t.revisar.pagina(numero, paginas)}</span>
            <button type="button" className="solo-icono" aria-label={t.revisar.siguiente} disabled={numero === paginas} onClick={() => setNumero(numero + 1)}><Icono de="derecha" /></button>
          </div>
        ) : <span />}
        <div className="paso">
          <button type="button" className="solo-icono" aria-label={t.revisar.alejar} disabled={zoom === 0} onClick={() => setZoom(zoom - 1)}><Icono de="menos" /></button>
          <span>{ZOOMS[zoom]! * 100} %</span>
          <button type="button" className="solo-icono" aria-label={t.revisar.acercar} disabled={zoom === ZOOMS.length - 1} onClick={() => setZoom(zoom + 1)}><Icono de="mas" /></button>
        </div>
      </div>
      <div className="visor-caja" ref={caja} tabIndex={0} role="region" aria-label={t.revisar.hoja}>
        <div className="papel" style={{ width: `${ZOOMS[zoom]! * 100}%` }}>
          <img src={pagina(id, numero)} alt={t.revisar.imagen(numero)} draggable={false} onDoubleClick={() => setZoom(zoom === 0 ? 2 : 0)} />
          {marcas.filter((m) => m.pagina + 1 === numero).map((m, i) => (
            <span key={i} className="marca-hoja" style={{ left: `${m.x * 100}%`, top: `${m.y * 100}%`, width: `${m.ancho * 100}%`, height: `${m.alto * 100}%` }} />
          ))}
        </div>
      </div>
    </div>
  );
}
