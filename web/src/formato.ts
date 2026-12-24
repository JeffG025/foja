import { idioma } from './textos.ts';

const local = () => (idioma === 'es' ? 'es-MX' : 'en-US');

// Pone comas de miles sin pasar por un número de punto flotante
export function numero(valor: string | null): string {
  if (valor === null) return '';
  const [entero = '0', decimal] = valor.replace('-', '').split('.');
  return (valor.startsWith('-') ? '−' : '') + entero.replace(/\B(?=(\d{3})+(?!\d))/g, ',') + (decimal ? `.${decimal}` : '');
}
export const dinero = (valor: string | null): string => {
  if (valor === null) return '';
  const [entero, decimal = ''] = valor.split('.');
  return numero(`${entero}.${decimal.padEnd(2, '0')}`);
};
// Acepta "$1,250.5" y devuelve "1250.5"; undefined si no es un número
export function leerNumero(texto: string): string | null | undefined {
  const limpio = texto.replace(/[$,\s]/g, '').replace('−', '-');
  if (limpio === '') return null;
  return /^-?\d{1,12}(\.\d{1,6})?$/.test(limpio) ? limpio : undefined;
}
export const fecha = (iso: string | null): string => (iso === null ? '' : new Intl.DateTimeFormat(local(), { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' }).format(new Date(`${iso}T00:00:00Z`)));
export const momento = (iso: string): string => new Intl.DateTimeFormat(local(), { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(iso));
export const mes = (aaaaMm: string, largo = false): string => new Intl.DateTimeFormat(local(), { month: largo ? 'long' : 'short', year: largo ? 'numeric' : undefined, timeZone: 'UTC' }).format(new Date(`${aaaaMm}-01T00:00:00Z`)).replace('.', '');
// 100 % solo si no hubo ningún fallo
export const porciento = (bien: number, de: number): string => (de === 0 ? '—' : `${(bien === de ? 100 : Math.min(99.9, Math.round(1000 * bien / de) / 10)).toLocaleString(local())} %`);
// "folio, total y fecha"; las siglas se quedan en mayúsculas
export const enLista = (nombres: string[]): string => new Intl.ListFormat(local(), { type: 'conjunction' }).format(nombres.map((x) => (/^\p{Lu}\p{Ll}/u.test(x) ? x[0]!.toLowerCase() + x.slice(1) : x)));
