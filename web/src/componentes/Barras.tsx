import { useState } from 'react';

export interface Barra { nombre: string; valor: number; texto: string; detalle?: string }

// Barras acostadas con su valor escrito al final
export function Barras({ datos, maximo }: { datos: Barra[]; maximo?: number }) {
  const tope = maximo ?? Math.max(...datos.map((d) => d.valor), 0);
  return (
    <ul className="barras">
      {datos.map((d) => (
        <li key={d.nombre} title={d.detalle}>
          <span className="barra-nombre">{d.nombre}</span>
          <span className="barra-pista"><span className="barra-valor" style={{ width: `${tope > 0 ? Math.max(0, d.valor) / tope * 100 : 0}%` }} /></span>
          <span className="barra-texto cifra">{d.texto}</span>
        </li>
      ))}
    </ul>
  );
}

// Columnas por mes; al pasar o enfocar una se ve su cifra
export function Columnas({ datos, nombre }: { datos: Barra[]; nombre: string }) {
  const tope = Math.max(...datos.map((d) => d.valor), 0);
  const mayor = datos.findIndex((d) => d.valor === tope);
  const [activa, setActiva] = useState<number | null>(null);
  const cual = activa ?? mayor;
  return (
    <div className="columnas" role="group" aria-label={nombre} onMouseLeave={() => setActiva(null)}>
      {datos.map((d, i) => (
        <button key={d.nombre} type="button" className={`columna${i === activa ? ' activa' : ''}`} aria-label={`${d.detalle}: ${d.texto}`} onMouseEnter={() => setActiva(i)} onFocus={() => setActiva(i)} onBlur={() => setActiva(null)} onClick={() => setActiva(i)}>
          <span className="columna-caja"><span className="columna-valor" style={{ height: `${tope > 0 ? Math.max(0, d.valor) / tope * 100 : 0}%` }}>{i === cual && <span className="columna-texto">{d.texto}</span>}</span></span>
          <span className="columna-nombre">{d.nombre}</span>
        </button>
      ))}
    </div>
  );
}
