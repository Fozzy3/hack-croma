import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, afterNextRender, inject } from '@angular/core';

const VERTEX = `#version 300 es
in vec2 p;
void main() { gl_Position = vec4(p, 0.0, 1.0); }`;

/** El mismo humo del banner de la portada (fbm con dominio deformado), sin la pintura y más quieto. */
const FRAGMENT = `#version 300 es
precision mediump float;
uniform vec2 uRes;
uniform float uTime;
out vec4 color;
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
void main() {
  vec2 uv = gl_FragCoord.xy / uRes;
  vec2 p = gl_FragCoord.xy / uRes.y * 2.6;
  float t = uTime * 0.035;
  vec2 q = vec2(fbm(p + t), fbm(p + vec2(5.2, 1.3) - t));
  vec2 r = vec2(fbm(p + 4.0 * q + vec2(1.7, 9.2) + t * 1.4), fbm(p + 4.0 * q + vec2(8.3, 2.8)));
  float f = fbm(p + 4.0 * r);
  vec3 c = mix(vec3(0.055), vec3(0.30), clamp(f * f * 1.8, 0.0, 1.0));
  c = mix(c, vec3(0.41, 0.53, 0.64), smoothstep(0.6, 1.05, length(q)) * 0.4);
  c *= mix(0.55, 1.0, smoothstep(0.0, 0.5, uv.y));
  color = vec4(c, 1.0);
}`;

/**
 * Fondo animado del menú lateral. Unos 12 cuadros por segundo y resolución baja: se ve vivo sin
 * competir con el contenido. Con movimiento reducido queda un cuadro fijo; en pestañas ocultas no dibuja.
 */
@Component({
  selector: 'app-fumo',
  template: '<canvas aria-hidden="true"></canvas>',
  styles: `:host { position: absolute; inset: 0; z-index: -1; overflow: hidden; pointer-events: none; }
    canvas { width: 100%; height: 100%; display: block; opacity: .6; }`,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Fumo {
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly destroy = inject(DestroyRef);

  constructor() {
    afterNextRender(() => this.avvia());
  }

  private avvia(): void {
    const canvas = this.host.nativeElement.querySelector('canvas')!;
    const gl = canvas.getContext('webgl2', { antialias: false, alpha: false, powerPreference: 'low-power' });
    if (!gl) return;
    const programa = this.programa(gl);
    if (!programa) return;
    gl.useProgram(programa);
    gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
    const pos = gl.getAttribLocation(programa, 'p');
    gl.enableVertexAttribArray(pos);
    gl.vertexAttribPointer(pos, 2, gl.FLOAT, false, 0, 0);
    const uRes = gl.getUniformLocation(programa, 'uRes');
    const uTime = gl.getUniformLocation(programa, 'uTime');

    const escala = Math.min(devicePixelRatio, 1) * 0.6;
    const medir = () => {
      const { width, height } = canvas.getBoundingClientRect();
      canvas.width = Math.max(1, Math.round(width * escala));
      canvas.height = Math.max(1, Math.round(height * escala));
      gl.viewport(0, 0, canvas.width, canvas.height);
      gl.uniform2f(uRes, canvas.width, canvas.height);
    };
    const dibuja = (seg: number) => {
      gl.uniform1f(uTime, seg);
      gl.drawArrays(gl.TRIANGLES, 0, 3);
    };
    const ro = new ResizeObserver(() => { medir(); dibuja(performance.now() / 1000); });
    ro.observe(canvas);
    medir();

    let raf = 0;
    let ultimo = 0;
    if (matchMedia('(prefers-reduced-motion: reduce)').matches) {
      dibuja(40);
    } else {
      const ciclo = (t: number) => {
        raf = requestAnimationFrame(ciclo);
        if (document.hidden || t - ultimo < 80) return;
        ultimo = t;
        dibuja(t / 1000);
      };
      raf = requestAnimationFrame(ciclo);
    }
    this.destroy.onDestroy(() => {
      cancelAnimationFrame(raf);
      ro.disconnect();
      gl.getExtension('WEBGL_lose_context')?.loseContext();
    });
  }

  private programa(gl: WebGL2RenderingContext): WebGLProgram | null {
    const compila = (tipo: number, fuente: string) => {
      const s = gl.createShader(tipo)!;
      gl.shaderSource(s, fuente);
      gl.compileShader(s);
      return gl.getShaderParameter(s, gl.COMPILE_STATUS) ? s : null;
    };
    const v = compila(gl.VERTEX_SHADER, VERTEX);
    const f = compila(gl.FRAGMENT_SHADER, FRAGMENT);
    if (!v || !f) return null;
    const p = gl.createProgram()!;
    gl.attachShader(p, v);
    gl.attachShader(p, f);
    gl.linkProgram(p);
    return gl.getProgramParameter(p, gl.LINK_STATUS) ? p : null;
  }
}
