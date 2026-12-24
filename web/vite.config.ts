import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

export default defineConfig(({ mode }) => ({
  plugins: [react()],
  // La demo se publica en una subcarpeta, por eso las rutas son relativas
  base: mode === 'demo' ? './' : '/',
  publicDir: mode === 'demo' ? 'public-demo' : 'public',
  build: { outDir: mode === 'demo' ? 'dist-demo' : 'dist' },
  resolve: mode === 'demo' ? { alias: [{ find: /^\.\.?\/servidor\.ts$/, replacement: new URL('./src/demo/servidor.ts', import.meta.url).pathname.replace(/^\/([A-Z]:)/i, '$1') }] } : {},
  server: { proxy: { '/api': `http://127.0.0.1:${8095}` } },
}));
