/**
 * FIORINO · Affresco: velo de sfumato sobre la obra (OGL).
 * - El velo es ruido fractal con dominio deformado (domain warping, Inigo Quilez):
 *   f(p + 4·fbm(p + 4·fbm(p))). Deriva muy despacio, como humo.
 * - El cursor disipa el velo. Lo disipado vive en una máscara persistente
 *   (ping-pong de render targets) cuyo borde también sigue el ruido, y se cierra
 *   de nuevo poco a poco.
 * - Los colores del velo salen de los pigmentos del tema activo (Notte / Carta).
 */
import { Renderer, Program, Mesh, Triangle, Texture, RenderTarget, Vec2, Vec3 } from 'ogl';

const vertex = /* glsl */ `
  attribute vec2 uv;
  attribute vec2 position;
  varying vec2 vUv;
  void main() { vUv = uv; gl_Position = vec4(position, 0.0, 1.0); }
`;

const rumore = /* glsl */ `
  float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
  float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), u.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), u.x), u.y);
  }
  const mat2 R = mat2(0.8, 0.6, -0.6, 0.8);
  float fbm(vec2 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) { v += a * noise(p); p = R * p * 2.02; a *= 0.5; }
    return v;
  }
`;

/** Máscara: lo disipado se acumula y el velo vuelve muy despacio */
const maskFragment = /* glsl */ `
  precision highp float;
  uniform sampler2D tPrev;
  uniform vec2 uMouse;
  uniform vec2 uPrevMouse;
  uniform float uAspect;
  uniform float uActive;
  uniform float uTime;
  varying vec2 vUv;
  ${rumore}
  float segmento(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a, ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-5), 0.0, 1.0);
    return length(pa - ba * h);
  }
  void main() {
    vec2 k = vec2(uAspect, 1.0);
    float d = segmento(vUv * k, uPrevMouse * k, uMouse * k);
    // borde irregular, como humo que se aparta
    d += (fbm(vUv * k * 5.0 + uTime * 0.05) - 0.5) * 0.09;
    float soffio = smoothstep(0.17, 0.02, d) * uActive * 0.22;
    float prev = texture2D(tPrev, vUv).r;
    gl_FragColor = vec4(vec3(clamp(prev + soffio - 0.0018, 0.0, 1.0)), 1.0);
  }
`;

const fragment = /* glsl */ `
  precision highp float;
  uniform sampler2D tMap;
  uniform sampler2D tMask;
  uniform vec2 uRes;
  uniform vec2 uImg;
  uniform float uTime;
  uniform float uVelo;
  uniform vec3 uOmbra;
  uniform vec3 uLuce;
  varying vec2 vUv;
  ${rumore}

  vec2 cover(vec2 uv) {
    float rs = uRes.x / uRes.y, ri = uImg.x / uImg.y;
    vec2 s = rs > ri ? vec2(1.0, ri / rs) : vec2(rs / ri, 1.0);
    return (uv - 0.5) * s + 0.5;
  }

  void main() {
    vec3 opera = texture2D(tMap, cover(vUv)).rgb;

    // Domain warping: el velo
    vec2 p = vUv * vec2(uRes.x / uRes.y, 1.0) * 2.2;
    float t = uTime * 0.035;
    vec2 q = vec2(fbm(p + t), fbm(p + vec2(5.2, 1.3) - t));
    vec2 r = vec2(fbm(p + 4.0 * q + vec2(1.7, 9.2) + t), fbm(p + 4.0 * q + vec2(8.3, 2.8)));
    float f = fbm(p + 4.0 * r);

    vec3 velo = mix(uOmbra, uLuce, smoothstep(0.25, 0.95, f));
    velo = mix(velo, uLuce, 0.25 * length(q));

    // densidad del velo: casi opaco, pero deja intuir la obra donde el humo es fino
    float densita = mix(0.7, 0.97, smoothstep(0.3, 0.8, f)) * uVelo;
    float aperto = smoothstep(0.0, 1.0, texture2D(tMask, vUv).r);
    gl_FragColor = vec4(mix(opera, velo, densita * (1.0 - aperto)), 1.0);
  }
`;

export interface Affresco {
  setVelo(v: number): void;
  get velo(): number;
  distruggi(): void;
}

const hexARgb = (hex: string) => {
  const h = hex.trim().replace('#', '');
  return [0, 2, 4].map((i) => parseInt(h.slice(i, i + 2), 16) / 255) as [number, number, number];
};

export function creaAffresco(contenitore: HTMLElement, src: string, imgSize: [number, number], fermo = false): Affresco | null {
  const renderer = new Renderer({ dpr: Math.min(window.devicePixelRatio, 1.5), antialias: false });
  const gl = renderer.gl;
  if (!gl) return null;
  gl.canvas.classList.add('affresco__tela');
  contenitore.append(gl.canvas);

  const geometria = new Triangle(gl);
  const texture = new Texture(gl, { generateMipmaps: false, minFilter: gl.LINEAR });
  const img = new Image();
  img.decoding = 'async';
  img.onload = () => { texture.image = img; contenitore.classList.add('is-pronto'); };
  img.src = src;

  const MASK = 512;
  let rtA = new RenderTarget(gl, { width: MASK, height: MASK, depth: false });
  let rtB = new RenderTarget(gl, { width: MASK, height: MASK, depth: false });

  const mouse = new Vec2(0.5, 0.5);
  const mouseLiscio = new Vec2(0.5, 0.5);
  const mousePrec = new Vec2(0.5, 0.5);

  const maskProg = new Program(gl, {
    vertex, fragment: maskFragment,
    uniforms: {
      tPrev: { value: rtA.texture },
      uMouse: { value: mouseLiscio },
      uPrevMouse: { value: mousePrec },
      uAspect: { value: 1 },
      uActive: { value: 0 },
      uTime: { value: 0 },
    },
  });
  const maskMesh = new Mesh(gl, { geometry: geometria, program: maskProg });

  const ombra = new Vec3();
  const luce = new Vec3();
  const prog = new Program(gl, {
    vertex, fragment,
    uniforms: {
      tMap: { value: texture },
      tMask: { value: rtA.texture },
      uRes: { value: new Vec2(1, 1) },
      uImg: { value: new Vec2(imgSize[0], imgSize[1]) },
      uTime: { value: 0 },
      uVelo: { value: 1 },
      uOmbra: { value: ombra },
      uLuce: { value: luce },
    },
  });
  const mesh = new Mesh(gl, { geometry: geometria, program: prog });

  // Colores del velo desde los pigmentos del tema activo
  const leggiTema = () => {
    const cs = getComputedStyle(document.documentElement);
    const carta = document.documentElement.dataset.tema === 'carta';
    ombra.set(...hexARgb(cs.getPropertyValue(carta ? '--pigmento-pergamena' : '--pigmento-nero-avorio')));
    luce.set(...hexARgb(cs.getPropertyValue(carta ? '--pigmento-carta' : '--pigmento-bistro')));
  };
  leggiTema();
  const mo = new MutationObserver(leggiTema);
  mo.observe(document.documentElement, { attributes: true, attributeFilter: ['data-tema'] });

  const ridimensiona = () => {
    const { width, height } = contenitore.getBoundingClientRect();
    renderer.setSize(width, height);
    prog.uniforms.uRes.value.set(width, height);
    maskProg.uniforms.uAspect.value = width / height;
  };
  const ro = new ResizeObserver(ridimensiona);
  ro.observe(contenitore);
  ridimensiona();

  let dentro = false;
  const muovi = (e: PointerEvent) => {
    const r = contenitore.getBoundingClientRect();
    mouse.set((e.clientX - r.left) / r.width, 1 - (e.clientY - r.top) / r.height);
    if (!dentro) { mouseLiscio.copy(mouse); mousePrec.copy(mouse); }
    dentro = true;
  };
  const esci = () => { dentro = false; };
  contenitore.addEventListener('pointermove', muovi);
  contenitore.addEventListener('pointerleave', esci);

  let visibile = true;
  let raf = 0;
  const io = new IntersectionObserver(([e]) => {
    visibile = e.isIntersecting;
    cancelAnimationFrame(raf);
    if (visibile) raf = requestAnimationFrame(ciclo);
  });
  io.observe(contenitore);

  const t0 = performance.now();
  function ciclo(t: number) {
    if (!visibile) return;
    raf = requestAnimationFrame(ciclo);
    const tempo = fermo ? 0 : (t - t0) / 1000;
    mousePrec.copy(mouseLiscio);
    mouseLiscio.lerp(mouse, 0.12);

    maskProg.uniforms.tPrev.value = rtA.texture;
    maskProg.uniforms.uActive.value = dentro ? 1 : 0;
    maskProg.uniforms.uTime.value = tempo;
    renderer.render({ scene: maskMesh, target: rtB });
    [rtA, rtB] = [rtB, rtA];

    prog.uniforms.tMask.value = rtA.texture;
    prog.uniforms.uTime.value = tempo;
    renderer.render({ scene: mesh });
  }

  return {
    setVelo: (v) => { prog.uniforms.uVelo.value = v; },
    get velo() { return prog.uniforms.uVelo.value as number; },
    distruggi: () => {
      cancelAnimationFrame(raf); ro.disconnect(); io.disconnect(); mo.disconnect();
      contenitore.removeEventListener('pointermove', muovi);
      contenitore.removeEventListener('pointerleave', esci);
      gl.getExtension('WEBGL_lose_context')?.loseContext();
      gl.canvas.remove();
    },
  };
}
