import { Falla } from '../falla.ts';
import type { Ajustes, Aviso, Datos, Detalle, Fila, Gastos, Grupo, Parte, Precision, Recibido } from '../tipos.ts';
import { decirCategoria, t } from '../textos.ts';
import { comprobar, dec, dosDecimales, esGasto } from './comprobar.ts';
import guardado from './datos.json';

// Reemplaza al servidor en la demo: mismas funciones, datos en memoria
export const DEMO = true;

const originales = guardado.documentos as unknown as Detalle[];
const copia = <T>(x: T): T => structuredClone(x);
let docs: Detalle[] = [];
let negocio: Parte = { nombre: null, idFiscal: null };
let categorias: string[] = guardado.categorias;
const recordadas = new Map<string, string>();

const dos = (n: number) => String(n).padStart(2, '0');
const hoy = () => { const d = new Date(); return `${d.getFullYear()}-${dos(d.getMonth() + 1)}-${dos(d.getDate())}`; };
const simple = (s: string | null) => (s ?? '').normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().replace(/[^a-z0-9]/g, '');
const clave = (p: Parte) => p.idFiscal ?? simple(p.nombre);
const mayuscula = (s: string) => s.charAt(0).toUpperCase() + s.slice(1);
const corto = (s: string | null) => (s === null || !s.includes('.') ? s : s.replace(/0+$/, '').replace(/\.$/, ''));
// La misma espera breve de un servidor cercano
const responder = <T>(hacer: () => T): Promise<T> => new Promise((bien, mal) => setTimeout(() => { try { bien(copia(hacer())); } catch (e) { mal(e); } }, 60));

function buscar(id: number): Detalle {
  const d = docs.find((x) => x.id === id);
  if (!d) throw new Falla('no-existe');
  return d;
}

function repetida(d: Detalle): Aviso[] {
  const rango = (x: Detalle) => x.id + (x.tipo === 'xml' ? 0 : 1e9);
  const otra = docs.filter((x) => x.id !== d.id && x.datos && x.revision !== 'rechazada' && x.revision !== 'apartada' && rango(x) < rango(d)).find((x) => {
    const [a, b] = [d.datos!, x.datos!];
    if (a.uuid && a.uuid === b.uuid) return true;
    if (a.folio === null || a.total === null || a.folio !== b.folio || dec(a.total) !== dec(b.total)) return false;
    if (a.proveedor.idFiscal && b.proveedor.idFiscal) return a.proveedor.idFiscal === b.proveedor.idFiscal;
    return simple(a.proveedor.nombre) !== '' && simple(a.proveedor.nombre) === simple(b.proveedor.nombre);
  });
  return otra ? [{ codigo: 'duplicado', campo: 'folio', gravedad: 'error', datos: { documento: String(otra.id), nombre: otra.nombre } }] : [];
}

function ajena(d: Datos): Aviso[] {
  const { nombre, idFiscal } = d.receptor;
  const otroFiscal = negocio.idFiscal !== null && idFiscal !== null && negocio.idFiscal !== idFiscal;
  const otroNombre = (negocio.idFiscal === null || idFiscal === null) && negocio.nombre !== null && nombre !== null && simple(negocio.nombre) !== simple(nombre);
  return otroFiscal || otroNombre ? [{ codigo: 'receptor-ajeno', campo: otroFiscal ? 'receptor.idFiscal' : 'receptor.nombre', gravedad: 'duda', datos: {} }] : [];
}

const revisarTodo = () => docs.forEach((d) => { if (d.datos) d.avisos = [...comprobar(d.datos, hoy()), ...(esGasto(d.datos) ? [...repetida(d), ...ajena(d.datos)] : [])]; });

function plano(d: Datos): Map<string, string | null> {
  const m = new Map<string, string | null>([
    ['tipo', d.tipo], ['proveedor.nombre', d.proveedor.nombre], ['proveedor.idFiscal', d.proveedor.idFiscal], ['receptor.nombre', d.receptor.nombre], ['receptor.idFiscal', d.receptor.idFiscal],
    ['folio', d.folio], ['uuid', d.uuid], ['fecha', d.fecha], ['moneda', d.moneda], ['subtotal', corto(d.subtotal)], ['descuento', corto(d.descuento)], ['otrosCargos', corto(d.otrosCargos)], ['total', corto(d.total)],
  ]);
  d.conceptos.forEach((c, i) => { m.set(`conceptos.${i}.descripcion`, c.descripcion); for (const k of ['cantidad', 'precio', 'importe'] as const) m.set(`conceptos.${i}.${k}`, corto(c[k])); });
  d.impuestos.forEach((c, i) => { m.set(`impuestos.${i}.nombre`, c.nombre); m.set(`impuestos.${i}.tasa`, corto(c.tasa)); m.set(`impuestos.${i}.importe`, corto(c.importe)); m.set(`impuestos.${i}.retenido`, String(c.retenido)); });
  return m;
}
const apuntar = (d: Detalle, campo: string, antes: string | null, despues: string | null, nota: string | null = null) => d.historial.push({ campo, antes, despues, nota, creado: new Date().toISOString() });

export const listar = () => responder((): Fila[] => [...docs].sort((a, b) => b.id - a.id).map((d) => ({
  id: d.id, nombre: d.nombre, tipo: d.tipo, paginas: d.paginas, estado: d.estado, motivo: d.motivo, creado: d.creado, clase: d.datos?.tipo ?? null, proveedor: d.datos?.proveedor.nombre ?? null,
  folio: d.datos?.folio ?? null, fecha: d.datos?.fecha ?? null, moneda: d.datos?.moneda ?? null, total: d.datos?.total ?? null, categoria: d.categoria, revision: d.revision,
  errores: d.avisos.filter((a) => a.gravedad === 'error').length, dudas: d.avisos.filter((a) => a.gravedad === 'duda').length,
})));
export const ver = (id: number) => responder(() => buscar(id));
export const borrar = (id: number) => responder(() => { buscar(id); docs = docs.filter((d) => d.id !== id); revisarTodo(); });
export const releer = (id: number) => responder(() => {
  const d = buscar(id);
  const original = originales.find((x) => x.id === id)!;
  Object.assign(d, copia(original), { categoria: recordadas.get(clave(original.datos!.proveedor)) ?? null });
  revisarTodo();
  return d;
});

export const corregir = (id: number, datos: Datos, categoria: string | null) => responder(() => {
  const d = buscar(id);
  if (d.revision !== 'por_revisar') throw new Falla('no-editable');
  const [antes, despues] = [plano(d.datos!), plano(datos)];
  for (const campo of new Set([...antes.keys(), ...despues.keys()])) if ((antes.get(campo) ?? null) !== (despues.get(campo) ?? null)) apuntar(d, campo, antes.get(campo) ?? null, despues.get(campo) ?? null);
  if (categoria !== d.categoria) apuntar(d, 'categoria', d.categoria, categoria);
  // Si cambia el número de renglones, las marcas de la hoja ya no corresponden
  if (datos.conceptos.length !== d.datos!.conceptos.length) d.lugares = Object.fromEntries(Object.entries(d.lugares).filter(([k]) => !k.startsWith('conceptos.')));
  if (datos.impuestos.length !== d.datos!.impuestos.length) d.lugares = Object.fromEntries(Object.entries(d.lugares).filter(([k]) => !k.startsWith('impuestos.')));
  d.datos = copia(datos);
  d.categoria = categoria;
  revisarTodo();
  return d;
});

function resolver(id: number, decision: string, nota: string | null): Detalle {
  const d = buscar(id);
  if (d.revision === 'apartada') throw new Falla('decision-invalida');
  if (d.revision === decision) return d;
  if (decision === 'aprobada') {
    if (d.avisos.some((a) => a.gravedad === 'error') && !nota?.trim()) throw new Falla('falta-motivo');
    if (!d.datos?.total || !d.datos.moneda || !d.datos.fecha) throw new Falla('faltan-datos');
    if (d.categoria) {
      const de = clave(d.datos.proveedor);
      recordadas.set(de, d.categoria);
      docs.forEach((x) => { if (x.revision === 'por_revisar' && x.id !== id && x.categoria === null && x.datos && clave(x.datos.proveedor) === de) x.categoria = d.categoria; });
    }
  }
  apuntar(d, 'revision', d.revision, decision, nota?.trim() || null);
  d.revision = decision as Detalle['revision'];
  revisarTodo();
  return d;
}
export const decidir = (id: number, decision: string, nota: string | null) => responder(() => resolver(id, decision, nota));

export const subir = (_: File[]): Promise<Recibido[]> => Promise.reject(new Falla('inesperado'));
export const ejemplos = () => responder((): Recibido[] => { empezar(); return docs.map((d) => ({ nombre: d.nombre, id: d.id, repetido: false, codigo: null })); });
export const pagina = (id: number, numero: number) => `./paginas/${id}-${numero}.jpg`;

export const ajustes = () => responder((): Ajustes => ({ negocio, categorias, ia: { origen: 'simulador', modelo: '', permiso: false, usadas: 0, porDia: 0 } }));
export const guardarAjustes = (n: Parte, c: string[]) => { negocio = { nombre: n.nombre?.trim() || null, idFiscal: n.idFiscal?.trim().toUpperCase() || null }; categorias = [...c]; revisarTodo(); return ajustes(); };
export const permitirIA = (_: boolean) => ajustes();

export const gastos = (desde: string | null) => responder((): Gastos => {
  const listas = docs.filter((d) => d.revision === 'aprobada' && (desde === null || d.datos!.fecha! >= desde));
  const valor = (d: Detalle) => (d.datos!.tipo === 'nota_credito' ? -dec(d.datos!.total) : dec(d.datos!.total));
  const juntar = (de: Detalle[], por: (d: Detalle) => string | null, nombre = por): Grupo[] => {
    const m = new Map<string | null, Detalle[]>();
    de.forEach((d) => m.set(por(d), [...(m.get(por(d)) ?? []), d]));
    return [...m.values()].map((g) => ({ nombre: nombre(g[0]!), total: dosDecimales(g.reduce((s, d) => s + valor(d), 0n)), facturas: g.length }));
  };
  const mayor = (a: Grupo, b: Grupo) => Number(b.total) - Number(a.total);
  const monedas = [...new Set(listas.map((d) => d.datos!.moneda!))].map((moneda) => {
    const de = listas.filter((d) => d.datos!.moneda === moneda);
    return {
      moneda, total: dosDecimales(de.reduce((s, d) => s + valor(d), 0n)), facturas: de.length,
      meses: juntar(de, (d) => d.datos!.fecha!.slice(0, 7)).sort((a, b) => a.nombre!.localeCompare(b.nombre!)),
      categorias: juntar(de, (d) => d.categoria).sort(mayor),
      proveedores: juntar(de, (d) => clave(d.datos!.proveedor), (d) => d.datos!.proveedor.nombre).sort(mayor).slice(0, 10),
    };
  });
  return { monedas: monedas.sort((a, b) => b.facturas - a.facturas), porRevisar: docs.filter((d) => d.revision === 'por_revisar').length };
});

export const precision = () => responder(() => guardado.precision as unknown as Precision);

export const exportar = async (_formato: 'xlsx' | 'csv', todas: boolean, idioma: string) => {
  const titulos = idioma === 'en' ? 'Id,Status,Date,Supplier,Tax ID,Number,Category,Currency,Subtotal,Total,File' : 'Id,Estado,Fecha,Proveedor,RFC o tax ID,Folio,Categoría,Moneda,Subtotal,Total,Archivo';
  const celda = (v: string | null) => { let s = v ?? ''; if (/^[=+\-@\t\r]/.test(s) && !/^-?\d+(\.\d+)?$/.test(s)) s = `'${s}`; return /[",\r\n]/.test(s) ? `"${s.replaceAll('"', '""')}"` : s; };
  const filas = docs.filter((d) => d.datos && d.revision !== 'apartada' && (todas || d.revision === 'aprobada')).map((d) => {
    const x = d.datos!;
    const signo = (v: string | null) => (v === null ? null : dosDecimales(x.tipo === 'nota_credito' ? -dec(v) : dec(v)));
    return [String(d.id), mayuscula(t.revisiones[d.revision!] ?? ''), x.fecha, x.proveedor.nombre, x.proveedor.idFiscal, x.folio, d.categoria && decirCategoria(d.categoria), x.moneda, signo(x.subtotal), signo(x.total), d.nombre].map(celda).join(',');
  });
  const url = URL.createObjectURL(new Blob([`\uFEFF${[titulos, ...filas].join('\r\n')}\r\n`], { type: 'text/csv;charset=utf-8' }));
  const enlace = document.createElement('a');
  enlace.href = url;
  enlace.download = 'foja-demo.csv';
  enlace.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
};

// Empieza con algunas ya aprobadas para que Gastos tenga qué mostrar
const APROBADAS: Record<string, string> = { '02-empaques.pdf': 'empaque', '03-honorarios.pdf': 'honorarios', '04-hosting.pdf': 'servicios', '05-equipment.pdf': 'equipo', '08-gasolina.jpg': 'transporte', '10-papeleria.jpg': 'oficina', '12-insumos-dos-paginas.pdf': 'equipo' };
function empezar() {
  docs = copia(originales);
  revisarTodo();
  for (const d of docs) {
    const categoria = APROBADAS[d.nombre];
    if (!categoria) continue;
    apuntar(d, 'categoria', null, categoria);
    d.categoria = categoria;
    resolver(d.id, 'aprobada', null);
  }
}
empezar();
