import type { HttpErrorResponse } from '@angular/common/http';

/**
 * En producción el dominio decide a qué API se habla y si hay que iniciar sesión. Esas constantes se leen al cargar el
 * módulo: por eso aquí se pone el dominio primero y el app se importa después.
 */
const assign = vi.fn();

async function en(hostname: string) {
  vi.resetModules();
  vi.stubGlobal('location', { hostname, pathname: '/cupo', search: '?a=1', assign });
  return { ...(await import('./api')), ...(await import('./sesion')) };
}

beforeEach(() => assign.mockReset());
afterEach(() => vi.unstubAllGlobals());

it('R10: cada dominio habla con su API', async () => {
  expect((await en('localhost')).API_BASE).toBe('http://localhost:8080');
  expect((await en('192.168.1.20')).API_BASE).toBe('http://192.168.1.20:8080');
  expect((await en('www.kupo.lumak.co')).API_BASE).toBe('https://api.kupo.lumak.co');
  // Parece una IP privada pero es un dominio ajeno: no se le habla en http.
  expect((await en('10.0.0.1.evil.com')).API_BASE).toBe('https://api.10.0.0.1.evil.com');
});

async function rechazar(hostname: string, status: number, codigo?: string): Promise<unknown> {
  const { sesionInterceptor } = await en(hostname);
  const { HttpErrorResponse: Fallo, HttpRequest } = await import('@angular/common/http');
  const { throwError, firstValueFrom } = await import('rxjs');
  const error = new Fallo({ status, error: { codigo } });
  return firstValueFrom(sesionInterceptor(new HttpRequest('GET', '/x'), () => throwError(() => error)))
    .catch((e: HttpErrorResponse) => e);
}

it('R8: sin sesión manda a ingresar y vuelve a la misma pantalla', async () => {
  const error = await rechazar('kupo.lumak.co', 401, 'sin_sesion');
  expect(assign).toHaveBeenCalledExactlyOnceWith('/ingresar?rd=%2Fcupo%3Fa%3D1');
  expect(error).toMatchObject({ status: 401 });
});

it('R8: un 401 por otra razón, un 403 o el entorno local no sacan a la persona', async () => {
  await rechazar('kupo.lumak.co', 401, 'token_invalido');
  await rechazar('kupo.lumak.co', 403, 'sin_permiso');
  await rechazar('localhost', 401, 'sin_sesion');
  expect(assign).not.toHaveBeenCalled();
});
