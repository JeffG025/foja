// Saca los datos de la demo de un servidor vacío y con clave de Gemini: node scripts/capturar-demo.mjs http://127.0.0.1:8096
import { copyFile, mkdir, readdir, readFile, rm, writeFile } from 'node:fs/promises';

const base = `${process.argv[2] ?? 'http://127.0.0.1:8096'}/api`;
const web = new URL('..', import.meta.url);
const pedir = async (ruta, opciones) => {
  const r = await fetch(base + ruta, opciones);
  if (!r.ok) throw new Error(`${ruta}: ${r.status}`);
  return r;
};
if ((await (await pedir('/documentos')).json()).length > 0) throw new Error('El servidor ya tiene documentos: usa uno vacío');
const { categorias, ia } = await (await pedir('/ajustes')).json();
if (ia.origen !== 'gemini') throw new Error('La demo enseña lecturas reales: falta la clave en .env');
await pedir('/ajustes/permiso-ia', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: '{"acepta":true}' });
await pedir('/ejemplos', { method: 'POST' });
// En esta factura Gemini confunde el día con el mes: así se ve un error real con su aviso
const conError = new FormData();
conError.append('archivos', new Blob([await readFile(new URL('../documentos/examen/limpio-10.pdf', web))]), '13-baking-wholesale.pdf');
await pedir('/documentos', { method: 'POST', body: conError });
let filas = [];
do {
  await new Promise((r) => setTimeout(r, 500));
  filas = await (await pedir('/documentos')).json();
} while (filas.some((f) => f.estado !== 'leido' && f.estado !== 'error'));

const paginas = new URL('public-demo/paginas/', web);
await mkdir(paginas, { recursive: true });
for (const viejo of await readdir(paginas)) await rm(new URL(viejo, paginas));
await copyFile(new URL('public/foja.svg', web), new URL('public-demo/foja.svg', web));
const documentos = [];
for (const f of filas.toSorted((a, b) => a.id - b.id)) {
  const d = await (await pedir(`/documentos/${f.id}`)).json();
  if (d.estado !== 'leido') throw new Error(`${d.nombre}: ${d.motivo}`);
  documentos.push(d);
  for (let n = 1; n <= d.paginas; n++) await writeFile(new URL(`${d.id}-${n}.jpg`, paginas), Buffer.from(await (await pedir(`/documentos/${d.id}/paginas/${n}`)).arrayBuffer()));
}
const precision = await (await pedir('/precision')).json();
await writeFile(new URL('src/demo/datos.json', web), `${JSON.stringify({ categorias, precision, documentos })}\n`);
console.log(`${documentos.length} documentos guardados`);
