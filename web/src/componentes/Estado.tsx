import { useEffect } from 'react';
import { decirFalla, t } from '../textos.ts';

export const Cargando = () => <p className="cargando" role="status">{t.cargando}</p>;

// Si el servidor apenas está encendiendo, se reintenta solo
export function Problema({ codigo, alReintentar }: { codigo: string; alReintentar: () => void }) {
  useEffect(() => {
    if (codigo !== 'sin-servidor') return;
    const reloj = setInterval(alReintentar, 2000);
    return () => clearInterval(reloj);
  }, [codigo, alReintentar]);
  return <div className="vacio" role="alert"><p>{decirFalla(codigo)}</p><button type="button" className="boton" onClick={alReintentar}>{t.reintentar}</button></div>;
}
