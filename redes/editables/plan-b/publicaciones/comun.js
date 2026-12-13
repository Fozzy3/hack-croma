// Recortes de capturas reales: <div class="recorte" data-img="assets/pantallas/x.webp" data-region="x,y,ancho,alto" data-marco="x,y,ancho,alto">
// La región está en píxeles de la captura original (2880 × 2500). El alto del recorte sale de la proporción de la región.
// También: ?n=3 muestra solo la lámina 3 de un carrusel.
(function () {
  const p = new URLSearchParams(location.search);
  if (p.get("n")) document.documentElement.dataset.n = p.get("n");
  for (const el of document.querySelectorAll(".recorte")) {
    const [x, y, w, h] = el.dataset.region.split(",").map(Number);
    const ancho = el.getBoundingClientRect().width;
    const s = ancho / w;
    el.style.height = Math.round(h * s) + "px";
    el.style.backgroundImage = `url("${el.dataset.img}")`;
    el.style.backgroundSize = `${2880 * s}px ${2500 * s}px`;
    el.style.backgroundPosition = `${-x * s}px ${-y * s}px`;
    if (el.dataset.marco) {
      const [mx, my, mw, mh] = el.dataset.marco.split(",").map(Number);
      const m = document.createElement("div");
      m.className = "marco";
      Object.assign(m.style, { left: (mx - x) * s - 8 + "px", top: (my - y) * s - 8 + "px", width: mw * s + 16 + "px", height: mh * s + 16 + "px" });
      el.appendChild(m);
    }
  }
})();
