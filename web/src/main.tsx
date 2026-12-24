import '@fontsource-variable/archivo/wdth.css';
import { createRoot } from 'react-dom/client';
import { App } from './App.tsx';
import './estilos.css';

createRoot(document.getElementById('raiz')!).render(<App />);
