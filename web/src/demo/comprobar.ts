import type { Aviso, Datos, Impuesto } from '../tipos.ts';

// Las mismas reglas del servidor (Comprobador.java), para la demo sin servidor. pruebas/paridad.prueba.ts las compara
const CIFRAS = 12;
const UNO = 10n ** BigInt(CIFRAS);
const CENTAVO = UNO / 100n;
const MEDIO = UNO / 200n;
const RFC = /^[A-ZÑ&]{3,4}[0-9]{2}(0[1-9]|1[012])(0[1-9]|[12][0-9]|3[01])[A-Z0-9]{2}[0-9A]$/;

// El dinero se calcula con enteros: con números de JavaScript 0.1 + 0.2 no da 0.3
export function dec(valor: string | null): bigint {
  if (valor === null) return 0n;
  const [entero = '0', decimal = ''] = valor.replace('-', '').split('.');
  const n = BigInt(entero + decimal.padEnd(CIFRAS, '0').slice(0, CIFRAS));
  return valor.startsWith('-') ? -n : n;
}
const abs = (n: bigint) => (n < 0n ? -n : n);
function redondear(n: bigint, entre: bigint): bigint {
  const q = (abs(n) * 2n + entre) / (entre * 2n);
  return n < 0n ? -q : q;
}
export function dosDecimales(n: bigint): string {
  const c = redondear(n, CENTAVO);
  const s = abs(c).toString().padStart(3, '0');
  return `${c < 0n ? '-' : ''}${s.slice(0, -2)}.${s.slice(-2)}`;
}
const lejos = (a: bigint, b: bigint, margen: bigint) => abs(a - b) > margen;
const margen = (sumandos: number) => CENTAVO + MEDIO * BigInt(sumandos);
const vacio = (s: string | null) => s === null || s.trim() === '';
const trasladados = (i: Impuesto[]) => i.filter((x) => !x.retenido).reduce((s, x) => s + dec(x.importe), 0n);
const diferencia = (esperado: bigint, leido: bigint) => {
  const redondo = dec(dosDecimales(esperado));
  return { esperado: dosDecimales(redondo), leido: dosDecimales(leido), diferencia: dosDecimales(abs(leido - redondo)) };
};
export const esGasto = (d: Datos) => !['pago', 'nomina', 'traslado'].includes(d.tipo);

export function comprobar(d: Datos, hoy: string): Aviso[] {
  if (!esGasto(d)) return [{ codigo: 'no-es-gasto', campo: 'tipo', gravedad: 'nota', datos: {} }];
  const avisos: Aviso[] = [];
  const error = (codigo: string, campo: string, datos: Record<string, string> = {}) => avisos.push({ codigo, campo, gravedad: 'error', datos });
  const duda = (codigo: string, campo: string, datos: Record<string, string> = {}) => avisos.push({ codigo, campo, gravedad: 'duda', datos });

  if (vacio(d.proveedor.nombre)) error('falta-campo', 'proveedor.nombre');
  if (d.fecha === null) error('falta-campo', 'fecha');
  if (d.total === null) error('falta-campo', 'total');
  if (vacio(d.moneda)) error('falta-campo', 'moneda');
  if (vacio(d.folio) && d.tipo !== 'ticket') duda('falta-campo', 'folio');
  if (d.conceptos.length === 0) duda('falta-campo', 'conceptos');

  d.conceptos.forEach((c, i) => {
    const campo = `conceptos.${i}.importe`;
    if (c.importe === null) duda('falta-campo', campo);
    else if (c.cantidad !== null && c.precio !== null) {
      const esperado = dec(c.cantidad) * dec(c.precio) / UNO;
      const porPieza = abs(dec(c.cantidad)) / 200n;
      const m = porPieza > CENTAVO ? porPieza : CENTAVO;
      if (lejos(esperado, dec(c.importe), m) && lejos(esperado - dec(c.descuento), dec(c.importe), m)) error('renglon-no-cuadra', campo, diferencia(esperado, dec(c.importe)));
    }
  });

  if (d.conceptos.length > 0 && d.conceptos.every((c) => c.importe !== null)) {
    const suma = d.conceptos.reduce((s, c) => s + dec(c.importe), 0n);
    const m = margen(d.conceptos.length);
    const meta = d.subtotal ?? d.total;
    const conImpuesto = dec(d.subtotal) + trasladados(d.impuestos);
    if (meta !== null && lejos(suma, dec(meta), m) && (d.subtotal === null || lejos(suma, conImpuesto, m))) error('conceptos-no-suman', d.subtotal !== null ? 'subtotal' : 'total', diferencia(suma, dec(meta)));
  }

  if (d.subtotal !== null) {
    const otros = trasladados(d.impuestos);
    d.impuestos.forEach((x, i) => {
      const campo = `impuestos.${i}.importe`;
      if (x.importe === null) duda('falta-campo', campo);
      else if (x.tasa !== null) {
        const base = dec(d.subtotal) + otros - (x.retenido ? 0n : dec(x.importe));
        const maximo = redondear(base * dec(x.tasa), 100n * UNO * 10n ** 6n) * 10n ** 6n + CENTAVO;
        if (dec(x.importe) > maximo) error('impuesto-excede', campo, diferencia(maximo - CENTAVO, dec(x.importe)));
      }
    });
    if (d.total !== null) {
      const esperado = d.impuestos.reduce((s, x) => (x.retenido ? s - dec(x.importe) : s + dec(x.importe)), dec(d.subtotal) - dec(d.descuento) + dec(d.otrosCargos));
      if (lejos(esperado, dec(d.total), margen(d.impuestos.length))) error('total-no-cuadra', 'total', diferencia(esperado, dec(d.total)));
    }
  }

  if (d.moneda === 'MXN' || !vacio(d.uuid)) {
    if (!vacio(d.proveedor.idFiscal) && !RFC.test(d.proveedor.idFiscal!)) error('rfc-formato', 'proveedor.idFiscal');
    if (!vacio(d.receptor.idFiscal) && !RFC.test(d.receptor.idFiscal!)) error('rfc-formato', 'receptor.idFiscal');
  }

  if (d.fecha !== null) {
    if (d.fecha > mover(hoy, 0, 1)) error('fecha-futura', 'fecha');
    else if (d.fecha < mover(hoy, -5, 0)) duda('fecha-antigua', 'fecha');
    const mexicana = d.moneda === 'MXN' || !vacio(d.uuid) || (d.proveedor.idFiscal !== null && RFC.test(d.proveedor.idFiscal));
    const impresa = leerFecha(d.fechaImpresa, mexicana);
    if (impresa && impresa.fecha !== d.fecha) duda(impresa.ambigua ? 'fecha-ambigua' : 'fecha-distinta', 'fecha', { impresa: d.fechaImpresa!, leida: d.fecha, esperada: impresa.fecha });
  }
  return avisos;
}

function mover(hoy: string, anios: number, dias: number): string {
  const [a, m, d] = hoy.split('-').map(Number) as [number, number, number];
  const ultimo = new Date(Date.UTC(a + anios, m, 0)).getUTCDate();
  return new Date(Date.UTC(a + anios, m - 1, Math.min(d, ultimo) + dias)).toISOString().slice(0, 10);
}

const MESES = ['ene jan', 'feb', 'mar', 'abr apr', 'may', 'jun', 'jul', 'ago aug', 'sep', 'oct', 'nov', 'dic dec'];
const mes = (nombre: string) => MESES.findIndex((m) => m.includes(nombre.toLowerCase().slice(0, 3))) + 1;
function armar(a: number, m: number, d: number, ambigua = false) {
  const f = new Date(Date.UTC(a, m - 1, d));
  return f.getUTCMonth() === m - 1 && f.getUTCDate() === d ? { fecha: f.toISOString().slice(0, 10), ambigua } : null;
}
export function leerFecha(texto: string | null, diaPrimero: boolean): { fecha: string; ambigua: boolean } | null {
  if (texto === null) return null;
  let m = /\b(\d{4})[-/](\d{1,2})[-/](\d{1,2})/.exec(texto);
  if (m) return armar(Number(m[1]), Number(m[2]), Number(m[3]));
  m = /\b(\d{1,2})[-/.](\d{1,2})[-/.](\d{4}|\d{2})\b/.exec(texto);
  if (m) {
    const [a, b, y] = [Number(m[1]), Number(m[2]), Number(m[3])];
    const anio = y < 100 ? 2000 + y : y;
    const ambigua = a <= 12 && b <= 12 && a !== b;
    const dia = ambigua ? diaPrimero : a > 12 || (b <= 12 && diaPrimero);
    return dia ? armar(anio, b, a, ambigua) : armar(anio, a, b, ambigua);
  }
  m = /\b(\d{1,2})[\s/-]+(?:de\s+)?(\p{L}{3,})\.?[\s/-]+(?:de\s+|del\s+)?(\d{4})/u.exec(texto);
  if (m) return armar(Number(m[3]), mes(m[2]!), Number(m[1]));
  m = /(\p{L}{3,})\.?\s+(\d{1,2})(?:st|nd|rd|th)?,?\s+(\d{4})/u.exec(texto);
  return m ? armar(Number(m[3]), mes(m[1]!), Number(m[2])) : null;
}
