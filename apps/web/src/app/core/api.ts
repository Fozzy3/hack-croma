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

export const ROLES = ['coordinador', 'actor', 'revisor'] as const;

/** Rol elegido en la página. Queda en la auditoría junto al correo de la sesión; el login no lo fija. */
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

/** Envoltorio mínimo sobre HttpClient: promesas, para usar async/await con signals. */
@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);

  get<T>(path: string, params: Record<string, string | number | boolean> = {}): Promise<T> {
    return firstValueFrom(this.http.get<T>(API_BASE + path, { params, headers: authHeaders(), withCredentials: true }));
  }

  post<T>(path: string, body: unknown): Promise<T> {
    return firstValueFrom(
      this.http.post<T>(API_BASE + path, body, { headers: { ...authHeaders(), 'X-Rol': rol() }, withCredentials: true }),
    );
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
    return firstValueFrom(this.http.delete<T>(API_BASE + path, { headers: authHeaders(), withCredentials: true }));
  }
}

/** Mensaje legible desde un error de HttpClient (el back manda `{error: "..."}`). */
export function apiError(err: unknown): string {
  const e = err as { error?: { error?: string }; message?: string; status?: number };
  return e?.error?.error ?? (e?.status === 0 ? 'no se pudo contactar la API' : e?.message ?? 'error desconocido');
}
