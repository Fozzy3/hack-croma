/**
 * Fondo de perspectiva: el pavimento y la bóveda de un claustro fugando al
 * centro, en líneas finas sobre negro. Avanza muy despacio hacia el punto de
 * fuga. ~30 fps, DPR ≤ 1.5, cuadro fijo con movimiento reducido.
 */
import { Renderer, Program, Mesh, Triangle } from 'ogl';

const vertex = /* glsl */ `#version 300 es
  in vec2 position;
  in vec2 uv;
  out vec2 vUv;
  void main() { vUv = uv; gl_Position = vec4(position, 0.0, 1.0); }
`;

const fragment = /* glsl */ `#version 300 es
  precision highp float;
  uniform vec2 uRes;
  uniform float uTime;
  uniform float uOrizzonte;
  uniform float uIntro;
  uniform vec2 uFuga;      // desplazamiento del punto de fuga (sigue al puntero)
  uniform float uViaggio;  // avance extra de la cámara (scroll)
  in vec2 vUv;
  out vec4 colore;

  float linea(float v, float grosor) {
    float d = abs(fract(v) - 0.5);
    float w = fwidth(v) * grosor;
    return smoothstep(0.5 - w, 0.5, d);
  }

  void main() {
    vec2 p = vUv;
    float aspetto = uRes.x / uRes.y;
    float oy = uOrizzonte + uFuga.y;
    float dy = p.y - oy;
    float lato = sign(dy);                                  // suelo (-) o bóveda (+)
    float h = max(abs(dy), 0.0015);
    float z = (lato < 0.0 ? 0.32 : 0.42) / h;               // profundidad
    float x = (p.x - 0.5 - uFuga.x) * aspetto * z;          // ancho en el mundo

    // Intro: la cámara entra rápido y frena (uIntro 0 → 1)
    float viaje = uTime * 0.12 + (1.0 - uIntro) * (1.0 - uIntro) * 6.0 + uViaggio;
    float fuga = linea(x * 1.6 + 0.5, 1.2);
    float trasversale = linea(z * 0.9 - viaje, 1.2);

    // Las líneas nacen en el punto de fuga y se abren hacia los bordes
    vec2 d = (p - vec2(0.5 + uFuga.x, oy)) * vec2(aspetto, 1.0);
    float apertura = smoothstep(uIntro * 1.4, uIntro * 1.4 - 0.25, length(d));

    float nebbia = smoothstep(0.0, 0.32, h) * (1.0 - smoothstep(0.35, 0.75, abs(p.x - 0.5 - uFuga.x)) * 0.5);
    vec3 cSuolo = vec3(0.78, 0.82, 0.86);   // grafito claro
    vec3 cVolta = vec3(0.55, 0.71, 0.85);   // lapislázuli claro
    vec3 tinta = lato < 0.0 ? cSuolo : cVolta;
    float i = max(fuga, trasversale) * nebbia * (lato < 0.0 ? 0.42 : 0.26) * apertura;

    // Ondas de luz que corren por el piso hacia el espectador
    float onda = pow(0.5 + 0.5 * sin(z * 0.45 - uTime * 1.4), 18.0) * step(lato, 0.0);
    float scia = max(fuga, trasversale) * onda * nebbia * apertura;

    // Horizonte en bermellón y un halo cálido en el punto de fuga
    float orizzonte = (1.0 - smoothstep(0.0, 1.5 / uRes.y, abs(dy))) * smoothstep(0.0, 0.6, uIntro);
    float alone = exp(-length(d) * 3.2) * (0.16 + (1.0 - uIntro) * 0.5);

    vec3 c = vec3(0.055);
    c = mix(c, tinta, i);
    c = mix(c, vec3(0.80, 0.26, 0.16), orizzonte * 0.7);
    c += vec3(0.12, 0.23, 0.42) * alone;    // halo ultramar
    c += vec3(0.55, 0.71, 0.85) * scia * 0.9; // la onda, en lapislázuli
    colore = vec4(c, 1.0);
  }
`;

export function avviaProspettiva(contenitore: HTMLElement): () => void {
  const fermo = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  let renderer: Renderer;
  try {
    renderer = new Renderer({ dpr: Math.min(window.devicePixelRatio, 1.5), webgl: 2 });
  } catch {
    return () => {};
  }
  const gl = renderer.gl;
  if (!gl || !(gl instanceof WebGL2RenderingContext)) return () => {};
  gl.canvas.setAttribute('aria-hidden', 'true');
  contenitore.append(gl.canvas);

  const program = new Program(gl, {
    vertex, fragment,
    uniforms: { uRes: { value: [1, 1] }, uTime: { value: 0 }, uOrizzonte: { value: 0.56 }, uIntro: { value: fermo ? 1 : 0 }, uFuga: { value: [0, 0] }, uViaggio: { value: 0 } },
  });
  const mesh = new Mesh(gl, { geometry: new Triangle(gl), program });

  const ridimensiona = () => {
    const { width, height } = contenitore.getBoundingClientRect();
    renderer.setSize(width, height);
    program.uniforms.uRes.value = [width, height];
  };
  const ro = new ResizeObserver(() => { ridimensiona(); if (fermo) renderer.render({ scene: mesh }); });
  ro.observe(contenitore);
  ridimensiona();

  // El punto de fuga sigue al puntero y el scroll empuja la cámara (sin capturar nada)
  const meta = { x: 0, y: 0, v: 0 };
  const ora = { x: 0, y: 0, v: 0 };
  const muovi = (e: PointerEvent) => { meta.x = (e.clientX / innerWidth - 0.5) * 0.14; meta.y = -(e.clientY / innerHeight - 0.5) * 0.07; };
  const scorri = () => { meta.v = scrollY / innerHeight * 2.2; };
  if (!fermo) { addEventListener('pointermove', muovi, { passive: true }); addEventListener('scroll', scorri, { passive: true }); }

  let raf = 0;
  let ultimo = 0;
  const t0 = performance.now();
  const ciclo = (t: number) => {
    raf = requestAnimationFrame(ciclo);
    if (t - ultimo < (t - t0 < 2600 ? 16 : 33)) return; // 60 fps durante la intro
    ultimo = t;
    const sec = (t - t0) / 1000;
    program.uniforms.uTime.value = sec;
    program.uniforms.uIntro.value = 1 - Math.pow(1 - Math.min(sec / 2.4, 1), 3);
    // sin puntero (táctil) el punto de fuga deriva solo, muy despacio
    const deriva = matchMedia('(hover: none)').matches;
    const tx = deriva ? Math.sin(sec * 0.25) * 0.05 : meta.x;
    const ty = deriva ? Math.cos(sec * 0.2) * 0.02 : meta.y;
    ora.x += (tx - ora.x) * 0.06; ora.y += (ty - ora.y) * 0.06; ora.v += (meta.v - ora.v) * 0.08;
    program.uniforms.uFuga.value = [ora.x, ora.y];
    program.uniforms.uViaggio.value = ora.v;
    renderer.render({ scene: mesh });
  };
  if (fermo) renderer.render({ scene: mesh });
  else raf = requestAnimationFrame(ciclo);

  return () => { cancelAnimationFrame(raf); ro.disconnect(); removeEventListener('pointermove', muovi); removeEventListener('scroll', scorri); gl.canvas.remove(); };
}
