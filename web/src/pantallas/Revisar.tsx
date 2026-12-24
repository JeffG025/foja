import { useCallback, useEffect, useRef, useState } from 'react';
import { flushSync } from 'react-dom';
import { Eleccion, Notas, Numero, Texto, type Contexto } from '../componentes/Campo.tsx';
import { Dialogo } from '../componentes/Dialogo.tsx';
import { Cargando, Problema } from '../componentes/Estado.tsx';
import { Hoja } from '../componentes/Hoja.tsx';
import { Icono } from '../componentes/Icono.tsx';
import { Menu } from '../componentes/Menu.tsx';
import { decir } from '../componentes/Mensaje.tsx';
import { useCarga } from '../componentes/useCarga.ts';
import { Falla } from '../falla.ts';
import { dinero, momento } from '../formato.ts';
import { ajustes as pedirAjustes, borrar, corregir, decidir, listar, releer, ver } from '../servidor.ts';
import { decirAviso, decirCategoria, decirFalla, nombreCampo, t } from '../textos.ts';
import type { Aviso, Concepto, Datos, Detalle, Fila, Impuesto } from '../tipos.ts';

const MONEDAS = ['MXN', 'USD', 'EUR', 'CAD', 'GBP'];
const TIPOS = ['factura', 'ticket', 'nota_credito', 'otro'];
const porRevisar = (f: Fila) => f.revision === 'por_revisar';

export function Revisar({ id }: { id: number }) {
  const { datos: d, setDatos: setD, falla, cargar } = useCarga(() => ver(id), [id]);
  const filas = useCarga(listar, [id]);
  const leyendo = d?.estado === 'en_espera' || d?.estado === 'leyendo';
  useEffect(() => {
    if (!leyendo) return;
    const reloj = setInterval(() => void cargar(), 1200);
    return () => clearInterval(reloj);
  }, [leyendo, cargar]);

  const cola = filas.datos?.filter(porRevisar) ?? [];
  const lugar = cola.findIndex((f) => f.id === id);
  const vecino = (paso: number): number | null => {
    if (cola.length === 0) return null;
    if (lugar === -1) return cola[0]!.id;
    return cola[lugar + paso]?.id ?? null;
  };
  const ir = (otro: number | null) => { if (otro !== null) location.hash = `#/documentos/${otro}`; };

  if (falla === 'no-existe') return <div className="vacio"><p>{t.revisar.noExiste}</p><a className="boton" href="#/documentos">{t.revisar.volver}</a></div>;
  if (d === null) return falla ? <Problema codigo={falla} alReintentar={() => void cargar()} /> : <Cargando />;
  return (
    <div className="revisar">
      <div className="revisar-barra">
        <a className="volver" href="#/documentos"><Icono de="izquierda" />{t.revisar.volver}</a>
        <p className="revisar-nombre">{d.nombre}</p>
        {cola.length > 0 && (
          <div className="paso">
            <button type="button" className="solo-icono" aria-label={t.revisar.anterior} disabled={lugar <= 0} onClick={() => ir(vecino(-1))}><Icono de="izquierda" /></button>
            {lugar >= 0 && <span>{t.revisar.de(lugar + 1, cola.length)}</span>}
            <button type="button" className="solo-icono" aria-label={t.revisar.siguiente} disabled={vecino(1) === null} onClick={() => ir(vecino(1))}><Icono de="derecha" /></button>
          </div>
        )}
      </div>
      <Mesa d={d} setD={setD} quedan={cola.filter((f) => f.id !== id).length} alSiguiente={() => { const otro = vecino(1) ?? cola.find((f) => f.id !== id)?.id ?? null; if (otro === null) location.hash = '#/documentos'; else ir(otro); }} ir={(paso) => ir(vecino(paso))} alReabrir={() => void filas.cargar()} />
    </div>
  );
}

interface PropsMesa { d: Detalle; setD: (d: Detalle) => void; quedan: number; alSiguiente: () => void; ir: (paso: number) => void; alReabrir: () => void }

function Mesa({ d, setD, quedan, alSiguiente, ir, alReabrir }: PropsMesa) {
  const [vista, setVista] = useState<'datos' | 'hoja'>('datos');
  const [enfocado, setEnfocado] = useState<string | null>(null);
  const [dialogo, setDialogo] = useState<'motivo' | 'borrar' | 'releer' | null>(null);
  const [motivo, setMotivo] = useState('');
  const [ocupado, setOcupado] = useState(false);
  const formulario = useRef<HTMLDivElement>(null);
  const ajustes = useCarga(pedirAjustes, []);

  // Los cambios salen en fila y siempre con lo último: así dos campos seguidos no se pisan
  const borrador = useRef<{ datos: Datos | null; categoria: string | null }>({ datos: d.datos, categoria: d.categoria });
  const fila = useRef<Promise<Detalle | null>>(Promise.resolve(null));
  const enCurso = useRef(0);
  const [, pintar] = useState(0);
  useEffect(() => { if (enCurso.current === 0) { borrador.current = { datos: d.datos, categoria: d.categoria }; pintar((n) => n + 1); } }, [d]);

  const guardar = useCallback((cambio: (datos: Datos) => Datos, categoria?: string | null) => {
    if (!borrador.current.datos) return;
    borrador.current = { datos: cambio(borrador.current.datos), categoria: categoria === undefined ? borrador.current.categoria : categoria };
    enCurso.current++;
    pintar((n) => n + 1);
    const envio = borrador.current;
    fila.current = fila.current.then(async () => {
      try {
        const nuevo = await corregir(d.id, envio.datos!, envio.categoria);
        enCurso.current--;
        if (enCurso.current === 0) setD(nuevo);
        return nuevo;
      } catch (e) {
        enCurso.current--;
        decir(decirFalla(e instanceof Falla ? e.codigo : 'inesperado'), true);
        const real = await ver(d.id).catch(() => null);
        if (real && enCurso.current === 0) setD(real);
        return null;
      }
    });
  }, [d.id, setD]);

  const editable = d.revision === 'por_revisar';
  const avisos = d.avisos.filter((a) => a.gravedad !== 'nota');
  // El orden es el de la pantalla, no el de las reglas
  const siguienteDuda = useCallback((desde?: string) => {
    const caja = formulario.current;
    if (!caja) return;
    const campos = [...caja.querySelectorAll<HTMLElement>('[data-campo]')].filter((c) => c.dataset.campo !== desde && avisos.some((a) => a.campo === c.dataset.campo));
    if (campos.length === 0) return;
    const activo = desde === undefined ? document.activeElement : caja.querySelector(`[data-campo="${desde}"]`);
    const despues = campos.find((c) => activo && caja.contains(activo) && activo.compareDocumentPosition(c) & Node.DOCUMENT_POSITION_FOLLOWING) ?? campos[0]!;
    // En celular el campo puede estar escondido tras la hoja: primero se muestra
    flushSync(() => setVista('datos'));
    despues.focus();
    despues.scrollIntoView({ block: 'center' });
  }, [avisos]);

  const resolver = async (decision: 'aprobada' | 'rechazada' | 'por_revisar', nota: string | null = null) => {
    if (ocupado) return;
    setOcupado(true);
    try {
      (document.activeElement as HTMLElement | null)?.blur();
      await fila.current;
      const nuevo = await decidir(d.id, decision, nota);
      setD(nuevo);
      setDialogo(null);
      if (decision !== 'por_revisar') { decir(decision === 'aprobada' ? t.revisar.aprobada(quedan) : t.revisar.rechazada); alSiguiente(); } else alReabrir();
    } catch (e) {
      const codigo = e instanceof Falla ? e.codigo : 'inesperado';
      if (codigo === 'falta-motivo') { setDialogo('motivo'); const real = await ver(d.id).catch(() => null); if (real) setD(real); } else decir(decirFalla(codigo), true);
    }
    setOcupado(false);
  };
  const aprobar = () => { if (d.avisos.some((a) => a.gravedad === 'error') && enCurso.current === 0) setDialogo('motivo'); else void resolver('aprobada'); };

  useEffect(() => {
    const tecla = (e: KeyboardEvent) => {
      if (e.ctrlKey || e.metaKey || e.altKey || dialogo || (e.target as HTMLElement).closest('input, select, textarea, dialog')) return;
      const k = e.key.toLowerCase();
      if (k === 'd') { e.preventDefault(); siguienteDuda(); }
      if (k === 'a' && editable) { e.preventDefault(); aprobar(); }
      if (k === 'r' && editable) { e.preventDefault(); void resolver('rechazada'); }
      if (k === 'j') ir(1);
      if (k === 'k') ir(-1);
    };
    document.addEventListener('keydown', tecla);
    return () => document.removeEventListener('keydown', tecla);
  });

  const hacer = async (que: 'borrar' | 'releer') => {
    setOcupado(true);
    try {
      if (que === 'borrar') { await borrar(d.id); alSiguiente(); } else { setD(await releer(d.id)); setDialogo(null); }
    } catch (e) { decir(decirFalla(e instanceof Falla ? e.codigo : 'inesperado'), true); setDialogo(null); }
    setOcupado(false);
  };

  const datos = borrador.current.datos;
  const ctx: Contexto = { avisos: d.avisos, bloqueado: !editable, alEnfocar: setEnfocado, alSiguiente: siguienteDuda };
  const r = t.revisar;
  const categorias = ajustes.datos?.categorias ?? [];
  const conocidas = [...new Set([...categorias, ...(borrador.current.categoria ? [borrador.current.categoria] : [])])];

  return (
    <>
      {d.tipo !== 'xml' && (
        <div className="opciones solo-movil vistas" role="group">
          {(['datos', 'hoja'] as const).map((v) => <button key={v} type="button" aria-pressed={v === vista} onClick={() => setVista(v)}>{r[v]}</button>)}
        </div>
      )}
      <div className={`mesa ver-${vista}${d.tipo === 'xml' ? ' sin-hoja' : ''}`}>
        {d.tipo !== 'xml' && <Hoja id={d.id} paginas={d.paginas} marcas={(enfocado && d.lugares[enfocado]) || []} />}
        <div className="ficha" ref={formulario}>
          {datos === null ? (
            <div className="vacio" role="status">
              <p>{d.estado === 'error' ? `${t.documentos.noLeido}. ${decirFalla(d.motivo ?? 'inesperado')}` : d.motivo ? decirFalla(d.motivo) : d.estado === 'leyendo' ? r.leyendo : r.enEspera}</p>
              <div className="acciones">
                {d.estado === 'error' && <button type="button" className="boton" onClick={() => void hacer('releer')}>{r.releer}</button>}
                <button type="button" className="boton" onClick={() => setDialogo('borrar')}><span>{r.borrar}</span></button>
              </div>
            </div>
          ) : (
            <>
              <Encabezado d={d} avisos={avisos} alSiguiente={() => siguienteDuda()} />
              <Formulario datos={datos} categoria={borrador.current.categoria} categorias={conocidas} ctx={ctx} guardar={guardar} />
              <Historial d={d} />
              <p className="tenue pie">{d.lectura && r.leidoPor[d.lectura.origen]}{d.lectura?.modelo && d.lectura.origen === 'gemini' ? ` (${d.lectura.modelo})` : ''}. {d.tipo === 'xml' ? `${r.desdeXml} ` : ''}{r.noLegal}</p>
              <div className="decidir">
                <Menu boton={<Icono de="puntos" />} nombre={r.mas} clase="boton">
                  {editable && d.tipo !== 'xml' && <button type="button" onClick={() => setDialogo('releer')}>{r.releer}</button>}
                  <button type="button" onClick={() => setDialogo('borrar')}>{r.borrar}</button>
                </Menu>
                {editable && <button type="button" className="boton" disabled={ocupado} onClick={() => void resolver('rechazada')}>{r.rechazar}</button>}
                {editable && <button type="button" className="boton principal" disabled={ocupado} onClick={aprobar}>{r.aprobar}</button>}
                {(d.revision === 'aprobada' || d.revision === 'rechazada') && <button type="button" className="boton" disabled={ocupado} onClick={() => void resolver('por_revisar')}>{r.reabrir}</button>}
              </div>
            </>
          )}
        </div>
      </div>
      {dialogo === 'motivo' && (
        <Dialogo titulo={r.motivoTitulo} si={r.aprobarAsi} bloqueado={ocupado || motivo.trim() === ''} alAceptar={() => void resolver('aprobada', motivo)} alCerrar={() => setDialogo(null)}>
          <ul>{d.avisos.filter((a) => a.gravedad === 'error').map((a, i) => <li key={i}>{decirAviso(a)}</li>)}</ul>
          <p className="tenue">{r.motivoDetalle}</p>
          <div className="campo"><label htmlFor="motivo">{r.motivo}</label><textarea id="motivo" autoFocus rows={2} maxLength={500} value={motivo} placeholder={r.motivoEjemplo} onChange={(e) => setMotivo(e.target.value)} /></div>
        </Dialogo>
      )}
      {dialogo === 'borrar' && <Dialogo titulo={r.borrarTitulo} si={r.borrarSi} peligro bloqueado={ocupado} alAceptar={() => void hacer('borrar')} alCerrar={() => setDialogo(null)}><p>{r.borrarDetalle}</p></Dialogo>}
      {dialogo === 'releer' && <Dialogo titulo={r.releerTitulo} si={r.releerSi} peligro bloqueado={ocupado} alAceptar={() => void hacer('releer')} alCerrar={() => setDialogo(null)}><p>{r.releerDetalle}</p></Dialogo>}
    </>
  );
}

function Encabezado({ d, avisos, alSiguiente }: { d: Detalle; avisos: Aviso[]; alSiguiente: () => void }) {
  const r = t.revisar;
  const nota = d.avisos.filter((a) => a.gravedad === 'nota');
  if (nota.length > 0) return <p className="resumen">{decirAviso(nota[0]!)}</p>;
  if (d.revision === 'aprobada') return <p className="resumen bien"><Icono de="bien" />{t.documentos.aprobada}</p>;
  if (d.revision === 'rechazada') return <p className="resumen">{t.documentos.rechazada}</p>;
  if (avisos.length === 0) return <p className="resumen bien"><Icono de="bien" />{d.tipo === 'xml' ? r.sinAvisosXml : r.sinAvisos}</p>;
  const color = avisos.some((a) => a.gravedad === 'error') ? 'mal' : 'duda';
  return <div className={`resumen ${color}`}><Icono de={color} /><span>{r.avisos(avisos.length)}</span><button type="button" className="boton chico" onClick={alSiguiente}>{r.siguiente} <kbd>D</kbd></button></div>;
}

interface PropsFormulario { datos: Datos; categoria: string | null; categorias: string[]; ctx: Contexto; guardar: (cambio: (d: Datos) => Datos, categoria?: string | null) => void }

function Formulario({ datos: x, categoria, categorias, ctx, guardar }: PropsFormulario) {
  const r = t.revisar;
  const poner = <K extends keyof Datos>(campo: K) => (v: Datos[K]) => guardar((d) => ({ ...d, [campo]: v }));
  const parte = (cual: 'proveedor' | 'receptor', dato: 'nombre' | 'idFiscal') => (v: string | null) => guardar((d) => ({ ...d, [cual]: { ...d[cual], [dato]: v } }));
  const renglon = (i: number, cambio: Partial<Concepto>) => guardar((d) => ({ ...d, conceptos: d.conceptos.map((c, j) => (j === i ? { ...c, ...cambio } : c)) }));
  const impuesto = (i: number, cambio: Partial<Impuesto>) => guardar((d) => ({ ...d, impuestos: d.impuestos.map((c, j) => (j === i ? { ...c, ...cambio } : c)) }));
  const tipos = [...new Set([...TIPOS, x.tipo])].map((v) => [v, t.tipos[v] ?? v] as [string, string]);
  const monedas = [...new Set([...MONEDAS, ...(x.moneda ? [x.moneda] : [])])].map((v) => [v, v] as [string, string]);
  const duplicado = ctx.avisos.find((a) => a.codigo === 'duplicado');
  return (
    <form onSubmit={(e) => e.preventDefault()}>
      <section>
        <h2>{r.seccion.documento}</h2>
        <div className="rejilla">
          <Eleccion campo="tipo" ctx={{ ...ctx, avisos: [] }} valor={x.tipo} opciones={tipos} alCambiar={(v) => poner('tipo')(v ?? 'otro')} />
          <Texto campo="fecha" tipo="date" ctx={ctx} valor={x.fecha} alCambiar={poner('fecha')} />
          <Texto campo="folio" ctx={ctx} valor={x.folio} alCambiar={poner('folio')} />
          <Eleccion campo="categoria" ctx={ctx} valor={categoria} opciones={categorias.map((c) => [c, decirCategoria(c)])} alCambiar={(v) => guardar((d) => d, v)} />
          {(x.uuid !== null || ctx.avisos.some((a) => a.campo === 'uuid')) && <div className="ancho"><Texto campo="uuid" ctx={ctx} valor={x.uuid} alCambiar={poner('uuid')} /></div>}
        </div>
        {duplicado?.datos.documento && <p><a href={`#/documentos/${duplicado.datos.documento}`}>{duplicado.datos.nombre}</a></p>}
      </section>
      <section>
        <h2>{r.seccion.proveedor}</h2>
        <div className="rejilla">
          <Texto campo="proveedor.nombre" ctx={ctx} valor={x.proveedor.nombre} alCambiar={parte('proveedor', 'nombre')} />
          <Texto campo="proveedor.idFiscal" ctx={ctx} valor={x.proveedor.idFiscal} alCambiar={parte('proveedor', 'idFiscal')} />
        </div>
      </section>
      <section>
        <h2>{r.seccion.receptor}</h2>
        <div className="rejilla">
          <Texto campo="receptor.nombre" etiqueta={t.campos['proveedor.nombre']!} ctx={ctx} valor={x.receptor.nombre} alCambiar={parte('receptor', 'nombre')} />
          <Texto campo="receptor.idFiscal" etiqueta={t.campos['proveedor.idFiscal']!} ctx={ctx} valor={x.receptor.idFiscal} alCambiar={parte('receptor', 'idFiscal')} />
        </div>
      </section>
      <section className="libro">
        <h2>{r.seccion.conceptos}</h2>
        {x.conceptos.length > 0 && (
          <div className="conceptos">
            <div className="titulos" aria-hidden="true">{(['descripcion', 'cantidad', 'precio', 'importe'] as const).map((c) => <span key={c}>{t.campos[`conceptos.${c}`]}</span>)}<span /></div>
            {x.conceptos.map((c, i) => (
              <div className="concepto" key={i}>
                <Texto campo={`conceptos.${i}.descripcion`} sinEtiqueta ctx={ctx} valor={c.descripcion} alCambiar={(v) => renglon(i, { descripcion: v })} />
                <Numero campo={`conceptos.${i}.cantidad`} sinEtiqueta plano ctx={ctx} valor={c.cantidad} alCambiar={(v) => renglon(i, { cantidad: v })} />
                <Numero campo={`conceptos.${i}.precio`} sinEtiqueta ctx={ctx} valor={c.precio} alCambiar={(v) => renglon(i, { precio: v })} />
                <Numero campo={`conceptos.${i}.importe`} sinEtiqueta ctx={ctx} valor={c.importe} alCambiar={(v) => renglon(i, { importe: v })} />
                {!ctx.bloqueado && <button type="button" className="solo-icono quitar" aria-label={`${r.quitar} ${i + 1}`} title={r.quitar} onClick={() => guardar((d) => ({ ...d, conceptos: d.conceptos.filter((_, j) => j !== i) }))}><Icono de="quitar" tam={16} /></button>}
              </div>
            ))}
          </div>
        )}
        <Notas avisos={ctx.avisos.filter((a) => a.campo === 'conceptos')} />
        {!ctx.bloqueado && <button type="button" className="boton chico" data-campo="conceptos" onClick={() => guardar((d) => ({ ...d, conceptos: [...d.conceptos, { descripcion: null, cantidad: null, unidad: null, precio: null, importe: null, descuento: null }] }))}><Icono de="mas" tam={16} />{r.agregarConcepto}</button>}
      </section>
      <section className="libro totales">
        <h2>{r.seccion.totales}</h2>
        <Eleccion campo="moneda" ctx={ctx} valor={x.moneda} opciones={monedas} alCambiar={poner('moneda')} />
        <Numero campo="subtotal" ctx={ctx} valor={x.subtotal} alCambiar={poner('subtotal')} />
        <Numero campo="descuento" ctx={ctx} valor={x.descuento} alCambiar={poner('descuento')} />
        {x.impuestos.map((c, i) => (
          <div className="impuesto" key={i}>
            <Texto campo={`impuestos.${i}.nombre`} sinEtiqueta ctx={ctx} valor={c.nombre} alCambiar={(v) => impuesto(i, { nombre: v })} />
            <span className="tasa"><Numero campo={`impuestos.${i}.tasa`} sinEtiqueta plano ctx={ctx} valor={c.tasa} alCambiar={(v) => impuesto(i, { tasa: v })} />%</span>
            <label className="casilla"><input type="checkbox" checked={c.retenido} disabled={ctx.bloqueado} onChange={(e) => impuesto(i, { retenido: e.target.checked })} />{r.retenido}</label>
            {!ctx.bloqueado && <button type="button" className="solo-icono quitar" aria-label={`${r.quitar}: ${c.nombre ?? i + 1}`} title={r.quitar} onClick={() => guardar((d) => ({ ...d, impuestos: d.impuestos.filter((_, j) => j !== i) }))}><Icono de="quitar" tam={16} /></button>}
            <Numero campo={`impuestos.${i}.importe`} sinEtiqueta ctx={ctx} valor={c.importe} alCambiar={(v) => impuesto(i, { importe: v })} />
          </div>
        ))}
        {!ctx.bloqueado && <button type="button" className="boton chico" onClick={() => guardar((d) => ({ ...d, impuestos: [...d.impuestos, { nombre: 'IVA', tasa: '16', importe: null, retenido: false }] }))}><Icono de="mas" tam={16} />{r.agregarImpuesto}</button>}
        <Numero campo="otrosCargos" ctx={ctx} valor={x.otrosCargos} alCambiar={poner('otrosCargos')} />
        <div className="gran-total"><Numero campo="total" ctx={ctx} valor={x.total} alCambiar={poner('total')} /></div>
      </section>
    </form>
  );
}

function Historial({ d }: { d: Detalle }) {
  const r = t.revisar;
  const bonito = (campo: string, v: string | null) => {
    if (v === null) return r.vacio;
    if (campo === 'revision') return t.revisiones[v] ?? v;
    if (campo === 'categoria') return decirCategoria(v);
    if (campo === 'tipo') return t.tipos[v] ?? v;
    return /^-?\d+(\.\d+)?$/.test(v) && /(importe|precio|total|descuento|Cargos)$/.test(campo) ? dinero(v) : v;
  };
  return (
    <details className="historial">
      <summary>{r.historial}{d.historial.length > 0 ? ` (${d.historial.length})` : ''}</summary>
      {d.historial.length === 0 ? <p className="tenue">{r.sinHistorial}</p> : (
        <ol>{[...d.historial].reverse().map((h, i) => <li key={i}><strong>{nombreCampo(h.campo)}</strong> {r.de_a(bonito(h.campo, h.antes), bonito(h.campo, h.despues))}{h.nota && <q>{h.nota}</q>}<time className="tenue" dateTime={h.creado}>{momento(h.creado)}</time></li>)}</ol>
      )}
      <h3 className="solo-teclado">{r.teclas}</h3>
      <dl className="solo-teclado teclas">{r.teclasLista.map(([k, que]) => <div key={k}><dt><kbd>{k}</kbd></dt><dd>{que}</dd></div>)}</dl>
    </details>
  );
}
