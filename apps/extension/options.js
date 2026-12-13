const POR_DEFECTO = { api: 'https://api.hack.lumak.co', web: 'https://hack.lumak.co' };
const f = document.getElementById('f');
const estado = document.getElementById('estado');

chrome.storage.sync.get(POR_DEFECTO).then((c) => { f.api.value = c.api; f.web.value = c.web; });

f.addEventListener('submit', async (e) => {
  e.preventDefault();
  const api = f.api.value.replace(/\/+$/, '');
  // Otra API (por ejemplo un despliegue propio) necesita permiso de host: se pide aquí, con el clic.
  const ok = await chrome.permissions.request({ origins: [new URL(api).origin + '/*'] }).catch(() => false);
  if (!ok) { estado.textContent = 'Sin permiso para esa dirección: no se guardó.'; return; }
  await chrome.storage.sync.set({ api, web: f.web.value.replace(/\/+$/, '') });
  estado.textContent = 'Guardado. Recargue la página de SECOP.';
});

document.getElementById('probar').addEventListener('click', async () => {
  estado.textContent = 'Probando…';
  try {
    const r = await fetch(f.api.value.replace(/\/+$/, '') + '/analisis/estado', { credentials: 'include' });
    estado.textContent = r.ok ? 'Conecta y hay sesión.' : r.status === 401 ? 'Conecta, pero falta la sesión: entre a la página de Lumak.' : `La API respondió ${r.status}.`;
  } catch {
    estado.textContent = 'No se pudo contactar la API.';
  }
});
