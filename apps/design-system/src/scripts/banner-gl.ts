/**
 * Humo de grafito que se asienta y reconstruye una pintura (domain warping de Iñigo Quilez, OGL).
 * Es el fondo de /ingresar. ~30 fps, DPR ≤ 1.5, cuadro fijo con movimiento reducido.
 */
import { Renderer, Program, Mesh, Triangle, Texture } from 'ogl';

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

/* ---------------------------------------------------------------- montaje */

export interface QuadroGL { src: string; ancho: number; alto: number }

export function avviaBannerGL(contenitore: HTMLElement, quadro: QuadroGL): () => void {
  const fermo = matchMedia('(prefers-reduced-motion: reduce)').matches;
  let renderer: Renderer;
  try {
    renderer = new Renderer({ dpr: Math.min(devicePixelRatio, 1.5), webgl: 2, alpha: false });
  } catch {
    return () => {};
  }
  const gl = renderer.gl;
  if (!gl || !(gl instanceof WebGL2RenderingContext)) return () => {};
  gl.canvas.setAttribute('aria-hidden', 'true');
  contenitore.append(gl.canvas);

  const mouse = [0.5, 0.5];
  const meta = [0.5, 0.5];
  const uniformi = {
    uRes: { value: [1, 1] },
    uTime: { value: 0 },
    uIntro: { value: fermo ? 1 : 0 },
    uMouse: { value: mouse },
    uImg: { value: new Texture(gl, { minFilter: gl.LINEAR_MIPMAP_LINEAR }) },
    uImgAspect: { value: quadro.ancho / quadro.alto },
    uHaImg: { value: 0 },
    uRicostr: { value: fermo ? 1 : 0 },
  };
  let caricata = -1;
  let vivo = true;
  const immagine = new Image();
  immagine.src = quadro.src;
  immagine.decode().then(() => {
    uniformi.uImg.value.image = immagine;
    uniformi.uHaImg.value = 1;
    caricata = performance.now();
    if (fermo && vivo) disegna(8);
  }, () => {});

  const scene = new Mesh(gl, { geometry: new Triangle(gl), program: new Program(gl, { vertex: vertexPiano, fragment: sfumato, uniforms: uniformi }) });

  const ridimensiona = () => {
    const { width, height } = contenitore.getBoundingClientRect();
    renderer.setSize(width, height);
    uniformi.uRes.value = [width, height];
  };
  const ro = new ResizeObserver(ridimensiona);
  ro.observe(contenitore);
  ridimensiona();

  const muovi = (e: PointerEvent) => { meta[0] = e.clientX / innerWidth; meta[1] = 1 - e.clientY / innerHeight; };
  addEventListener('pointermove', muovi, { passive: true });

  const disegna = (sec: number) => {
    uniformi.uTime.value = sec;
    renderer.render({ scene });
  };

  let raf = 0, ultimo = 0, visibile = true;
  const io = new IntersectionObserver(([e]) => { visibile = e.isIntersecting; });
  io.observe(contenitore);
  const t0 = performance.now();
  const ciclo = (t: number) => {
    raf = requestAnimationFrame(ciclo);
    if (!visibile || document.hidden) return;
    const sec = (t - t0) / 1000;
    if (t - ultimo < (sec < 2.6 || (caricata >= 0 && t - caricata < 6500) ? 16 : 33)) return;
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
  if (fermo) disegna(8);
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
