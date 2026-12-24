// Levanta el servidor y la web juntos: node iniciar.mjs
import { spawn, spawnSync } from 'node:child_process';
import { existsSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const raiz = dirname(fileURLToPath(import.meta.url));
const windows = process.platform === 'win32';
const vite = join(raiz, 'web', 'node_modules', 'vite', 'bin', 'vite.js');
if (!existsSync(vite)) {
  console.error('Falta instalar la web: cd web && pnpm install');
  process.exit(1);
}
const hijos = [
  windows ? spawn('cmd', ['/c', '.\\mvnw.cmd', '-B', '-q', 'spring-boot:run'], { cwd: join(raiz, 'servidor'), stdio: 'inherit' })
    : spawn('./mvnw', ['-B', '-q', 'spring-boot:run'], { cwd: join(raiz, 'servidor'), stdio: 'inherit' }),
  spawn(process.execPath, [vite, '--port', '5210', '--strictPort'], { cwd: join(raiz, 'web'), stdio: 'inherit' }),
];

let cerrando = false;
function cerrar(codigo = 0) {
  if (cerrando) return;
  cerrando = true;
  for (const h of hijos) {
    if (h.exitCode !== null) continue;
    // En Windows hay que cerrar también lo que abrió cada uno
    if (windows) spawnSync('taskkill', ['/pid', String(h.pid), '/T', '/F'], { stdio: 'ignore' });
    else h.kill('SIGTERM');
  }
  process.exit(codigo);
}
hijos.forEach((h) => h.on('exit', (codigo) => cerrar(codigo ?? 1)));
process.on('SIGINT', () => cerrar());
process.on('SIGTERM', () => cerrar());
