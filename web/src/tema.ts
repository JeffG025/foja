import { useEffect, useState } from 'react';

type Tema = 'claro' | 'oscuro';
const CLAVE = 'foja-tema';
const sistema = matchMedia('(prefers-color-scheme: dark)');
const elegido = (): Tema | null => {
  try { const t = localStorage.getItem(CLAVE); return t === 'claro' || t === 'oscuro' ? t : null; } catch { return null; }
};

// Sigue al sistema hasta que la persona elige
export function useTema(): [Tema, () => void] {
  const [tema, setTema] = useState<Tema>(() => elegido() ?? (sistema.matches ? 'oscuro' : 'claro'));
  useEffect(() => {
    const seguir = () => { if (!elegido()) setTema(sistema.matches ? 'oscuro' : 'claro'); };
    sistema.addEventListener('change', seguir);
    return () => sistema.removeEventListener('change', seguir);
  }, []);
  if (document.documentElement.dataset.tema !== tema) document.documentElement.dataset.tema = tema;
  return [tema, () => {
    const otro = tema === 'claro' ? 'oscuro' : 'claro';
    try { localStorage.setItem(CLAVE, otro); } catch { /* sin permiso: dura hasta cerrar */ }
    setTema(otro);
  }];
}
