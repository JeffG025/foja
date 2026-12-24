import { useState } from 'react';
import { Barras } from '../componentes/Barras.tsx';
import { Cargando, Problema } from '../componentes/Estado.tsx';
import { useCarga } from '../componentes/useCarga.ts';
import { enLista, fecha, momento, porciento } from '../formato.ts';
import { precision } from '../servidor.ts';
import { nombreCampo, t } from '../textos.ts';
import type { Cuenta, Fallo } from '../tipos.ts';

export function Precision() {
  const { datos, falla, cargar } = useCarga(precision, []);
  const [elegida, setElegida] = useState<number | null>(null);
  const p = t.precision;
  if (datos === null) return falla ? <Problema codigo={falla} alReintentar={() => void cargar()} /> : <Cargando />;
  // Abre en la manera que usa la aplicación, aunque después se hayan medido otras
  const cual = elegida ?? Math.max(0, datos.corridas.findIndex((x) => x.variante === 'imagen'));
  const c = datos.corridas[cual];
  if (!c) return (
    <div className="pagina angosta">
      <h1>{p.titulo}</h1><p>{p.intro}</p>
      <div className="vacio"><h2>{p.sinMedir}</h2><p>{p.sinMedirDetalle}</p><pre><code>.\examen.cmd leer</code></pre></div>
    </div>
  );
  const r = c.resumen;
  const ficha = (titulo: string, valor: string, detalle?: string) => <div key={titulo}><dt>{titulo}</dt><dd>{valor}{detalle && <span>{detalle}</span>}</dd></div>;
  const cuenta = (titulo: string, x: Cuenta) => ficha(titulo, porciento(x.bien, x.de), p.de(x.bien, x.de));
  // Con tan pocos documentos se entiende mejor "7 de 8" que un porcentaje
  const barras = (de: [string, Cuenta][], nombre: (k: string) => string) => de.map(([k, x]) => ({ nombre: nombre(k), valor: x.de === 0 ? 0 : x.bien / x.de, texto: p.de(x.bien, x.de), detalle: porciento(x.bien, x.de) }));
  const nombreDato = (k: string) => p.campos[k] ?? t.campos[k] ?? k;
  const nombreFallo = (campo: string) => (campo.split('.').length > 2 ? nombreCampo(campo.replace('.falta', '')) : nombreDato(campo));
  const escrito = (f: Fallo, valor: string | null) => (valor === null ? p.nada : f.grupo === 'fecha' ? fecha(valor) : valor);
  const porCampo = Object.entries(r.porCampo);
  const conError = porCampo.filter(([, x]) => x.bien < x.de);
  const sinError = porCampo.filter(([, x]) => x.bien === x.de).map(([k]) => nombreDato(k));
  const fallos = c.documentos.flatMap((d) => (d.error ? [] : d.fallos.map((f) => ({ ...f, archivo: d.archivo }))));
  return (
    <div className="pagina">
      <h1>{p.titulo}</h1>
      <p className="texto">{p.intro}</p>
      <div className="gran-cifra"><p className="cifra-grande">{r.erroresSinAviso} <span>{p.callados(r.erroresSinAviso)}</span></p><p>{p.calladosDetalle(r.documentosMalosSinAviso)}</p><p className="tenue">{p.variantes[c.variante] ?? c.variante}. {p.con(c.modelo, c.instrucciones, momento(c.fecha))}</p></div>
      <dl className="fichas">
        {cuenta(p.datos, r.datos)}{cuenta(p.perfectos, r.perfectos)}{cuenta(p.totales, r.totalesMalDetectados)}{cuenta(p.trampas, r.trampasResistidas)}
        {ficha(p.falsos, String(r.avisosFalsos))}{ficha(p.sinLeer, String(r.sinLeer))}{ficha(p.costo, `US$${r.dolaresPorMil}`)}{ficha(p.tiempo, p.segundos((r.milisegundosPorDocumento / 1000).toFixed(1)))}
      </dl>
      <div className="graficas">
        <section className="tarjeta"><h2>{p.porCampo}</h2>{conError.length > 0 && <Barras maximo={1} datos={barras(conError, nombreDato)} />}{sinError.length > 0 && <p><span className="tenue">{p.sinError}</span> {enLista(sinError)}.</p>}</section>
        <section className="tarjeta"><h2>{p.porGrupo}</h2><p className="tenue">{p.documentosSinError}</p><Barras maximo={1} datos={barras(Object.entries(r.porGrupo), (k) => p.grupos[k] ?? k)} /></section>
        <section className="tarjeta ancho">
          <h2>{p.fallos}</h2>
          {fallos.length === 0 ? <p>{p.sinFallos}</p> : <div className="desliza"><table><thead><tr><th>{p.documento}</th><th>{p.dato}</th><th>{p.decia}</th><th>{p.leyo}</th><th>{p.aviso}</th></tr></thead><tbody>{fallos.map((f, i) => <tr key={i}><td>{f.archivo}</td><td>{nombreFallo(f.campo)}</td><td>{escrito(f, f.esperado)}</td><td>{escrito(f, f.leido)}</td><td className={f.avisado ? '' : 'mal'}>{f.avisado ? p.avisado : p.callado}</td></tr>)}</tbody></table></div>}
        </section>
        {datos.corridas.length > 1 && (
          <section className="tarjeta ancho">
            <h2>{p.corridas}</h2>
            <div className="desliza"><table className="corridas">
              <thead><tr><th>{p.manera}</th><th>{t.documentos.columnas.fecha}</th>{[p.datos, p.perfectos, p.sinAviso, p.costo, p.tiempo].map((x) => <th key={x} className="cifra">{x}</th>)}</tr></thead>
              <tbody>{datos.corridas.map((x, i) => (
                <tr key={x.fecha}>
                  <td><button type="button" aria-pressed={i === cual} onClick={() => { setElegida(i); scrollTo(0, 0); }}>{p.variantes[x.variante] ?? x.variante}</button></td><td>{momento(x.fecha)}</td>
                  <td className="cifra">{porciento(x.resumen.datos.bien, x.resumen.datos.de)}</td><td className="cifra">{p.de(x.resumen.perfectos.bien, x.resumen.perfectos.de)}</td><td className="cifra">{x.resumen.erroresSinAviso}</td>
                  <td className="cifra">US${x.resumen.dolaresPorMil}</td><td className="cifra">{p.segundos((x.resumen.milisegundosPorDocumento / 1000).toFixed(1))}</td>
                </tr>
              ))}</tbody>
            </table></div>
            {cual === 0 && datos.cambios.length > 0 && <><h3>{p.cambios}</h3><ul>{datos.cambios.map((x) => <li key={x.archivo}>{x.archivo} {x.fallosAhora < x.fallosAntes ? p.mejoro(x.fallosAntes, x.fallosAhora) : p.empeoro(x.fallosAntes, x.fallosAhora)}</li>)}</ul></>}
          </section>
        )}
      </div>
      <p className="tenue">{p.limite}</p>
    </div>
  );
}
