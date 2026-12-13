(() => {
  const oscuro = () => document.body.getAttribute("data-md-color-scheme") === "slate";

  const alCambiarTema = (fn) => {
    const obs = new MutationObserver(fn);
    obs.observe(document.body, { attributes: true, attributeFilter: ["data-md-color-scheme"] });
    return obs;
  };

  const visor = (() => {
    let dialogo;
    let lienzo;
    let capa;
    let titulo;
    let descargar;
    let abrir;
    let estado = { x: 0, y: 0, k: 1 };
    let svg = null;
    const punteros = new Map();
    let pinza = null;

    const aplicar = () => {
      capa.style.transform = `translate(${estado.x}px, ${estado.y}px) scale(${estado.k})`;
    };

    const ajustarTema = () => {
      if (svg) svg.style.colorScheme = oscuro() ? "dark" : "light";
    };

    const encajar = () => {
      if (!svg) return;
      const ancho = parseFloat(svg.getAttribute("width")) || svg.viewBox.baseVal.width;
      const alto = parseFloat(svg.getAttribute("height")) || svg.viewBox.baseVal.height;
      const caja = lienzo.getBoundingClientRect();
      const k = Math.min((caja.width - 32) / ancho, (caja.height - 32) / alto);
      estado = { k, x: (caja.width - ancho * k) / 2, y: (caja.height - alto * k) / 2 };
      aplicar();
    };

    const zoom = (factor, cx, cy) => {
      const caja = lienzo.getBoundingClientRect();
      const px = cx === undefined ? caja.width / 2 : cx - caja.left;
      const py = cy === undefined ? caja.height / 2 : cy - caja.top;
      const k = Math.min(Math.max(estado.k * factor, 0.1), 12);
      estado.x = px - ((px - estado.x) * k) / estado.k;
      estado.y = py - ((py - estado.y) * k) / estado.k;
      estado.k = k;
      aplicar();
    };

    const boton = (texto, etiqueta, accion) => {
      const b = document.createElement("button");
      b.type = "button";
      b.className = "kupo-visor__boton";
      b.textContent = texto;
      b.setAttribute("aria-label", etiqueta);
      b.title = etiqueta;
      b.addEventListener("click", accion);
      return b;
    };

    const crear = () => {
      dialogo = document.createElement("dialog");
      dialogo.className = "kupo-visor";
      dialogo.setAttribute("aria-label", "Visor de diagrama");
      const barra = document.createElement("div");
      barra.className = "kupo-visor__barra";
      titulo = document.createElement("p");
      titulo.className = "kupo-visor__titulo";
      const acciones = document.createElement("div");
      acciones.className = "kupo-visor__acciones";
      descargar = document.createElement("a");
      descargar.className = "kupo-visor__boton";
      descargar.textContent = "Descargar .drawio";
      descargar.setAttribute("download", "");
      abrir = document.createElement("a");
      abrir.className = "kupo-visor__boton";
      abrir.textContent = "Abrir en diagrams.net";
      abrir.target = "_blank";
      abrir.rel = "noopener";
      acciones.append(
        boton("−", "Alejar", () => zoom(1 / 1.25)),
        boton("+", "Acercar", () => zoom(1.25)),
        boton("Ajustar", "Ajustar a la pantalla", encajar),
        descargar,
        abrir,
        boton("Cerrar", "Cerrar el visor", () => dialogo.close()),
      );
      barra.append(titulo, acciones);
      lienzo = document.createElement("div");
      lienzo.className = "kupo-visor__lienzo";
      capa = document.createElement("div");
      capa.className = "kupo-visor__capa";
      lienzo.append(capa);
      const ayuda = document.createElement("p");
      ayuda.className = "kupo-visor__ayuda";
      ayuda.textContent = "Rueda o pellizco para zoom · arrastra para moverte · + − 0 en el teclado · Esc para cerrar";
      dialogo.append(barra, lienzo, ayuda);
      document.body.append(dialogo);

      lienzo.addEventListener("wheel", (e) => {
        e.preventDefault();
        zoom(Math.exp(-e.deltaY * (e.ctrlKey ? 0.01 : 0.0015)), e.clientX, e.clientY);
      }, { passive: false });
      lienzo.addEventListener("pointerdown", (e) => {
        lienzo.setPointerCapture(e.pointerId);
        punteros.set(e.pointerId, { x: e.clientX, y: e.clientY });
        if (punteros.size === 2) {
          const [a, b] = [...punteros.values()];
          pinza = Math.hypot(a.x - b.x, a.y - b.y);
        }
        lienzo.classList.add("kupo-visor__lienzo--arrastre");
      });
      lienzo.addEventListener("pointermove", (e) => {
        const previo = punteros.get(e.pointerId);
        if (!previo) return;
        const actual = { x: e.clientX, y: e.clientY };
        punteros.set(e.pointerId, actual);
        if (punteros.size === 2) {
          const [a, b] = [...punteros.values()];
          const distancia = Math.hypot(a.x - b.x, a.y - b.y);
          if (pinza) zoom(distancia / pinza, (a.x + b.x) / 2, (a.y + b.y) / 2);
          pinza = distancia;
        } else {
          estado.x += actual.x - previo.x;
          estado.y += actual.y - previo.y;
          aplicar();
        }
      });
      const soltar = (e) => {
        punteros.delete(e.pointerId);
        if (punteros.size < 2) pinza = null;
        if (!punteros.size) lienzo.classList.remove("kupo-visor__lienzo--arrastre");
      };
      lienzo.addEventListener("pointerup", soltar);
      lienzo.addEventListener("pointercancel", soltar);
      lienzo.addEventListener("dblclick", encajar);
      dialogo.addEventListener("keydown", (e) => {
        if (e.key === "+" || e.key === "=") zoom(1.25);
        else if (e.key === "-") zoom(1 / 1.25);
        else if (e.key === "0") encajar();
      });
      dialogo.addEventListener("close", () => {
        capa.replaceChildren();
        svg = null;
        document.documentElement.classList.remove("kupo-visor-abierto");
      });
      alCambiarTema(ajustarTema);
      window.addEventListener("resize", () => dialogo.open && encajar());
    };

    return async (img) => {
      if (!dialogo) crear();
      titulo.textContent = img.alt || "Diagrama";
      const fuente = Boolean(img.dataset.drawio);
      descargar.hidden = !fuente;
      abrir.hidden = !(fuente && img.dataset.drawioPublico);
      if (fuente) {
        descargar.href = new URL(img.dataset.drawio, window.location.href).href;
        if (img.dataset.drawioPublico) abrir.href = `https://app.diagrams.net/?url=${encodeURIComponent(img.dataset.drawioPublico)}`;
      }
      capa.replaceChildren();
      document.documentElement.classList.add("kupo-visor-abierto");
      dialogo.showModal();
      try {
        const texto = await (await fetch(img.currentSrc || img.src)).text();
        const doc = new DOMParser().parseFromString(texto, "image/svg+xml");
        svg = document.importNode(doc.documentElement, true);
        svg.removeAttribute("content");
        svg.classList.add("kupo-visor__svg");
        capa.append(svg);
        ajustarTema();
        encajar();
      } catch (error) {
        const obj = document.createElement("img");
        obj.src = img.src;
        obj.alt = img.alt;
        capa.append(obj);
      }
    };
  })();

  const diagramas = () => {
    document.querySelectorAll(".md-typeset img[src$=\".svg\"]").forEach((img) => {
      if (img.dataset.visor) return;
      img.dataset.visor = "1";
      const disparador = img.closest("a") || img;
      disparador.classList.add("kupo-diagrama");
      disparador.setAttribute("aria-haspopup", "dialog");
      disparador.title = "Abrir en pantalla completa";
      disparador.addEventListener("click", (e) => {
        if (e.metaKey || e.ctrlKey || e.shiftKey || e.button !== 0) return;
        e.preventDefault();
        visor(img);
      });
    });
  };

  const iniciar = () => {
    diagramas();
  };

  if (window.document$ && typeof window.document$.subscribe === "function") {
    window.document$.subscribe(iniciar);
  } else {
    document.addEventListener("DOMContentLoaded", iniciar);
  }
})();
