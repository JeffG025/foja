import { EN } from './textos/en.ts';
import { ES, type Textos } from './textos/es.ts';
import { dinero, fecha } from './formato.ts';
import type { Aviso } from './tipos.ts';

export type Idioma = 'es' | 'en';
const CLAVE = 'foja-idioma';
const inicial = (): Idioma => {
  try { const g = localStorage.getItem(CLAVE); if (g === 'es' || g === 'en') return g; } catch { /* decide el navegador */ }
  return navigator.language.toLowerCase().startsWith('es') ? 'es' : 'en';
};
export let idioma: Idioma = inicial();
export let t: Textos = idioma === 'es' ? ES : EN;
document.documentElement.lang = idioma;

export function ponerIdioma(i: Idioma) {
  idioma = i;
  t = i === 'es' ? ES : EN;
  document.documentElement.lang = i;
  try { localStorage.setItem(CLAVE, i); } catch { /* sin permiso: dura hasta cerrar */ }
}

export const decirFalla = (codigo: string): string => t.fallas[codigo] ?? t.fallas.inesperado!;
export const decirCategoria = (c: string | null): string => (c === null ? t.sinCategoria : t.categorias[c] ?? c);
export function decirAviso(a: Aviso): string {
  const datos = { ...a.datos };
  for (const k of ['esperado', 'leido', 'diferencia']) if (datos[k] !== undefined) datos[k] = dinero(datos[k]);
  // Con el mes en letras no se confunde 08/05 con 05/08
  for (const k of ['esperada', 'leida']) if (datos[k] !== undefined) datos[k] = fecha(datos[k]);
  return t.avisos[a.codigo]?.(datos, nombreCampo(a.campo)) ?? a.codigo;
}

// "conceptos.2.importe" se lee como "importe del renglón 3"
export function nombreCampo(campo: string): string {
  const [grupo, n, parte] = campo.split('.');
  if (parte !== undefined && (grupo === 'conceptos' || grupo === 'impuestos')) return t.deRenglon(grupo, t.campos[parte === 'nombre' ? parte : `${grupo}.${parte}`] ?? parte, Number(n) + 1);
  return t.campos[campo] ?? campo;
}
