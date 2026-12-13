import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

/**
 * En producción el front vive en `dominio.com` y el back en `api.dominio.com`.
 * En local, `ng serve` corre en :4200 y la API en :8080 (ese origen ya viene en
 * el default de CORS_ORIGINS del back).
 */
export const API_BASE = ['localhost', '127.0.0.1'].includes(location.hostname)
  ? 'http://localhost:8080'
  : /^(10|127|192\.168|172\.(1[6-9]|2\d|3[01]))\.\d+\.\d+(\.\d+)?$/.test(location.hostname)
    // Desde otro equipo de la red local (`ng serve --host 0.0.0.0`): la API en el mismo host, puerto 8080.
    ? `http://${location.hostname}:8080`
    : `https://api.${location.hostname.replace(/^www\./, '')}`;

/** Cargo elegido en la página (los de PERFILES). Queda en la auditoría junto al correo de la sesión. Con datos reales lo fija el correo (`/yo`). */
export const rol = signal<string>('coordinador');

/**
 * Token opcional para /ai y todas las escrituras (ver ApiTokenFilter en el back).
 * Se guarda a mano desde la consola del navegador:
 *   localStorage.setItem('apiToken', 'el-token')
 * No va en el código: lo que está en el bundle lo lee cualquiera.
 */
export function authHeaders(): Record<string, string> {
  const token = localStorage.getItem('apiToken');
  return token ? { 'X-Api-Token': token } : {};
}

/** Dónde guarda este celular la clave de la persona en la demo. Con datos reales no hay: manda la sesión de Google. */
export const CLAVE_CIUDADANO = 'kupo-ciudadano';

/** La clave viaja solo a sus rutas, y ahí no va ningún cargo. */
function cabeceras(path: string, conRol = false): Record<string, string> {
  if (!path.startsWith('/ciudadania')) return conRol ? { ...authHeaders(), 'X-Rol': rol() } : authHeaders();
  const clave = localStorage.getItem(CLAVE_CIUDADANO);
  return clave ? { ...authHeaders(), 'X-Ciudadano': clave } : authHeaders();
}

/** Envoltorio mínimo sobre HttpClient: promesas, para usar async/await con signals. */
@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);

  get<T>(path: string, params: Record<string, string | number | boolean> = {}): Promise<T> {
    return firstValueFrom(this.http.get<T>(API_BASE + path, { params, headers: cabeceras(path), withCredentials: true }));
  }

  post<T>(path: string, body: unknown): Promise<T> {
    return firstValueFrom(
      this.http.post<T>(API_BASE + path, body, { headers: cabeceras(path, true), withCredentials: true }),
    );
  }

  put<T>(path: string, body: unknown): Promise<T> {
    return firstValueFrom(this.http.put<T>(API_BASE + path, body, { headers: cabeceras(path, true), withCredentials: true }));
  }

  archivo(path: string): Promise<Blob> {
    return firstValueFrom(this.http.get(API_BASE + path, { headers: cabeceras(path), withCredentials: true, responseType: 'blob' }));
  }

  /** GET como texto y con el rol: lo que solo lee un rol, como el expediente para la Contraloría. */
  textoConRol(path: string): Promise<string> {
    return firstValueFrom(
      this.http.get(API_BASE + path, {
        headers: { ...authHeaders(), 'X-Rol': rol() },
        withCredentials: true,
        responseType: 'text',
      }),
    );
  }

  delete<T>(path: string): Promise<T> {
    return firstValueFrom(this.http.delete<T>(API_BASE + path, { headers: cabeceras(path, true), withCredentials: true }));
  }
}

/** Mensaje legible desde un error de HttpClient (el back manda `{error: "..."}`). */
export function apiError(err: unknown): string {
  const e = err as { error?: { error?: string }; message?: string; status?: number };
  return e?.error?.error ?? (e?.status === 0 ? 'no se pudo contactar la API' : e?.message ?? 'error desconocido');
}
