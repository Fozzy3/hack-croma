// Content script sobre SECOP II. Toma el código de la URL (noticeUID=CO1.NTC.… o un
// CO1.PCCNTR.…) y, solo si la URL no lo trae, lo busca en el texto visible. El NIT y
// el valor que muestra la página se leen para comparar en pantalla y para sugerir
// una búsqueda; no se envían solos. Todo se pinta en un shadow DOM para que el CSS
// de SECOP no lo toque.
(() => {
  if (window.top !== window || document.getElementById('lumak-secop')) return;

  const RE_CODIGO = /CO1\.(?:NTC|PCCNTR)\.\d+/i;

  function leerPagina() {
    const url = decodeURIComponent(location.href);
    const notice = new URLSearchParams(location.search).get('noticeUID');
    const texto = (document.body && document.body.innerText) || '';
    const codigo = (notice && RE_CODIGO.test(notice) && notice) || (url.match(RE_CODIGO) || texto.match(RE_CODIGO) || [])[0];
    const nit = (texto.match(/\bNIT\b[^\d]{0,15}([89]\d{2}\.?\d{3}\.?\d{3})/i) || [])[1];
    const valor = (texto.match(/(?:Valor|Precio)[^$\n]{0,40}\$\s?([\d.,]{5,})/i) || [])[1];
    return { codigo: codigo && codigo.toUpperCase(), nit: nit && nit.replace(/\D/g, ''), valor: valor ? Number(valor.replace(/[.,]\d{2}$/, '').replace(/\D/g, '')) : null };
  }

  const pesos = (v) => new Intl.NumberFormat('es-CO', { style: 'currency', currency: 'COP', maximumFractionDigits: 0 }).format(v);
  const esc = (t) => String(t ?? '').replace(/[&<>"]/g, (ch) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[ch]));
  // Un enlace solo se pinta si es http(s): un `javascript:` que llegara en un campo correría en la página de SECOP.
  const seguro = (u) => (/^https?:\/\//i.test(String(u ?? '')) ? esc(u) : '#');
  // Para un nombre de clase: solo letras, números y guion bajo.
  const clase = (c) => String(c ?? '').replace(/[^A-Za-z0-9_]/g, '');
  const TITULO = { rojo: 'Revisar con prioridad', amarillo: 'Revisar', verde: 'Sin señales en los datos', gris: 'KUPO' };

  const host = document.createElement('div');
  host.id = 'lumak-secop';
  const raiz = host.attachShadow({ mode: 'closed' });
  raiz.innerHTML = `<style>
    :host { all: initial; }
    .caja { position: fixed; right: 16px; bottom: 16px; z-index: 2147483647; font: 14px/1.4 system-ui, sans-serif; color: #1a1a1a; }
    button.pildora { display: flex; gap: 8px; align-items: center; border: 1px solid #555; border-radius: 999px; background: #fff; padding: 8px 14px; cursor: pointer; font: inherit; box-shadow: 0 2px 8px #0003; }
    button:focus-visible, a:focus-visible, input:focus-visible { outline: 3px solid #1f4fd1; outline-offset: 2px; }
    .luz { width: 14px; height: 14px; border-radius: 50%; border: 1px solid #0006; }
    .rojo { background: #c62828; } .amarillo { background: #f2b705; } .verde { background: #2e7d32; } .gris, .info { background: #9e9e9e; }
    .panel { width: 360px; max-height: 70vh; overflow: auto; background: #fff; border: 1px solid #555; border-radius: 10px; padding: 14px; margin-bottom: 8px; box-shadow: 0 4px 16px #0004; }
    h2 { font-size: 16px; margin: 0 0 6px; display: flex; gap: 8px; align-items: center; }
    ul { padding: 0; margin: 8px 0; list-style: none; } li { display: flex; gap: 8px; margin: 6px 0; } li .luz { flex: none; margin-top: 3px; }
    .sec { color: #444; font-size: 12px; } a { color: #1f4fd1; } .fila { display: flex; gap: 12px; flex-wrap: wrap; margin-top: 8px; }
    input { font: inherit; padding: 4px; width: 60%; } .err { color: #8a1c1c; }
  </style><div class="caja"><div class="panel" hidden></div><button class="pildora" aria-expanded="false"><span class="luz gris"></span><span class="txt">KUPO: analizando…</span></button></div>`;
  const panel = raiz.querySelector('.panel');
  const pildora = raiz.querySelector('.pildora');

  function pintarPildora(color, texto) {
    pildora.querySelector('.luz').className = `luz ${clase(color)}`;
    pildora.querySelector('.txt').textContent = `KUPO: ${texto}`;
  }

  function contrato(r, pagina) {
    const comparar = pagina.valor && r.valor && Math.abs(pagina.valor - r.valor) > 1
      ? `<div class="sec">Valor en esta página: ${pesos(pagina.valor)} (datos abiertos: ${pesos(r.valor)})</div>` : '';
    const corte = r.corte.map((c) => `${c.tabla} ${c.fecha_corte}`).join(' · ') || 'sin fecha de corte';
    return `<h2><span class="luz ${clase(r.semaforo)}"></span>${esc(TITULO[r.semaforo])}</h2>
      <div><strong>${esc(r.id)}</strong> · ${esc(r.estado)} · firmado ${esc(r.fecha)}</div>
      <div>${esc(r.entidad)}</div>
      <div><strong>Proveedor:</strong> ${esc(r.proveedor)}${r.nit ? ` (NIT ${esc(r.nit)})` : ''}</div>
      <div><strong>Valor:</strong> ${r.valor !== null ? pesos(r.valor) : 'sin datos'}</div>${comparar}
      <ul>${r.senales.map((s) => `<li><span class="luz ${clase(s.nivel)}" aria-hidden="true"></span><span><strong>${esc(s.tipo)}:</strong> ${esc(s.texto)}</span></li>`).join('') || '<li>Sin señales en los datos abiertos.</li>'}</ul>
      <div class="sec">Hechos y comparaciones sobre SECOP datos abiertos, no un juicio. Corte: ${esc(corte)}.</div>
      <div class="fila"><a href="${seguro(r.enlaces.json)}" target="_blank" rel="noopener">Datos (JSON)</a></div>`;
  }

  function lista(r) {
    if (!r.contratos.length) return '<h2>Sin contratos en los datos abiertos</h2><div class="sec">Puede que el proceso aún no se adjudique o que no esté en el corte.</div>';
    return `<h2>Elija un contrato (${r.contratos.length})</h2><ul>${r.contratos.map((c) =>
      `<li><button class="pildora" data-codigo="${esc(c.id_contrato)}">${esc(c.id_contrato)} · ${esc(c.proveedor)} · ${c.valor !== null ? pesos(Number(c.valor)) : ''}</button></li>`).join('')}</ul>`;
  }

  function buscador(pagina, mensaje) {
    return `<h2>${esc(mensaje)}</h2><form class="fila"><label>Contrato o NIT <input name="q" value="${esc(pagina.nit || '')}" placeholder="CO1.PCCNTR.… o 890399011"></label><button class="pildora">Buscar</button></form>`;
  }

  function consultar(pedido, pagina) {
    pintarPildora('gris', 'analizando…');
    chrome.runtime.sendMessage({ tipo: 'analizar', ...pedido }, (res) => {
      if (chrome.runtime.lastError || !res) { panel.innerHTML = '<p class="err">La extensión no respondió. Recargue la página.</p>'; pintarPildora('gris', 'sin respuesta'); return; }
      if (!res.ok) {
        const sesion = res.codigo === 'sin_sesion'
          ? `<p>Abra una sesión en KUPO (con Google o <a href="${seguro(res.web)}/demo" target="_blank" rel="noopener">«Probar la demo»</a>) y vuelva a cargar esta página.</p>` : '';
        panel.innerHTML = `<p class="err">${esc(res.codigo === 'sin_datos' ? 'KUPO no tiene datos de ' + (pedido.codigo || pedido.q) : res.error)}</p>${sesion}${buscador(pagina, 'Buscar otro')}`;
        pintarPildora('gris', res.codigo === 'sin_sesion' ? 'inicie sesión' : 'sin datos');
        return;
      }
      const r = res.r;
      panel.innerHTML = r.tipo === 'contrato' ? contrato(r, pagina) : lista(r);
      if (r.tipo === 'contrato') pintarPildora(r.semaforo, TITULO[r.semaforo]); else pintarPildora('gris', `${r.contratos.length} contrato(s)`);
    });
  }

  pildora.addEventListener('click', () => {
    const abrir = panel.hidden;
    panel.hidden = !abrir;
    pildora.setAttribute('aria-expanded', String(abrir));
  });
  raiz.addEventListener('keydown', (e) => { if (e.key === 'Escape') { panel.hidden = true; pildora.setAttribute('aria-expanded', 'false'); pildora.focus(); } });
  panel.addEventListener('click', (e) => {
    const b = e.target.closest('button[data-codigo]');
    if (b) consultar({ codigo: b.dataset.codigo }, leerPagina());
  });
  panel.addEventListener('submit', (e) => {
    e.preventDefault();
    const q = new FormData(e.target).get('q').trim();
    if (q) consultar(RE_CODIGO.test(q) ? { codigo: q.toUpperCase() } : { q }, leerPagina());
  });

  const pagina = leerPagina();
  // Sin código y sin NIT no es una página de proceso: no se muestra nada.
  if (!pagina.codigo && !pagina.nit) return;
  document.documentElement.appendChild(host);
  if (pagina.codigo) consultar({ codigo: pagina.codigo }, pagina);
  else { panel.innerHTML = buscador(pagina, 'Esta página no trae el código del aviso'); pintarPildora('gris', 'buscar'); }
})();
