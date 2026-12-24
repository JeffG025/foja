import { useEffect, useRef, type ReactNode } from 'react';
import { t } from '../textos.ts';

interface Opciones { titulo: string; children: ReactNode; si: string; peligro?: boolean; bloqueado?: boolean; alAceptar: () => void; alCerrar: () => void }

export function Dialogo({ titulo, children, si, peligro, bloqueado, alAceptar, alCerrar }: Opciones) {
  const caja = useRef<HTMLDialogElement>(null);
  useEffect(() => { caja.current?.showModal(); }, []);
  return (
    <dialog ref={caja} aria-labelledby="dialogo-titulo" onClose={alCerrar} onClick={(e) => { if (e.target === caja.current) caja.current.close(); }}>
      <form onSubmit={(e) => { e.preventDefault(); if (!bloqueado) alAceptar(); }}>
        <h2 id="dialogo-titulo">{titulo}</h2>
        {children}
        <div className="acciones">
          <button type="button" className="boton" onClick={() => caja.current?.close()}>{t.cancelar}</button>
          <button type="submit" className={`boton ${peligro ? 'peligro' : 'principal'}`} disabled={bloqueado}>{si}</button>
        </div>
      </form>
    </dialog>
  );
}
