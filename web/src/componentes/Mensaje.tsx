import { useEffect, useState } from 'react';
import { t } from '../textos.ts';
import { Icono } from './Icono.tsx';

interface Dicho { id: number; texto: string; malo: boolean }
let avisar: (d: Dicho) => void = () => {};
let cuenta = 0;

export const decir = (texto: string, malo = false) => avisar({ id: ++cuenta, texto, malo });

// Un aviso bueno reemplaza al anterior; los malos se quedan hasta cerrarlos
export function Mensajes() {
  const [lista, setLista] = useState<Dicho[]>([]);
  const quitar = (id: number) => setLista((l) => l.filter((d) => d.id !== id));
  useEffect(() => {
    avisar = (d) => {
      setLista((l) => [...l.filter((x) => x.malo && x.texto !== d.texto).slice(-2), d]);
      if (!d.malo) setTimeout(() => quitar(d.id), 5000);
    };
    return () => { avisar = () => {}; };
  }, []);
  return (
    <div className="mensajes" role="status" aria-live="polite">
      {lista.map((d) => (
        <div key={d.id} className={d.malo ? 'mensaje malo' : 'mensaje'}>
          <span>{d.texto}</span>
          <button type="button" className="solo-icono" aria-label={t.cerrar} onClick={() => quitar(d.id)}><Icono de="quitar" tam={16} /></button>
        </div>
      ))}
    </div>
  );
}
