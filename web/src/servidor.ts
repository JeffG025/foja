import { Falla } from './falla.ts';
import type { Ajustes, Datos, Detalle, Fila, Gastos, Parte, Precision, Recibido } from './tipos.ts';

export const DEMO = false;

async function pedir<T>(ruta: string, metodo = 'GET', cuerpo?: unknown): Promise<T> {
  let r: Response;
  try {
    r = await fetch(`/api${ruta}`, cuerpo instanceof FormData ? { method: metodo, body: cuerpo }
      : { method: metodo, headers: cuerpo === undefined ? {} : { 'Content-Type': 'application/json' }, body: cuerpo === undefined ? null : JSON.stringify(cuerpo) });
  } catch { throw new Falla('sin-servidor'); }
  if (!r.ok) {
    const e = await r.json().catch(() => null) as { codigo?: string } | null;
    throw new Falla(e?.codigo ?? (r.status >= 500 ? 'sin-servidor' : 'inesperado'));
  }
  return (r.status === 204 ? undefined : await r.json()) as T;
}

export const listar = () => pedir<Fila[]>('/documentos');
export const ver = (id: number) => pedir<Detalle>(`/documentos/${id}`);
export const borrar = (id: number) => pedir<void>(`/documentos/${id}`, 'DELETE');
export const releer = (id: number) => pedir<Detalle>(`/documentos/${id}/releer`, 'POST');
export const corregir = (id: number, datos: Datos, categoria: string | null) => pedir<Detalle>(`/documentos/${id}/factura`, 'PUT', { datos, categoria });
export const decidir = (id: number, decision: string, nota: string | null) => pedir<Detalle>(`/documentos/${id}/revision`, 'POST', { decision, nota });
export const ejemplos = () => pedir<Recibido[]>('/ejemplos', 'POST');
export const subir = (archivos: File[]) => {
  const cuerpo = new FormData();
  archivos.forEach((a) => cuerpo.append('archivos', a, a.name));
  return pedir<Recibido[]>('/documentos', 'POST', cuerpo);
};
export const pagina = (id: number, numero: number) => `/api/documentos/${id}/paginas/${numero}`;

export const ajustes = () => pedir<Ajustes>('/ajustes');
export const guardarAjustes = (negocio: Parte, categorias: string[]) => pedir<Ajustes>('/ajustes', 'PUT', { negocio, categorias });
export const permitirIA = (acepta: boolean) => pedir<Ajustes>('/ajustes/permiso-ia', 'POST', { acepta });
export const gastos = (desde: string | null) => pedir<Gastos>(`/gastos${desde ? `?desde=${desde}` : ''}`);
export const precision = () => pedir<Precision>('/precision');

export const exportar = async (formato: 'xlsx' | 'csv', todas: boolean, idioma: string) => {
  const enlace = document.createElement('a');
  enlace.href = `/api/exportar/${formato}?todas=${todas}&idioma=${idioma}`;
  enlace.download = '';
  enlace.click();
};
