// node --test src/app/features/radar/hoja-qr.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';

import { hojaQr } from './hoja-qr.ts';

const enlaces = { asignacionId: 1, web: 'https://kupo.lumak.co/confirmar/abc', telegram: null };
const LIMPIO = '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 2 2"><rect x="0" y="0" width="1" height="1"/></svg>';

test('el SVG de un QR limpio se incrusta', () => {
  assert.ok(hojaQr(LIMPIO, enlaces, 'Tanques en Cali').includes(LIMPIO));
});

test('un SVG con script, manejadores o enlaces no se incrusta', () => {
  for (const malo of [
    '<svg><script>alert(1)</script></svg>',
    '<svg onload=alert(1)></svg>',
    '<svg onload = alert(1)></svg>',
    '<svg\tonload\n=\n"alert(1)"></svg>',
    '<svg><a xlink:href="javascript:alert(1)"><rect/></a></svg>',
    '<svg><a href = "https://evil.com"><rect/></a></svg>',
    '<svg><foreignObject><iframe src="https://evil.com"></iframe></foreignObject></svg>',
    '<svg><image href="https://evil.com/p.png"/></svg>',
    '<svg><use xlink:href="#x"/></svg>',
    '<img src=x onerror=alert(1)>',
  ]) {
    const html = hojaQr(malo, enlaces, 'x');
    assert.ok(!html.includes(malo), malo);
    assert.doesNotMatch(html, /<script|onload|onerror|foreignObject/i, malo);
  }
});

test('lo que viene de los datos no mete HTML en la hoja', () => {
  const html = hojaQr(LIMPIO, { ...enlaces, web: 'https://x/"><script>alert(1)</script>', telegram: '<img src=x onerror=alert(1)>' },
    '<script>alert(1)</script> "tanques"');
  assert.doesNotMatch(html, /<script>|<img/);
  assert.match(html, /&lt;script&gt;alert\(1\)&lt;\/script&gt; &quot;tanques&quot;/);
});
