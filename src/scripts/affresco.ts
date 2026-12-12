/**
 * CROMA · Affresco: shader de «restauración» con OGL.
 * - La obra aparece envejecida: barniz amarillento y craquelado procedural (Voronoi).
 * - El cursor actúa como el hisopo del restaurador: limpia el barniz y deja la zona
 *   restaurada en una máscara persistente (ping-pong de render targets) que vuelve
 *   a envejecer poco a poco.
 * - Al pasar el cursor, el pigmento se ondula levemente, como si estuviera húmedo.
 */
import { Renderer, Program, Mesh, Triangle, Texture, RenderTarget, Vec2 } from 'ogl';

const vertex = /* glsl */ `
  attribute vec2 uv;
  attribute vec2 position;
  varying vec2 vUv;
  void main() { vUv = uv; gl_Position = vec4(position, 0.0, 1.0); }
`;

/** Máscara persistente: lo limpiado se acumula y se desvanece lentamente */
const maskFragment = /* glsl */ `
  precision highp float;
  uniform sampler2D tPrev;
  uniform vec2 uMouse;
  uniform vec2 uPrevMouse;
  uniform float uAspect;
  uniform float uActive;
  uniform float uRadius;
  uniform float uDecay;
  varying vec2 vUv;

  float segmento(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a, ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-5), 0.0, 1.0);
    return length(pa - ba * h);
  }

  void main() {
    vec2 k = vec2(uAspect, 1.0);
    float d = segmento(vUv * k, uPrevMouse * k, uMouse * k);
    float pennello = smoothstep(uRadius, uRadius * 0.15, d) * uActive;
    float prev = texture2D(tPrev, vUv).r - uDecay;
    gl_FragColor = vec4(vec3(max(prev, pennello)), 1.0);
  }
`;

const fragment = /* glsl */ `
  precision highp float;
  uniform sampler2D tMap;
  uniform sampler2D tMask;
  uniform vec2 uRes;
  uniform vec2 uImg;
  uniform vec2 uMouse;
  uniform float uHover;
  uniform float uTime;
  uniform float uAge;
  uniform float uOnde;
  varying vec2 vUv;

  vec2 hash2(vec2 p) {
    p = vec2(dot(p, vec2(127.1, 311.7)), dot(p, vec2(269.5, 183.3)));
    return fract(sin(p) * 43758.5453);
  }
  float hash(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }

  // Bordes de Voronoi (F2 - F1): la red de grietas de una pintura vieja
  float craquelure(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    float f1 = 8.0, f2 = 8.0;
    for (int y = -1; y <= 1; y++)
    for (int x = -1; x <= 1; x++) {
      vec2 g = vec2(float(x), float(y));
      vec2 o = hash2(i + g);
      float d = length(g + o - f);
      if (d < f1) { f2 = f1; f1 = d; } else if (d < f2) { f2 = d; }
    }
    return 1.0 - smoothstep(0.0, 0.03, f2 - f1);
  }

  // object-fit: cover en UV
  vec2 cover(vec2 uv) {
    float rs = uRes.x / uRes.y, ri = uImg.x / uImg.y;
    vec2 s = rs > ri ? vec2(1.0, ri / rs) : vec2(rs / ri, 1.0);
    return (uv - 0.5) * s + 0.5;
  }

  void main() {
    vec2 uv = vUv;
    vec2 k = vec2(uRes.x / uRes.y, 1.0);

    // Ondulación de pigmento húmedo alrededor del cursor
    vec2 dir = (uv - uMouse) * k;
    float dist = length(dir);
    float onda = sin(dist * 38.0 - uTime * 3.2) * exp(-dist * 7.0) * uHover * uOnde;
    uv += normalize(dir + 1e-5) * onda * 0.012;

    vec2 iuv = cover(uv);
    vec3 fresco = texture2D(tMap, iuv).rgb;

    // Envejecimiento: barniz oxidado + craquelado + manchas
    float lum = dot(fresco, vec3(0.299, 0.587, 0.114));
    vec3 barniz = mix(fresco, vec3(lum) * vec3(1.08, 0.88, 0.58), 0.62) * 0.78;
    vec2 pc = iuv * vec2(uImg.x / uImg.y, 1.0) * 34.0;
    pc += vec2(hash(floor(pc * 0.5)), hash(floor(pc * 0.5) + 7.0)) * 0.3;
    float crepa = max(craquelure(pc) * 0.8, craquelure(pc * 2.7 + 4.0) * 0.45);
    float macchia = smoothstep(0.55, 1.0, hash(floor(iuv * 9.0)) * 0.6 + hash(floor(iuv * 31.0)) * 0.4);
    vec3 vecchio = barniz * (1.0 - crepa * 0.3) * (1.0 - macchia * 0.12);

    float pulito = texture2D(tMask, vUv).r;
    pulito = smoothstep(0.0, 1.0, pulito);
    float pulizia = max(pulito, 1.0 - uAge);
    vec3 col = mix(vecchio, fresco, pulizia);

    // Borde dorado tenue en el frente de limpieza
    float fronte = smoothstep(0.08, 0.35, pulito) * (1.0 - smoothstep(0.35, 0.7, pulito)) * uAge;
    col += vec3(0.72, 0.58, 0.35) * fronte * 0.18;

    // Viñeta y grano
    float v = smoothstep(1.15, 0.35, length((vUv - 0.5) * vec2(1.25, 1.0)));
    col *= mix(0.55, 1.0, v);
    col += (hash(vUv * uRes + uTime) - 0.5) * 0.035;

    gl_FragColor = vec4(col, 1.0);
  }
`;

export interface Affresco {
  setAge(v: number): void;
  setOnde(v: boolean): void;
  get age(): number;
  distruggi(): void;
}

export function creaAffresco(contenitore: HTMLElement, src: string, imgSize: [number, number]): Affresco | null {
  const renderer = new Renderer({ dpr: Math.min(window.devicePixelRatio, 2), antialias: false });
  const gl = renderer.gl;
  if (!gl) return null;
  gl.clearColor(0.055, 0.047, 0.04, 1);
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
      uRadius: { value: 0.09 },
      uDecay: { value: 0.0016 },
    },
  });
  const maskMesh = new Mesh(gl, { geometry: geometria, program: maskProg });

  const prog = new Program(gl, {
    vertex, fragment,
    uniforms: {
      tMap: { value: texture },
      tMask: { value: rtA.texture },
      uRes: { value: new Vec2(1, 1) },
      uImg: { value: new Vec2(imgSize[0], imgSize[1]) },
      uMouse: { value: mouseLiscio },
      uHover: { value: 0 },
      uTime: { value: 0 },
      uAge: { value: 1 },
      uOnde: { value: 1 },
    },
  });
  const mesh = new Mesh(gl, { geometry: geometria, program: prog });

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
  let hover = 0;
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
  const io = new IntersectionObserver(([e]) => { visibile = e.isIntersecting; if (visibile) raf = requestAnimationFrame(ciclo); });
  io.observe(contenitore);

  let raf = 0;
  const t0 = performance.now();
  function ciclo(t: number) {
    if (!visibile) return;
    raf = requestAnimationFrame(ciclo);
    mousePrec.copy(mouseLiscio);
    mouseLiscio.lerp(mouse, 0.18);
    hover += ((dentro ? 1 : 0) - hover) * 0.06;

    // 1) máscara: lee A, escribe B, intercambia
    maskProg.uniforms.tPrev.value = rtA.texture;
    maskProg.uniforms.uActive.value = dentro ? 1 : 0;
    renderer.render({ scene: maskMesh, target: rtB });
    [rtA, rtB] = [rtB, rtA];

    // 2) obra
    prog.uniforms.tMask.value = rtA.texture;
    prog.uniforms.uHover.value = hover;
    prog.uniforms.uTime.value = (t - t0) / 1000;
    renderer.render({ scene: mesh });
  }
  raf = requestAnimationFrame(ciclo);

  return {
    setAge: (v) => { prog.uniforms.uAge.value = v; },
    setOnde: (v) => { prog.uniforms.uOnde.value = v ? 1 : 0; },
    get age() { return prog.uniforms.uAge.value as number; },
    distruggi: () => {
      cancelAnimationFrame(raf); ro.disconnect(); io.disconnect();
      contenitore.removeEventListener('pointermove', muovi);
      contenitore.removeEventListener('pointerleave', esci);
      gl.getExtension('WEBGL_lose_context')?.loseContext();
      gl.canvas.remove();
    },
  };
}
