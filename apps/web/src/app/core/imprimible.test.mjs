// node --test src/app/core/imprimible.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { markdownAHtml } from './imprimible.ts';

test('el expediente se convierte en títulos, tablas y listas', () => {
  const html = markdownAHtml('# Expediente\n\n| Campo | Valor |\n|---|---|\n| Regla | `F1` y a\\|b |\n\n- **uno**\n- dos\n');
  assert.match(html, /<h1>Expediente<\/h1>/);
  assert.match(html, /<th scope="col">Campo<\/th>/);
  assert.match(html, /<td><code>F1<\/code> y a\|b<\/td>/);
  assert.match(html, /<ul><li><strong>uno<\/strong><\/li><li>dos<\/li><\/ul>/);
});

test('el texto que viene de los datos no mete HTML', () => {
  const html = markdownAHtml('Hola <script>alert(1)</script> [x](javascript:alert(1))\n```\n<b>\n```');
  assert.doesNotMatch(html, /<script>|<b>|href="javascript/);
  assert.match(html, /&lt;script&gt;/);
});
