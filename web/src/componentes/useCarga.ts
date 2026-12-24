import { useCallback, useEffect, useRef, useState } from 'react';
import { Falla } from '../falla.ts';

// Pide datos al abrir y cada vez que cambian las claves; ignora respuestas viejas
export function useCarga<T>(pedir: () => Promise<T>, claves: unknown[]) {
  const [datos, setDatos] = useState<T | null>(null);
  const [falla, setFalla] = useState<string | null>(null);
  const turno = useRef(0);
  const cargar = useCallback(async () => {
    const mio = ++turno.current;
    try {
      const d = await pedir();
      if (mio === turno.current) { setDatos(d); setFalla(null); }
    } catch (e) {
      if (mio === turno.current) setFalla(e instanceof Falla ? e.codigo : 'inesperado');
    }
  }, claves);
  useEffect(() => { void cargar(); return () => { turno.current++; }; }, [cargar]);
  return { datos, setDatos, falla, cargar };
}
