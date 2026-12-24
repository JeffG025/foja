import { useEffect, useRef, useState, type DragEvent } from 'react';
import { Cargando, Problema } from '../componentes/Estado.tsx';
import { Icono } from '../componentes/Icono.tsx';
import { Menu } from '../componentes/Menu.tsx';
import { decir } from '../componentes/Mensaje.tsx';
import { useCarga } from '../componentes/useCarga.ts';
import { Falla } from '../falla.ts';
import { dinero, fecha } from '../formato.ts';
import { ajustes as pedirAjustes, DEMO, ejemplos, exportar, listar, permitirIA, subir } from '../servidor.ts';
import { decirFalla, idioma, t } from '../textos.ts';
import type { Fila, Recibido } from '../tipos.ts';

type Filtro = 'por_revisar' | 'aprobada' | 'rechazada' | 'todas';
const FILTROS: Filtro[] = ['por_revisar', 'aprobada', 'rechazada', 'todas'];
const guardado = { filtro: 'por_revisar' as Filtro, busca: '' };
const simple = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase();
const entra = (f: Fila, filtro: Filtro) => filtro === 'todas' || (filtro === 'por_revisar' ? f.revision === null || f.revision === 'por_revisar' : f.revision === filtro);

export function Documentos() {
  const { datos: filas, falla, cargar } = useCarga(listar, []);
  const ajustes = useCarga(pedirAjustes, []);
  const [filtro, setFiltro] = useState<Filtro>(guardado.filtro);
  const [busca, setBusca] = useState(guardado.busca);
  const [ocupado, setOcupado] = useState<string | null>(null);
  const [encima, setEncima] = useState(false);
  const elegir = useRef<HTMLInputElement>(null);
  const tomar = useRef<HTMLInputElement>(null);

  const pendientes = filas?.some((f) => f.estado === 'en_espera' || f.estado === 'leyendo') ?? false;
  useEffect(() => {
    if (!pendientes) return;
    const reloj = setInterval(() => { if (!document.hidden) void cargar(); }, 1500);
    return () => clearInterval(reloj);
  }, [pendientes, cargar]);

  const recibir = async (trabajo: Promise<Recibido[]>, mensaje: string) => {
    setOcupado(mensaje);
    try {
      const lista = await trabajo;
      const nuevos = lista.filter((r) => r.id !== null && !r.repetido).length;
      const repetidos = lista.filter((r) => r.repetido).length;
      const malos = lista.filter((r) => r.codigo !== null);
      const partes = [nuevos > 0 && t.documentos.recibidos(nuevos), repetidos > 0 && t.documentos.repetidos(repetidos)].filter(Boolean);
      if (partes.length > 0) decir(partes.join(' '));
      malos.slice(0, 3).forEach((r) => decir(t.documentos.noRecibido(r.nombre, decirFalla(r.codigo!)), true));
      if (nuevos > 0) { setFiltro('por_revisar'); guardado.filtro = 'por_revisar'; }
    } catch (e) { decir(decirFalla(e instanceof Falla ? e.codigo : 'inesperado'), true); }
    setOcupado(null);
    await cargar();
  };
  const mandar = (archivos: FileList | null) => {
    const lista = [...(archivos ?? [])];
    if (lista.length === 0) return;
    if (DEMO) { decir(t.demo.noDisponible); return; }
    if (lista.length > 20) { decir(t.documentos.demasiados, true); return; }
    if (lista.some((a) => a.size > 10 * 1024 * 1024)) { decir(decirFalla('archivo-grande'), true); return; }
    void recibir(subir(lista), t.documentos.subiendo(lista.length));
  };
  const soltar = (e: DragEvent) => { e.preventDefault(); setEncima(false); if (ocupado === null) mandar(e.dataTransfer.files); };

  if (filas === null) return falla ? <Problema codigo={falla} alReintentar={() => void cargar()} /> : <Cargando />;

  const sinPermiso = filas.filter((f) => f.motivo === 'falta-permiso').length;
  // Lo que detiene la fila detiene a todos: se dice una sola vez
  const freno = filas.find((f) => f.estado === 'en_espera' && f.motivo !== null && f.motivo !== 'falta-permiso')?.motivo;
  const palabras = simple(busca).split(/\s+/).filter(Boolean);
  const vistas = filas.filter((f) => entra(f, filtro)).filter((f) => { const texto = simple(`${f.proveedor ?? ''} ${f.folio ?? ''} ${f.nombre}`); return palabras.every((p) => texto.includes(p)); });
  const d = t.documentos;

  return (
    <div className="pagina" onDragOver={(e) => { e.preventDefault(); setEncima(true); }} onDragLeave={(e) => { if (!e.currentTarget.contains(e.relatedTarget as Node)) setEncima(false); }} onDrop={soltar}>
      <h1>{d.titulo}</h1>
      <section className={`soltar${encima ? ' encima' : ''}${filas.length === 0 ? ' grande' : ''}`} aria-busy={ocupado !== null}>
        <div><p className="soltar-titulo">{ocupado ?? d.soltar}</p><p className="tenue">{d.soltarDetalle}</p></div>
        <div className="acciones">
          <button type="button" className="boton solo-movil" disabled={ocupado !== null} onClick={() => tomar.current?.click()}><Icono de="foto" />{d.foto}</button>
          <button type="button" className="boton principal" disabled={ocupado !== null} onClick={() => elegir.current?.click()}><Icono de="subir" />{d.elegir}</button>
        </div>
        <input ref={elegir} type="file" hidden multiple accept=".pdf,.xml,.jpg,.jpeg,.png,application/pdf,text/xml,image/jpeg,image/png" onChange={(e) => { mandar(e.target.files); e.target.value = ''; }} />
        <input ref={tomar} type="file" hidden accept="image/jpeg,image/png" capture="environment" onChange={(e) => { mandar(e.target.files); e.target.value = ''; }} />
      </section>

      {!DEMO && ajustes.datos?.ia.origen === 'simulador' && <p className="nota">{d.simulador} <a href="#/ajustes">{d.simuladorMas}</a></p>}
      {sinPermiso > 0 && (
        <section className="permiso">
          <h2>{t.permiso.titulo(sinPermiso)}</h2>
          <p>{t.permiso.detalle}</p>
          <button type="button" className="boton principal" onClick={() => void permitirIA(true).then(cargar, (e: Falla) => decir(decirFalla(e.codigo), true))}>{t.permiso.aceptar}</button>
        </section>
      )}
      {freno && <p className="nota" role="status">{decirFalla(freno)}</p>}

      {filas.length === 0 ? (
        <div className="vacio">
          <h2>{d.vacio}</h2>
          <p>{d.vacioDetalle}</p>
          <button type="button" className="boton" disabled={ocupado !== null} onClick={() => void recibir(ejemplos(), d.cargandoEjemplos)}>{d.ejemplos}</button>
        </div>
      ) : (
        <>
          <div className="barra">
            <div className="opciones" role="group" aria-label={d.columnas.estado}>
              {FILTROS.map((f) => (
                <button key={f} type="button" aria-pressed={f === filtro} onClick={() => { setFiltro(f); guardado.filtro = f; }}>{d.filtros[f]} <span className="cuenta">{filas.filter((x) => entra(x, f)).length}</span></button>
              ))}
            </div>
            <input type="search" className="buscar" value={busca} placeholder={d.buscar} aria-label={d.buscar} onChange={(e) => { setBusca(e.target.value); guardado.busca = e.target.value; }} />
            <Menu boton={<><Icono de="bajar" />{d.exportar}</>}>
              {([false, true] as const).map((todas) => (
                <div key={String(todas)} role="group" aria-label={todas ? d.todasLasFacturas : d.soloAprobadas}>
                  <p>{todas ? d.todasLasFacturas : d.soloAprobadas}</p>
                  {!DEMO && <button type="button" onClick={() => void exportar('xlsx', todas, idioma)}>{d.excel}</button>}
                  <button type="button" onClick={() => void exportar('csv', todas, idioma)}>{d.csv}</button>
                </div>
              ))}
            </Menu>
          </div>
          {vistas.length === 0 ? <p className="vacio">{palabras.length > 0 ? d.sinResultados : d.filtroVacio[filtro]}</p> : (
            <table className="lista">
              <thead><tr><th>{d.columnas.proveedor}</th><th>{d.columnas.fecha}</th><th>{d.columnas.folio}</th><th className="cifra">{d.columnas.total}</th><th>{d.columnas.estado}</th></tr></thead>
              <tbody>{vistas.map((f) => <Renglon key={f.id} f={f} />)}</tbody>
            </table>
          )}
        </>
      )}
    </div>
  );
}

function Renglon({ f }: { f: Fila }) {
  const nombre = f.proveedor ?? (f.estado === 'leido' ? t.documentos.sinNombre : f.nombre);
  return (
    <tr onClick={(e) => { if (!(e.target as HTMLElement).closest('a')) location.hash = `#/documentos/${f.id}`; }}>
      <td className="c-nombre"><a href={`#/documentos/${f.id}`}>{nombre}</a><span className="tenue">{f.clase && f.clase !== 'factura' ? `${t.tipos[f.clase] ?? f.clase}, ` : ''}{f.nombre}</span></td>
      <td className="c-fecha">{fecha(f.fecha)}</td>
      <td className="c-folio">{f.folio}</td>
      <td className="c-total cifra">{f.total === null ? '' : <>{f.clase === 'nota_credito' ? '−' : ''}{dinero(f.total)} <span className="tenue">{f.moneda}</span></>}</td>
      <td className="c-estado"><Marca f={f} /></td>
    </tr>
  );
}

function Marca({ f }: { f: Fila }) {
  const d = t.documentos;
  if (f.estado === 'leyendo') return <span className="marca-estado">{d.leyendo}</span>;
  if (f.estado === 'en_espera') return <span className="marca-estado">{d.enEspera}</span>;
  if (f.estado === 'error') return <span className="marca-estado mal"><Icono de="mal" tam={16} />{d.noLeido}</span>;
  if (f.revision === 'aprobada') return <span className="marca-estado bien"><Icono de="bien" tam={16} />{d.aprobada}</span>;
  if (f.revision === 'rechazada' || f.revision === 'apartada') return <span className="marca-estado">{d[f.revision]}</span>;
  if (f.errores > 0) return <span className="marca-estado mal"><Icono de="mal" tam={16} />{d.errores(f.errores)}{f.dudas > 0 ? `, ${d.dudas(f.dudas)}` : ''}</span>;
  if (f.dudas > 0) return <span className="marca-estado duda"><Icono de="duda" tam={16} />{d.dudas(f.dudas)}</span>;
  return <span className="marca-estado bien"><Icono de="bien" tam={16} />{d.cuadra}</span>;
}
