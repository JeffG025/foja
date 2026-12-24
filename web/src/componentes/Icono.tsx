const TRAZOS = {
  mal: 'M12 7v6M12 16.5v.01M12 3l9.5 17h-19z',
  duda: 'M9.5 9.5a2.5 2.5 0 1 1 3.6 2.2c-.8.4-1.1.9-1.1 1.8M12 16.5v.01M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z',
  bien: 'M5 12.5l4.5 4.5L19 7.5',
  quitar: 'M6 6l12 12M18 6L6 18',
  mas: 'M12 5v14M5 12h14',
  menos: 'M5 12h14',
  izquierda: 'M14.5 5.5L8 12l6.5 6.5',
  derecha: 'M9.5 5.5L16 12l-6.5 6.5',
  puntos: 'M12 5.5v.01M12 12v.01M12 18.5v.01',
  subir: 'M12 16V5M7.5 9.5L12 5l4.5 4.5M4.5 16v3h15v-3',
  bajar: 'M12 5v11M7.5 11.5L12 16l4.5-4.5M4.5 19h15',
  foto: 'M4 8h3.5L9 5.5h6L16.5 8H20v11H4zM12 10a3 3 0 1 0 0 6.500 3 3 0 0 0 0-6.500z',
  sol: 'M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8zM12 2.500v2M12 19.500v2M2.500 12h2M19.500 12h2M5.300 5.300l1.400 1.400M17.300 17.300l1.400 1.400M18.700 5.300l-1.400 1.400M6.700 17.300l-1.400 1.400',
  luna: 'M19.500 14.500A8 8 0 0 1 9.500 4.500a8 8 0 1 0 10 10z',
} as const;

export const Icono = ({ de, tam = 18 }: { de: keyof typeof TRAZOS; tam?: number }) => (
  <svg className="icono" width={tam} height={tam} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth={de === 'puntos' ? 3 : 1.8} strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={TRAZOS[de]} /></svg>
);
