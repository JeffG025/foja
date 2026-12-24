import { useId, useRef, useState, type KeyboardEvent, type ReactNode } from 'react';
import { dinero, leerNumero, numero } from '../formato.ts';
import { decirAviso, nombreCampo, t } from '../textos.ts';
import type { Aviso } from '../tipos.ts';
import { Icono } from './Icono.tsx';

export interface Contexto { avisos: Aviso[]; bloqueado: boolean; alEnfocar: (campo: string) => void; alSiguiente: (desde: string) => void }
interface Base { campo: string; ctx: Contexto; etiqueta?: string; sinEtiqueta?: boolean }

const delCampo = (ctx: Contexto, campo: string) => ctx.avisos.filter((a) => a.campo === campo);

export function Notas({ avisos, id }: { avisos: Aviso[]; id?: string }) {
  if (avisos.length === 0) return null;
  return <div className="notas" id={id}>{avisos.map((a) => <p key={a.codigo} className={a.gravedad}><Icono de={a.gravedad === 'error' ? 'mal' : 'duda'} tam={15} />{decirAviso(a)}</p>)}</div>;
}

function Marco({ campo, ctx, etiqueta, sinEtiqueta, malo, children }: Base & { malo?: string | null; children: (p: { id: string; 'aria-describedby': string | undefined; 'aria-invalid': boolean; 'aria-label': string | undefined; 'data-campo': string; onFocus: () => void }) => ReactNode }) {
  const id = useId();
  const avisos = delCampo(ctx, campo);
  const grave = avisos.some((a) => a.gravedad === 'error') ? 'error' : avisos.length > 0 ? 'duda' : '';
  const nombre = etiqueta ?? nombreCampo(campo);
  return (
    <div className={`campo ${malo ? 'error' : grave}`}>
      {!sinEtiqueta && <label htmlFor={id}>{nombre}</label>}
      {children({ id, 'aria-describedby': avisos.length > 0 || malo ? `${id}-n` : undefined, 'aria-invalid': grave === 'error' || !!malo, 'aria-label': sinEtiqueta ? nombre : undefined, 'data-campo': campo, onFocus: () => ctx.alEnfocar(campo) })}
      {malo ? <div className="notas" id={`${id}-n`}><p className="error"><Icono de="mal" tam={15} />{malo}</p></div> : <Notas avisos={avisos} id={`${id}-n`} />}
    </div>
  );
}

// Guarda al salir; Enter guarda y sigue; Esc deja el campo como estaba
function useBorrador(valor: string, guardar: (texto: string) => boolean, { ctx, campo }: Base) {
  const [borrador, setBorrador] = useState<string | null>(null);
  const cancelado = useRef(false);
  return {
    texto: borrador ?? valor,
    props: {
      value: borrador ?? valor,
      onChange: (e: { target: { value: string } }) => setBorrador(e.target.value),
      onBlur: () => {
        if (cancelado.current || borrador === null || borrador === valor) { cancelado.current = false; setBorrador(null); return; }
        if (guardar(borrador)) setBorrador(null);
      },
      onKeyDown: (e: KeyboardEvent<HTMLInputElement>) => {
        if (e.key === 'Escape') { cancelado.current = true; e.currentTarget.blur(); }
        if (e.key === 'Enter') { e.preventDefault(); e.currentTarget.blur(); ctx.alSiguiente(campo); }
      },
    },
  };
}

export function Texto({ valor, alCambiar, tipo = 'text', ...base }: Base & { valor: string | null; tipo?: 'text' | 'date'; alCambiar: (v: string | null) => void }) {
  const { props } = useBorrador(valor ?? '', (s) => { alCambiar(s.trim() === '' ? null : s.trim()); return true; }, base);
  return <Marco {...base}>{(p) => <input {...p} {...props} type={tipo} maxLength={300} autoComplete="off" spellCheck={false} readOnly={base.ctx.bloqueado} />}</Marco>;
}

export function Numero({ valor, alCambiar, plano, ...base }: Base & { valor: string | null; plano?: boolean; alCambiar: (v: string | null) => void }) {
  const [malo, setMalo] = useState(false);
  const mostrado = plano ? numero(valor) : dinero(valor);
  const { props } = useBorrador(mostrado, (s) => {
    const n = leerNumero(s);
    setMalo(n === undefined);
    if (n === undefined) return false;
    if (n !== valor) alCambiar(n);
    return true;
  }, base);
  return <Marco {...base} malo={malo ? t.revisar.numeroMalo : null}>{(p) => <input {...p} {...props} className="cifra" inputMode="decimal" autoComplete="off" readOnly={base.ctx.bloqueado} onFocus={(e) => { p.onFocus(); e.target.select(); }} />}</Marco>;
}

export function Eleccion({ valor, opciones, alCambiar, ...base }: Base & { valor: string | null; opciones: [string, string][]; alCambiar: (v: string | null) => void }) {
  return (
    <Marco {...base}>{(p) => (
      <select {...p} value={valor ?? ''} disabled={base.ctx.bloqueado} onChange={(e) => alCambiar(e.target.value === '' ? null : e.target.value)}>
        {!opciones.some(([v]) => v === valor) && <option value="">{t.revisar.opcion}</option>}
        {opciones.map(([v, texto]) => <option key={v} value={v}>{texto}</option>)}
      </select>
    )}</Marco>
  );
}
