/**
 * Banners WebGL de la landing (OGL, GLSL ES 3.0). Cada uno es una sola técnica:
 *  - flusso     → partículas: el dinero fluye por rubro hasta su tope; lo que se pasa se frena en bermellón
 *  - chiostro   → raymarching: un corredor de arcos con bóveda de cañón, como el Claustro
 *  - sfumato    → domain warping (Inigo Quilez): humo de grafito que se asienta y reconstruye una pintura
 *  - geometria  → trazado con regla y compás: círculo, cuadrado, ejes y espiral áurea, trazo a trazo
 * Paleta: tinta, blanco, ultramar y bermellón. ~30 fps, DPR ≤ 1.5, cuadro fijo con movimiento reducido.
 */
import { Renderer, Program, Mesh, Triangle, Geometry, Texture } from 'ogl';

export type BannerGL = 'flusso' | 'chiostro' | 'sfumato' | 'geometria';
export const BANNERS_GL: BannerGL[] = ['flusso', 'chiostro', 'sfumato', 'geometria'];

const vertexPiano = /* glsl */ `#version 300 es
  in vec2 position;
  in vec2 uv;
  out vec2 vUv;
  void main() { vUv = uv; gl_Position = vec4(position, 0.0, 1.0); }
`;

const comune = /* glsl */ `
  precision highp float;
  uniform vec2 uRes;
  uniform float uTime;
  uniform float uIntro;
  uniform vec2 uMouse;
  const vec3 INK = vec3(0.055);
  const vec3 ULTRAMAR = vec3(0.12, 0.23, 0.42);
  const vec3 LAPIS = vec3(0.55, 0.71, 0.85);
  const vec3 CINABRO = vec3(0.80, 0.26, 0.16);
  float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
  float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), u.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), u.x), u.y);
  }
  float fbm(vec2 p) {
    float v = 0.0, a = 0.5;
    mat2 r = mat2(0.8, 0.6, -0.6, 0.8);
    for (int i = 0; i < 5; i++) { v += a * noise(p); p = r * p * 2.02; a *= 0.5; }
    return v;
  }
  // El texto vive a la izquierda: el fondo se apaga hacia allá
  float zonaTesto(vec2 uv) { return mix(0.28, 1.0, smoothstep(0.18, 0.62, uv.x)); }
`;

/* ------------------------------------------------------------------ C · Flujo */

const RUBRI = 5;
const flussoSfondo = /* glsl */ `#version 300 es
  ${comune}
  uniform vec4 uCapsA;
  uniform float uCapsB;
  float tope(int i) { return i < 4 ? uCapsA[i] : uCapsB; }
  in vec2 vUv;
  out vec4 colore;
  const float X0 = 0.56, X1 = 0.9;
  void main() {
    vec2 uv = vUv;
    float px = 1.0 / uRes.y;
    vec3 c = INK;
    for (int i = 0; i < ${RUBRI}; i++) {
      float y = mix(0.74, 0.26, float(i) / ${RUBRI - 1}.0);
      float xt = mix(X0, X1, tope(i));
      // carril
      float carril = (1.0 - smoothstep(0.0, px, abs(uv.y - y))) * step(X0, uv.x) * step(uv.x, X1);
      c = mix(c, vec3(0.18), carril * uIntro);
      // tope: una línea vertical blanca que se mueve con el dinero
      float tope = (1.0 - smoothstep(0.0, 1.5 * px * uRes.y / uRes.x, abs(uv.x - xt))) * step(abs(uv.y - y), 0.045);
      c = mix(c, vec3(0.92), tope * uIntro);
    }
    colore = vec4(c, 1.0);
  }
`;

const flussoVertex = /* glsl */ `#version 300 es
  precision highp float;
  in vec2 position;           // dos semillas por partícula
  uniform float uTime;
  uniform float uIntro;
  uniform float uDpr;
  uniform vec4 uCapsA;
  uniform float uCapsB;
  float topeDe(int i) { return i < 4 ? uCapsA[i] : uCapsB; }
  out vec3 vColor;
  out float vAlpha;
  const float X0 = 0.56, X1 = 0.9;
  void main() {
    float h1 = position.x, h2 = position.y;
    int rubro = int(floor(h1 * ${RUBRI}.0));
    float y = mix(0.74, 0.26, float(rubro) / ${RUBRI - 1}.0);
    float vel = 0.035 + 0.055 * fract(h2 * 7.13);
    float recorrido = fract(h2 * 13.7 + uTime * vel);
    float tope = topeDe(rubro);
    float x = min(recorrido, tope);
    float exceso = recorrido - tope;
    float frena = step(0.0, exceso);
    // lo que no cabe se amontona contra el tope y se apaga
    float sy = y + (fract(h1 * 91.3) - 0.5) * 0.05 + frena * (fract(h2 * 31.7) - 0.5) * exceso * 0.9;
    float sx = mix(X0, X1, x) - frena * exceso * 0.04;
    gl_Position = vec4(vec2(sx, sy) * 2.0 - 1.0, 0.0, 1.0);
    gl_PointSize = (1.4 + 1.6 * fract(h1 * 17.3)) * uDpr;
    vec3 acqua = mix(vec3(0.95), vec3(0.55, 0.71, 0.85), fract(h2 * 3.1));
    vColor = mix(acqua, vec3(0.86, 0.30, 0.20), frena);
    float nasce = smoothstep(0.0, 0.06, recorrido);
    vAlpha = mix(nasce, 1.0 - smoothstep(0.0, 0.16, exceso), frena) * 0.85 * uIntro;
  }
`;
const flussoFragment = /* glsl */ `#version 300 es
  precision highp float;
  in vec3 vColor;
  in float vAlpha;
  out vec4 colore;
  void main() {
    float d = length(gl_PointCoord - 0.5);
    colore = vec4(vColor, vAlpha * smoothstep(0.5, 0.15, d));
  }
`;

/* --------------------------------------------------------------- D · Claustro */

const chiostro = /* glsl */ `#version 300 es
  ${comune}
  in vec2 vUv;
  out vec4 colore;
  float box2(vec2 p, vec2 b) { vec2 d = abs(p) - b; return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0); }
  // Vano de un arco de medio punto en el plano (z, y)
  float vano(vec2 q) { return min(box2(q - vec2(0.0, 0.85), vec2(0.72, 0.85)), length(q - vec2(0.0, 1.7)) - 0.72); }
  float mappa(vec3 p) {
    float suelo = p.y;
    float boveda = 1.95 - length(vec2(p.x, max(p.y - 1.6, 0.0)));
    float zl = mod(p.z, 2.0) - 1.0;
    float muro = max(abs(abs(p.x) - 1.8) - 0.14, p.y - 3.4);
    muro = max(muro, -vano(vec2(zl, p.y)));
    return min(min(suelo, boveda), muro);
  }
  vec3 normale(vec3 p) {
    vec2 e = vec2(0.002, 0.0);
    return normalize(vec3(mappa(p + e.xyy) - mappa(p - e.xyy), mappa(p + e.yxy) - mappa(p - e.yxy), mappa(p + e.yyx) - mappa(p - e.yyx)));
  }
  void main() {
    vec2 uv = vUv;
    vec2 q = (uv - 0.5) * vec2(uRes.x / uRes.y, 1.0);
    float t = uTime * 0.55 + (1.0 - uIntro) * (1.0 - uIntro) * 4.0;
    vec3 ro = vec3(sin(uTime * 0.17) * 0.12 + (uMouse.x - 0.5) * 0.5, 1.15 + (0.5 - uMouse.y) * 0.25, t);
    vec3 rd = normalize(vec3(q.x + (uMouse.x - 0.5) * 0.15, q.y - 0.04, 1.35));
    float d = 0.0, s = 0.0;
    int k = 0;
    for (int i = 0; i < 96; i++) {
      s = mappa(ro + rd * d);
      if (s < 0.001 || d > 40.0) break;
      d += s * 0.9;
      k = i;
    }
    vec3 c = INK;
    if (d < 40.0) {
      vec3 p = ro + rd * d;
      vec3 n = normale(p);
      float luce = 0.35 + 0.65 * max(dot(n, normalize(vec3(0.3, 0.8, -0.5))), 0.0);
      float ao = 1.0 - float(k) / 96.0;
      vec3 base = vec3(0.62);
      // pavimento del claustro: losas en damero con juntas
      if (p.y < 0.002) {
        vec2 g = p.xz * 1.25;
        float dam = mod(floor(g.x) + floor(g.y), 2.0);
        float giunto = smoothstep(0.03, 0.0, min(abs(fract(g.x) - 0.5), abs(fract(g.y) - 0.5)) - 0.47);
        base = mix(vec3(0.42), vec3(0.58), dam) * (1.0 - giunto * 0.4);
      }
      c = base * luce * ao;
      float nebbia = exp(-d * 0.085);
      c = mix(ULTRAMAR * 0.35, c, nebbia);
    } else {
      // por los vanos se ve el patio: luz fría
      c = mix(INK, ULTRAMAR * 0.6, 0.6);
    }
    // línea de horizonte en bermellón al fondo del corredor
    float fondo = exp(-length(q - vec2(0.0, -0.04)) * 9.0);
    c += CINABRO * fondo * 0.35;
    c *= zonaTesto(uv) * smoothstep(0.0, 1.0, uIntro * 1.4);
    colore = vec4(pow(c, vec3(0.9)), 1.0);
  }
`;

/* ---------------------------------------------------------------- E · Sfumato */

const sfumato = /* glsl */ `#version 300 es
  ${comune}
  uniform sampler2D uImg;
  uniform float uImgAspect;
  uniform float uHaImg;
  uniform float uRicostr;
  in vec2 vUv;
  out vec4 colore;
  void main() {
    vec2 uv = vUv;
    float A = uRes.x / uRes.y;
    vec2 p = uv * vec2(A, 1.0) * 2.4;
    vec2 m = (uMouse - 0.5) * vec2(A, 1.0) * 2.4;
    float t = uTime * 0.06;
    float forza = uIntro;
    p += (m - (p - vec2(A * 1.2, 1.2))) * 0.04;
    vec2 q = vec2(fbm(p + t), fbm(p + vec2(5.2, 1.3) - t));
    vec2 r = vec2(fbm(p + 4.0 * q * forza + vec2(1.7, 9.2) + t * 1.4), fbm(p + 4.0 * q * forza + vec2(8.3, 2.8)));
    float f = fbm(p + 4.0 * r * forza);
    vec3 fumo = mix(INK, vec3(0.32), clamp(f * f * 1.8, 0.0, 1.0));
    fumo = mix(fumo, LAPIS * 0.75, smoothstep(0.55, 1.05, length(q)) * 0.55);
    fumo = mix(fumo, CINABRO * 0.9, smoothstep(0.78, 1.0, r.x) * 0.45);

    float k = uRicostr;
    float cx = A > 1.15 ? 0.7 : 0.5;
    vec2 dim = vec2(0.98 * uImgAspect / A, 0.98);
    vec2 iu = (uv - vec2(cx, 0.49)) / dim + 0.5;
    vec2 iw = iu + (r - 0.5) * 0.22 * (1.0 - k) * (1.0 - k) + (q - 0.5) * 0.004;
    float ordine = fbm(uv * vec2(A, 1.0) * 1.6 + vec2(3.1, 7.4));
    float vis = smoothstep(ordine - 0.14, ordine + 0.14, k * 1.6 - 0.3);
    float dm = length((uv - uMouse) * vec2(A, 1.0));
    vis *= 1.0 - 0.3 * k * exp(-dm * dm * 22.0);
    vec2 e = abs(iu - 0.5) * 2.0;
    float n = (f - 0.5) * 0.35;
    float bordo = (1.0 - smoothstep(0.45, 1.0, e.x + n)) * (1.0 - smoothstep(0.78, 1.0, e.y + n));
    vec3 img = textureLod(uImg, iw, (1.0 - vis) * 6.0).rgb;
    float g = dot(img, vec3(0.299, 0.587, 0.114));
    vec3 quadro = mix(vec3(g), img, 0.5) * 1.05;
    float peso = vis * bordo * uHaImg;
    vec3 c = mix(fumo, quadro, peso);
    c += (fumo - INK) * 0.22 * peso;
    float stretto = 1.0 - smoothstep(0.9, 1.2, A);
    c *= mix(1.0, mix(0.38, 1.0, smoothstep(0.42, 0.86, uv.y)), stretto);
    c *= zonaTesto(uv) * uIntro;
    colore = vec4(c, 1.0);
  }
`;

/* -------------------------------------------------------------- F · Geometría */

const geometria = /* glsl */ `#version 300 es
  ${comune}
  in vec2 vUv;
  out vec4 colore;
  const float PI = 3.14159265;
  const float PHI = 1.6180339;
  float segm(vec2 p, vec2 a, vec2 b, float k) {
    vec2 e = a + (b - a) * k;
    vec2 pa = p - a, ba = e - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-6), 0.0, 1.0);
    return length(pa - ba * h);
  }
  float arco(vec2 p, vec2 c, float r, float a0, float giro, float k) {
    vec2 v = p - c;
    float a = atan(v.y, v.x);
    float rel = mod((a - a0) * sign(giro), 2.0 * PI);
    float fin = abs(giro) * k;
    if (rel <= fin) return abs(length(v) - r);
    vec2 p0 = c + r * vec2(cos(a0), sin(a0));
    vec2 p1 = c + r * vec2(cos(a0 + giro * k), sin(a0 + giro * k));
    return min(length(p - p0), length(p - p1));
  }
  // progreso del trazo i: empieza en i*0.55 s y dura 1.1 s; el ciclo dura 16 s
  float prog(float i, float t) { return clamp((t - i * 0.55) / 1.1, 0.0, 1.0); }
  void main() {
    vec2 uv = vUv;
    float esc = 0.34;
    vec2 centro = vec2(0.73, 0.5);
    vec2 p = (uv - centro) * vec2(uRes.x / uRes.y, 1.0) / esc;
    p += (uMouse - 0.5) * 0.06;
    float px = 1.0 / (uRes.y * esc);
    float t = mod(uTime, 16.0);
    float svanisce = 1.0 - smoothstep(14.5, 16.0, t);
    float tinta = 0.0, attivo = 0.0;
    float a = 0.82;                       // medio lado del cuadrado
    vec2 cq = vec2(0.0, -1.0 + a);        // el cuadrado apoya en el fondo del círculo, como el de Vitruvio
    float d[12]; float k[12];
    k[0] = prog(0.0, t);  d[0] = segm(p, vec2(-1.25, 0.0), vec2(1.25, 0.0), k[0]);
    k[1] = prog(1.0, t);  d[1] = segm(p, vec2(0.0, -1.2), vec2(0.0, 1.2), k[1]);
    k[2] = prog(2.0, t);  d[2] = arco(p, vec2(0.0), 1.0, -PI * 0.5, 2.0 * PI, k[2]);
    k[3] = prog(3.0, t);  d[3] = segm(p, cq + vec2(-a, -a), cq + vec2(a, -a), k[3]);
    k[4] = prog(3.6, t);  d[4] = segm(p, cq + vec2(a, -a), cq + vec2(a, a), k[4]);
    k[5] = prog(4.2, t);  d[5] = segm(p, cq + vec2(a, a), cq + vec2(-a, a), k[5]);
    k[6] = prog(4.8, t);  d[6] = segm(p, cq + vec2(-a, a), cq + vec2(-a, -a), k[6]);
    k[7] = prog(5.8, t);  d[7] = segm(p, cq + vec2(-a, -a), cq + vec2(a, a), k[7]);
    k[8] = prog(6.4, t);  d[8] = segm(p, cq + vec2(a, -a), cq + vec2(-a, a), k[8]);
    // rectángulo áureo dentro del cuadrado y su espiral
    float w = 2.0 * a / PHI;
    k[9] = prog(7.6, t);  d[9] = segm(p, cq + vec2(-a + w, -a), cq + vec2(-a + w, a), k[9]);
    k[10] = prog(8.6, t); d[10] = arco(p, cq + vec2(-a + w, -a), w, PI * 0.5, PI * 0.5, k[10]);
    k[11] = prog(9.8, t); d[11] = arco(p, cq + vec2(-a + w, -a + w), 2.0 * a - w, 0.0, PI * 0.5, k[11]);
    for (int i = 0; i < 12; i++) {
      float linea = 1.0 - smoothstep(0.0, 1.4 * px, d[i]);
      float vivo = step(0.001, k[i]) * (1.0 - step(0.999, k[i]));
      tinta = max(tinta, linea * step(0.001, k[i]));
      attivo = max(attivo, linea * vivo);
    }
    // el compás: un punto bermellón en el centro mientras se traza el círculo
    float compas = (1.0 - smoothstep(0.0, 3.0 * px, length(p) - 0.018)) * step(0.001, k[2]) * (1.0 - step(0.999, k[2]));
    // retícula de fondo muy tenue
    vec2 g = abs(fract(p * 4.0) - 0.5);
    float griglia = (1.0 - smoothstep(0.0, 2.0 * px * 4.0, min(g.x, g.y) - 0.48)) * 0.05;
    vec3 c = INK + griglia;
    c = mix(c, vec3(0.78), tinta * 0.7 * svanisce);
    c = mix(c, LAPIS, attivo);
    c = mix(c, CINABRO, compas);
    c *= zonaTesto(uv) * uIntro;
    colore = vec4(c, 1.0);
  }
`;

/* ---------------------------------------------------------------- montaje */

export interface QuadroGL { src: string; ancho: number; alto: number }

export function avviaBannerGL(contenitore: HTMLElement, tipo: BannerGL, quadro?: QuadroGL): () => void {
  let fermo = matchMedia('(prefers-reduced-motion: reduce)').matches;
  let renderer: Renderer;
  try {
    renderer = new Renderer({ dpr: Math.min(devicePixelRatio, tipo === 'chiostro' ? 1 : 1.5), webgl: 2, alpha: false });
  } catch {
    return () => {};
  }
  const gl = renderer.gl;
  if (!gl || !(gl instanceof WebGL2RenderingContext)) return () => {};
  gl.canvas.setAttribute('aria-hidden', 'true');
  contenitore.append(gl.canvas);

  const mouse = [0.5, 0.5];
  const meta = [0.5, 0.5];
  const base = [0.86, 0.7, 0.55, 0.78, 0.62];
  const uniformi = {
    uRes: { value: [1, 1] },
    uTime: { value: 0 },
    uIntro: { value: fermo ? 1 : 0 },
    uMouse: { value: mouse },
    uCapsA: { value: [0, 0, 0, 0] as number[] },
    uCapsB: { value: 0 },
    uDpr: { value: renderer.dpr },
    uImg: { value: new Texture(gl, { minFilter: gl.LINEAR_MIPMAP_LINEAR }) },
    uImgAspect: { value: quadro ? quadro.ancho / quadro.alto : 1 },
    uHaImg: { value: 0 },
    uRicostr: { value: fermo ? 1 : 0 },
  };
  let caricata = -1;
  let vivo = true;
  if (tipo === 'sfumato' && quadro) {
    const immagine = new Image();
    immagine.src = quadro.src;
    immagine.decode().then(() => {
      uniformi.uImg.value.image = immagine;
      uniformi.uHaImg.value = 1;
      caricata = performance.now();
      if (fermo && vivo) disegnaFermo();
    }, () => {});
  }

  const triangolo = new Triangle(gl);
  const scene: Mesh[] = [];
  const frammento = { chiostro, sfumato, geometria, flusso: flussoSfondo }[tipo];
  scene.push(new Mesh(gl, { geometry: triangolo, program: new Program(gl, { vertex: vertexPiano, fragment: frammento, uniforms: uniformi }) }));

  if (tipo === 'flusso') {
    const N = 7000;
    const semi = new Float32Array(N * 2);
    for (let i = 0; i < semi.length; i++) semi[i] = Math.random();
    const geometria = new Geometry(gl, { position: { size: 2, data: semi } });
    const programma = new Program(gl, { vertex: flussoVertex, fragment: flussoFragment, uniforms: uniformi, transparent: true, depthTest: false });
    programma.setBlendFunc(gl.SRC_ALPHA, gl.ONE);
    scene.push(new Mesh(gl, { mode: gl.POINTS, geometry: geometria, program: programma }));
  }

  const ridimensiona = () => {
    const { width, height } = contenitore.getBoundingClientRect();
    renderer.setSize(width, height);
    uniformi.uRes.value = [width, height];
  };
  const ro = new ResizeObserver(() => { ridimensiona(); if (fermo) disegnaFermo(); });
  ro.observe(contenitore);
  ridimensiona();

  const muovi = (e: PointerEvent) => { meta[0] = e.clientX / innerWidth; meta[1] = 1 - e.clientY / innerHeight; };
  addEventListener('pointermove', muovi, { passive: true });

  const disegna = (sec: number) => {
    uniformi.uTime.value = sec;
    const cap = (i: number) => Math.min(0.97, base[i] + 0.1 * Math.sin(sec * 0.35 + i * 1.7));
    uniformi.uCapsA.value = [cap(0), cap(1), cap(2), cap(3)];
    uniformi.uCapsB.value = cap(4);
    renderer.render({ scene: scene[0] });
    if (scene[1]) renderer.render({ scene: scene[1], clear: false });
  };

  /** El cuadro terminado, sin animación. */
  const disegnaFermo = () => {
    uniformi.uIntro.value = uniformi.uRicostr.value = 1;
    disegna(tipo === 'geometria' ? 12 : 8);
  };

  let raf = 0, ultimo = 0, lentos = 0, visibile = true;
  const io = new IntersectionObserver(([e]) => { visibile = e.isIntersecting; });
  io.observe(contenitore);
  const t0 = performance.now();
  const ciclo = (t: number) => {
    raf = requestAnimationFrame(ciclo);
    if (!visibile || document.hidden) return;
    const sec = (t - t0) / 1000;
    if (t - ultimo < (sec < 2.6 || (caricata >= 0 && t - caricata < 6500) ? 16 : 33)) return;
    // Equipo sin tarjeta gráfica: tres cuadros seguidos lentos y queda la pintura quieta, para no trabar la página.
    lentos = ultimo && t - ultimo > 100 ? lentos + 1 : 0;
    if (lentos > 2) { cancelAnimationFrame(raf); fermo = true; disegnaFermo(); return; }
    ultimo = t;
    mouse[0] += (meta[0] - mouse[0]) * 0.06;
    mouse[1] += (meta[1] - mouse[1]) * 0.06;
    uniformi.uIntro.value = 1 - Math.pow(1 - Math.min(sec / 2.2, 1), 3);
    if (caricata >= 0) {
      const x = Math.min(Math.max((t - caricata) / 1000 - 0.4, 0) / 5.5, 1);
      uniformi.uRicostr.value = x * x * (3 - 2 * x);
    }
    disegna(sec);
  };
  if (fermo) disegnaFermo();
  else raf = requestAnimationFrame(ciclo);

  return () => {
    vivo = false;
    cancelAnimationFrame(raf);
    ro.disconnect();
    io.disconnect();
    removeEventListener('pointermove', muovi);
    gl.getExtension('WEBGL_lose_context')?.loseContext();
    gl.canvas.remove();
  };
}
