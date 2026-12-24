import { useState } from 'react';
import { Cargando, Problema } from '../componentes/Estado.tsx';
import { Icono } from '../componentes/Icono.tsx';
import { decir } from '../componentes/Mensaje.tsx';
import { useCarga } from '../componentes/useCarga.ts';
import { Falla } from '../falla.ts';
import { ajustes, DEMO, guardarAjustes, permitirIA } from '../servidor.ts';
import { decirCategoria, decirFalla, t } from '../textos.ts';
import type { Ajustes as Datos, Parte } from '../tipos.ts';

export function Ajustes() {
  const { datos, setDatos, falla, cargar } = useCarga(ajustes, []);
  if (datos === null) return falla ? <Problema codigo={falla} alReintentar={() => void cargar()} /> : <Cargando />;
  return <Formulario datos={datos} setDatos={setDatos} />;
}

function Formulario({ datos, setDatos }: { datos: Datos; setDatos: (d: Datos) => void }) {
  const [negocio, setNegocio] = useState<Parte>(datos.negocio);
  const [nueva, setNueva] = useState('');
  const a = t.ajustes;
  const hacer = async (trabajo: Promise<Datos>) => {
    try { const d = await trabajo; setDatos(d); setNegocio(d.negocio); decir(t.guardado); } catch (e) { decir(decirFalla(e instanceof Falla ? e.codigo : 'inesperado'), true); }
  };
  const alSalir = () => { if ((negocio.nombre ?? '') !== (datos.negocio.nombre ?? '') || (negocio.idFiscal ?? '') !== (datos.negocio.idFiscal ?? '')) void hacer(guardarAjustes(negocio, datos.categorias)); };
  const agregar = () => {
    const c = nueva.trim();
    if (c === '') return;
    setNueva('');
    // Una de las de fábrica se guarda con su clave para que se traduzca
    const clave = Object.keys(t.categorias).find((k) => t.categorias[k]!.toLowerCase() === c.toLowerCase()) ?? c;
    if (!datos.categorias.some((x) => x.toLowerCase() === clave.toLowerCase())) void hacer(guardarAjustes(negocio, [...datos.categorias, clave]));
  };
  return (
    <div className="pagina angosta">
      <h1>{a.titulo}</h1>
      {DEMO && <p className="tenue">{a.demo}</p>}
      <section className="tarjeta">
        <h2>{a.negocio}</h2><p className="tenue">{a.negocioDetalle}</p>
        <form className="rejilla" onSubmit={(e) => { e.preventDefault(); alSalir(); }}>
          <div className="campo"><label htmlFor="n-nombre">{a.nombre}</label><input id="n-nombre" value={negocio.nombre ?? ''} maxLength={200} autoComplete="organization" onChange={(e) => setNegocio({ ...negocio, nombre: e.target.value })} onBlur={alSalir} /></div>
          <div className="campo"><label htmlFor="n-fiscal">{a.fiscal}</label><input id="n-fiscal" value={negocio.idFiscal ?? ''} maxLength={20} autoComplete="off" spellCheck={false} onChange={(e) => setNegocio({ ...negocio, idFiscal: e.target.value })} onBlur={alSalir} /></div>
          <button type="submit" hidden>{t.guardar}</button>
        </form>
      </section>
      <section className="tarjeta">
        <h2>{a.categorias}</h2>
        <ul className="fichitas">{datos.categorias.map((c) => <li key={c}>{decirCategoria(c)}{datos.categorias.length > 1 && <button type="button" className="solo-icono" aria-label={a.quitar(decirCategoria(c))} onClick={() => void hacer(guardarAjustes(negocio, datos.categorias.filter((x) => x !== c)))}><Icono de="quitar" tam={14} /></button>}</li>)}</ul>
        <form className="agregar" onSubmit={(e) => { e.preventDefault(); agregar(); }}><input value={nueva} maxLength={40} placeholder={a.nuevaCategoria} aria-label={a.nuevaCategoria} onChange={(e) => setNueva(e.target.value)} /><button type="submit" className="boton">{a.agregar}</button></form>
      </section>
      {!DEMO && (
        <section className="tarjeta">
          <h2>{a.ia}</h2>
          {datos.ia.origen === 'simulador' ? <><h3>{a.sinClave}</h3><ol>{a.sinClavePasos.map((x) => <li key={x}>{x}</li>)}</ol></> : (
            <>
              <label className="casilla"><input type="checkbox" checked={datos.ia.permiso} onChange={(e) => void hacer(permitirIA(e.target.checked))} />{a.permiso}</label>
              <p>{a.usadas(datos.ia.usadas, datos.ia.porDia)}. <span className="tenue">{a.usadasDetalle}</span></p>
              <p className="tenue">{a.modelo}: {datos.ia.modelo}</p>
            </>
          )}
          <p className="tenue">{t.permiso.detalle}</p>
        </section>
      )}
    </div>
  );
}
