/**
 * Velo de humo de la portada: un lienzo transparente y de baja resolución encima de una <img> real.
 * El humo (domain warping de Iñigo Quilez) se retira por parches, en el orden de otro ruido, y la obra
 * aparece debajo; alrededor del foco se retira primero y luego solo queda en los bordes.
 * Sin librerías. Dibuja a 30 cuadros por segundo y solo mientras el lienzo está en pantalla.
 * Sin WebGL o con movimiento reducido no hace nada: queda la imagen.
 */
const VERTICES = 'attribute vec2 a;varying vec2 v;void main(){v=a*.5+.5;gl_Position=vec4(a,0.,1.);}';

const FRAGMENTO = /* glsl */ `
  precision highp float;
  varying vec2 v;
  uniform vec2 uRes;
  uniform vec3 uFoco;      // x, y (desde abajo) y radio, en fracciones del alto
  uniform float uT, uLimpio, uRojo;
  const vec3 TINTA = vec3(0.055), LAPIS = vec3(0.41, 0.53, 0.64), CINABRO = vec3(0.70, 0.19, 0.12);
  float hash(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
  float ruido(vec2 p) {
    vec2 i = floor(p), f = fract(p), u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), u.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), u.x), u.y);
  }
  float fbm(vec2 p) {
    float s = 0.0, a = 0.5;
    for (int i = 0; i < 4; i++) { s += a * ruido(p); p = mat2(0.8, 0.6, -0.6, 0.8) * p * 2.02; a *= 0.5; }
    return s;
  }
  void main() {
    vec2 lado = vec2(uRes.x / uRes.y, 1.0), p = v * lado * 2.4;
    float t = uT * 0.07;
    vec2 q = vec2(fbm(p + t), fbm(p + vec2(5.2, 1.3) - t));
    vec2 r = vec2(fbm(p + 4.0 * q + vec2(1.7, 9.2) + t * 1.4), fbm(p + 4.0 * q + vec2(8.3, 2.8)));
    float f = fbm(p + 4.0 * r);
    vec3 humo = mix(TINTA, vec3(0.34), clamp(f * f * 1.9, 0.0, 1.0));
    humo = mix(humo, LAPIS, smoothstep(0.55, 1.05, length(q)) * 0.5);

    float lejos = length((v - uFoco.xy) * lado) / uFoco.z;
    float orden = 0.25 + 0.5 * fbm(v * lado * 2.2 + r * 0.6) + 0.28 * smoothstep(0.2, 1.6, lejos);
    float cubre = 1.0 - smoothstep(orden - 0.16, orden + 0.16, uLimpio * 1.4 - 0.2);
    float queda = smoothstep(0.75, 1.7, lejos) * smoothstep(0.3, 0.75, f) * 0.8;

    // El rojo nace en el foco, una sola vez: es el pago frenado.
    float cerca = length((v - uFoco.xy) * lado * vec2(1.5, 0.85)) / uFoco.z;
    float mancha = uRojo * (1.0 - smoothstep(0.05, 0.95, cerca + (0.5 - f) * 0.9)) * smoothstep(0.1, 0.6, f);
    float a = max(max(cubre, queda), mancha * 0.78);
    vec3 c = mix(humo, CINABRO * (0.3 + f * 0.8), mancha);
    gl_FragColor = vec4(c * a, a);
  }
`;

interface Opciones {
  /** Centro y radio de lo que se despeja primero: x, y desde arriba, radio (fracción del alto) */
  foco: [number, number, number];
  /** Segundos que tarda en despejar */
  dura: number;
  /** El humo ya se fue con CSS: empieza despejado */
  despejado?: boolean;
  /** Cuánto se ha ido, de 0 a 1. También avisa con 1 si el humo se retira por un equipo lento. */
  alAvanzar?(limpio: number): void;
}

export interface Humo {
  /** Se va del todo, en esos segundos (o los de `dura`) */
  despejar(segundos?: number): void;
  /** Se queda como va */
  detener(): void;
  enrojecer(): void;
}

export function crearHumo(caja: HTMLElement, { foco, dura, despejado = false, alAvanzar }: Opciones): Humo | null {
  if (matchMedia('(prefers-reduced-motion: reduce)').matches) return null;
  const lienzo = document.createElement('canvas');
  const gl = lienzo.getContext('webgl', { alpha: true, antialias: false, depth: false, powerPreference: 'low-power', failIfMajorPerformanceCaveat: true });
  if (!gl) return null;

  const programa = gl.createProgram();
  for (const [tipo, fuente] of [[gl.VERTEX_SHADER, VERTICES], [gl.FRAGMENT_SHADER, FRAGMENTO]] as const) {
    const s = gl.createShader(tipo)!;
    gl.shaderSource(s, fuente);
    gl.compileShader(s);
    gl.attachShader(programa, s);
  }
  gl.linkProgram(programa);
  if (!gl.getProgramParameter(programa, gl.LINK_STATUS)) return null;
  gl.useProgram(programa);
  gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
  gl.enableVertexAttribArray(0);
  gl.vertexAttribPointer(gl.getAttribLocation(programa, 'a'), 2, gl.FLOAT, false, 0, 0);
  const u = (n: string) => gl.getUniformLocation(programa, n);
  const uRes = u('uRes'), uT = u('uT'), uLimpio = u('uLimpio'), uRojo = u('uRojo');
  gl.uniform3f(u('uFoco'), foco[0], 1 - foco[1], foco[2]);

  lienzo.setAttribute('aria-hidden', 'true');
  caja.append(lienzo);

  let limpio = despejado ? 1 : 0, rojo = 0, meta = limpio, ritmo = dura, enrojece = false;
  let reloj = 20, ultimo = 0, raf = 0, lentos = 0, retirado = false;

  const dibujar = () => {
    gl.uniform1f(uT, reloj);
    gl.uniform1f(uLimpio, limpio * limpio * (3 - 2 * limpio));
    gl.uniform1f(uRojo, rojo);
    gl.drawArrays(gl.TRIANGLES, 0, 3);
  };
  const ajustar = () => {
    const escala = 1 / 4;
    lienzo.width = Math.max(1, Math.round(caja.clientWidth * escala));
    lienzo.height = Math.max(1, Math.round(caja.clientHeight * escala));
    gl.viewport(0, 0, lienzo.width, lienzo.height);
    gl.uniform2f(uRes, lienzo.width, lienzo.height);
    dibujar();
  };
  const ciclo = (t: number) => {
    raf = requestAnimationFrame(ciclo);
    if (t - ultimo < 32) return;
    // Si el equipo no da (GPU por software), el humo se va y queda la obra.
    lentos = t - ultimo > 70 ? lentos + 1 : 0;
    if (lentos > 5) { retirar(); return; }
    const paso = Math.min((t - ultimo) / 1000, 0.1);
    ultimo = t;
    reloj += paso;
    if (limpio < meta) { limpio = Math.min(meta, limpio + paso / ritmo); alAvanzar?.(limpio); }
    if (enrojece) rojo = Math.min(1, rojo + paso / 1.1);
    dibujar();
  };
  const parar = () => { cancelAnimationFrame(raf); raf = 0; };
  const retirar = () => { retirado = true; parar(); lienzo.style.transition = 'opacity 0.5s'; lienzo.style.opacity = '0'; alAvanzar?.(1); };

  new ResizeObserver(ajustar).observe(caja);
  ajustar();
  // Con un desplazamiento rápido llegan varias entradas juntas: vale la última.
  new IntersectionObserver((es) => {
    if (!es.at(-1)!.isIntersecting) parar();
    else if (!raf && !retirado) { ultimo = performance.now(); lentos = 0; raf = requestAnimationFrame(ciclo); }
  }).observe(caja);
  lienzo.addEventListener('webglcontextlost', () => { parar(); lienzo.remove(); alAvanzar?.(1); });

  return { despejar: (segundos = dura) => { meta = 1; ritmo = segundos; }, detener: () => { meta = limpio; }, enrojecer: () => { enrojece = true; } };
}
