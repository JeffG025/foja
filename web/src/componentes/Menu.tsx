import { useEffect, useRef, useState, type ReactNode } from 'react';

// Un botón que despliega opciones; se cierra con Esc, al elegir o al tocar fuera
export function Menu({ boton, nombre, clase = 'boton', children }: { boton: ReactNode; nombre?: string; clase?: string; children: ReactNode }) {
  const [abierto, setAbierto] = useState(false);
  const caja = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!abierto) return;
    const fuera = (e: PointerEvent) => { if (!caja.current?.contains(e.target as Node)) setAbierto(false); };
    const tecla = (e: KeyboardEvent) => { if (e.key === 'Escape') { setAbierto(false); caja.current?.querySelector('button')?.focus(); } };
    document.addEventListener('pointerdown', fuera);
    document.addEventListener('keydown', tecla);
    return () => { document.removeEventListener('pointerdown', fuera); document.removeEventListener('keydown', tecla); };
  }, [abierto]);
  return (
    <div className="menu" ref={caja}>
      <button type="button" className={clase} aria-expanded={abierto} aria-label={nombre} title={nombre} onClick={() => setAbierto(!abierto)}>{boton}</button>
      {abierto && <div className="menu-lista" onClick={(e) => { if ((e.target as HTMLElement).closest('button')) setAbierto(false); }}>{children}</div>}
    </div>
  );
}
