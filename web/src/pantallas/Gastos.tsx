import { useState } from 'react';
import { Barras, Columnas } from '../componentes/Barras.tsx';
import { Cargando, Problema } from '../componentes/Estado.tsx';
import { useCarga } from '../componentes/useCarga.ts';
import { dinero, mes } from '../formato.ts';
import { gastos } from '../servidor.ts';
import { decirCategoria, t } from '../textos.ts';
import type { Grupo } from '../tipos.ts';

type Periodo = 'todo' | 'tres' | 'anio';
const recordado = { periodo: 'todo' as Periodo, moneda: null as string | null };
const dos = (n: number) => String(n).padStart(2, '0');
function desde(p: Periodo): string | null {
  const hoy = new Date();
  if (p === 'anio') return `${hoy.getFullYear()}-01-01`;
  if (p === 'tres') { const d = new Date(hoy.getFullYear(), hoy.getMonth() - 2, 1); return `${d.getFullYear()}-${dos(d.getMonth() + 1)}-01`; }
  return null;
}
// Un mes sin gastos también ocupa su lugar
function conHuecos(meses: Grupo[]): Grupo[] {
  if (meses.length < 2) return meses;
  const lista: Grupo[] = [];
  const [a, m] = meses[0]!.nombre!.split('-').map(Number) as [number, number];
  for (let i = 0; i < 24; i++) {
    const clave = `${a + Math.floor((m - 1 + i) / 12)}-${dos((m - 1 + i) % 12 + 1)}`;
    lista.push(meses.find((x) => x.nombre === clave) ?? { nombre: clave, total: '0', facturas: 0 });
    if (clave === meses.at(-1)!.nombre) return lista;
  }
  return meses;
}

export function Gastos() {
  const [periodo, setPeriodo] = useState(recordado.periodo);
  const [moneda, setMoneda] = useState(recordado.moneda);
  const { datos, falla, cargar } = useCarga(() => gastos(desde(periodo)), [periodo]);
  const g = t.gastos;
  if (datos === null) return falla ? <Problema codigo={falla} alReintentar={() => void cargar()} /> : <Cargando />;
  const m = datos.monedas.find((x) => x.moneda === moneda) ?? datos.monedas[0];
  const revisar = datos.porRevisar > 0 && <a className="boton" href="#/documentos">{g.irARevisar(datos.porRevisar)}</a>;
  const barra = (nombre: string, x: Grupo) => ({ nombre, valor: Number(x.total), texto: dinero(x.total), detalle: g.facturas(x.facturas) });
  const meses = m ? conHuecos(m.meses) : [];
  return (
    <div className="pagina">
      <h1>{g.titulo}</h1>
      {!m && periodo === 'todo' ? <div className="vacio"><h2>{g.vacio}</h2>{revisar}</div> : (
        <>
          <div className="barra">
            <div className="opciones" role="group" aria-label={g.periodo}>{(['todo', 'tres', 'anio'] as const).map((p) => <button key={p} type="button" aria-pressed={p === periodo} onClick={() => { setPeriodo(p); recordado.periodo = p; }}>{g.periodos[p]}</button>)}</div>
            {datos.monedas.length > 1 && <div className="opciones" role="group" aria-label={g.moneda}>{datos.monedas.map((x) => <button key={x.moneda} type="button" aria-pressed={x === m} onClick={() => { setMoneda(x.moneda); recordado.moneda = x.moneda; }}>{x.moneda}</button>)}</div>}
          </div>
          {!m ? <p className="vacio">{g.vacioPeriodo}</p> : (
            <>
              <div className="gran-cifra"><p>{g.total}</p><p className="cifra-grande">{dinero(m.total)} <span>{m.moneda}</span></p><p className="tenue">{g.facturas(m.facturas)}. {g.separadas}</p></div>
              {datos.porRevisar > 0 && <p className="nota">{g.pendientes(datos.porRevisar)} <a href="#/documentos">{t.documentos.filtros.por_revisar}</a></p>}
              <div className="graficas">
                <section className="tarjeta ancho">
                  <h2>{g.porMes}</h2>
                  <Columnas nombre={g.porMes} datos={meses.map((x) => ({ ...barra(mes(x.nombre!), x), nombre: `${mes(x.nombre!)}${meses.length > 11 ? ` ${x.nombre!.slice(2, 4)}` : ''}`, detalle: mes(x.nombre!, true) }))} />
                  <details><summary>{g.tabla}</summary><table><thead><tr><th>{g.mes}</th><th className="cifra">{g.importe}</th></tr></thead><tbody>{meses.map((x) => <tr key={x.nombre}><td>{mes(x.nombre!, true)}</td><td className="cifra">{dinero(x.total)}</td></tr>)}</tbody></table></details>
                </section>
                <section className="tarjeta"><h2>{g.porCategoria}</h2><Barras datos={m.categorias.map((x) => barra(decirCategoria(x.nombre), x))} /></section>
                <section className="tarjeta"><h2>{g.porProveedor}</h2><Barras datos={m.proveedores.map((x) => barra(x.nombre ?? t.documentos.sinNombre, x))} /></section>
              </div>
            </>
          )}
        </>
      )}
    </div>
  );
}
