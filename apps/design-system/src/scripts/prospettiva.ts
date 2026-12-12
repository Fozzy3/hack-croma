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
    float dy = p.y - uOrizzonte;
    float lato = sign(dy);                 // suelo (-) o bóveda (+)
    float h = max(abs(dy), 0.0015);
    float z = (lato < 0.0 ? 0.32 : 0.42) / h;               // profundidad
    float x = (p.x - 0.5) * aspetto * z;                   // ancho en el mundo

    // líneas que fugan (longitudinales) y transversales que avanzan
    float fuga = linea(x * 1.6 + 0.5, 1.2);
    float trasversale = linea(z * 0.9 - uTime * 0.12, 1.2);
    float l = max(fuga, trasversale);

    // se apaga hacia el horizonte y hacia los bordes
    float nebbia = smoothstep(0.0, 0.32, h) * (1.0 - smoothstep(0.35, 0.75, abs(p.x - 0.5)) * 0.5);
    float i = l * nebbia * (lato < 0.0 ? 0.34 : 0.18);

    // horizonte: una sola línea, más clara
    i += (1.0 - smoothstep(0.0, 1.5 / uRes.y, abs(dy))) * 0.28;

    vec3 c = mix(vec3(0.055), vec3(0.62, 0.67, 0.72), i);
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
    uniforms: { uRes: { value: [1, 1] }, uTime: { value: 0 }, uOrizzonte: { value: 0.56 } },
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

  let raf = 0;
  let ultimo = 0;
  const t0 = performance.now();
  const ciclo = (t: number) => {
    raf = requestAnimationFrame(ciclo);
    if (t - ultimo < 33) return;
    ultimo = t;
    program.uniforms.uTime.value = (t - t0) / 1000;
    renderer.render({ scene: mesh });
  };
  if (fermo) renderer.render({ scene: mesh });
  else raf = requestAnimationFrame(ciclo);

  return () => { cancelAnimationFrame(raf); ro.disconnect(); gl.canvas.remove(); };
}
