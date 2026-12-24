import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { comprobar, dec, dosDecimales } from '../src/demo/comprobar.ts';
import type { Aviso, Datos } from '../src/tipos.ts';

const { hoy, casos } = JSON.parse(readFileSync(new URL('casos.json', import.meta.url), 'utf8')) as { hoy: string; casos: { datos: Datos; avisos: Aviso[] }[] };

test('la demo avisa lo mismo que el servidor', () => {
  assert.ok(casos.length > 300);
  const distintos = new Set(casos.flatMap((c) => c.avisos.map((a) => a.codigo)));
  assert.ok(distintos.size >= 10, `solo ${distintos.size} avisos distintos en los casos`);
  casos.forEach((c, i) => assert.deepEqual(comprobar(c.datos, hoy), c.avisos, `caso ${i}`));
});

test('el dinero no pierde centavos', () => {
  assert.equal(dosDecimales(dec('0.1') + dec('0.2')), '0.30');
  assert.equal(dosDecimales(dec('1.005')), '1.01');
  assert.equal(dosDecimales(dec('-2.345')), '-2.35');
});
