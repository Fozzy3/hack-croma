/**
 * El Markdown del expediente para la Contraloría convertido en una página para imprimir. Solo lo que usa ese
 * Markdown: títulos, tablas, listas, citas, bloques de código, `código`, **negrita**, *cursiva* y enlaces.
 * Todo se escapa antes de dar formato: el texto viene de datos y no puede meter HTML.
 */

function escapar(texto: string): string {
  return texto.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
}

function enLinea(texto: string): string {
  return escapar(texto)
    .replace(/`([^`]+)`/g, '<code>$1</code>')
    .replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
    .replace(/\*([^*]+)\*/g, '<em>$1</em>')
    .replace(/\[([^\]]+)\]\((https?:\/\/[^)\s]+)\)/g, '<a href="$2">$1</a>');
}

/** Las celdas de una fila `| a | b |`; `\|` es una barra dentro de la celda. */
function celdas(linea: string): string[] {
  return linea
    .trim()
    .replace(/^\||\|$/g, '')
    .split(/(?<!\\)\|/)
    .map((c) => c.trim().replace(/\\\|/g, '|'));
}

export function markdownAHtml(md: string): string {
  const lineas = md.split('\n');
  const html: string[] = [];
  let i = 0;
  while (i < lineas.length) {
    const linea = lineas[i];
    if (linea.startsWith('```')) {
      const codigo: string[] = [];
      for (i++; i < lineas.length && !lineas[i].startsWith('```'); i++) {
        codigo.push(lineas[i]);
      }
      html.push(`<pre><code>${escapar(codigo.join('\n'))}</code></pre>`);
      i++;
    } else if (/^#{1,3} /.test(linea)) {
      const nivel = linea.indexOf(' ');
      html.push(`<h${nivel}>${enLinea(linea.slice(nivel + 1))}</h${nivel}>`);
      i++;
    } else if (linea.startsWith('|')) {
      const filas: string[][] = [];
      for (; i < lineas.length && lineas[i].startsWith('|'); i++) {
        if (!/^\|[\s|:-]+\|$/.test(lineas[i].trim())) {
          filas.push(celdas(lineas[i]));
        }
      }
      const [cabeza, ...cuerpo] = filas;
      html.push(
        '<table><thead><tr>' + cabeza.map((c) => `<th scope="col">${enLinea(c)}</th>`).join('') + '</tr></thead><tbody>' +
          cuerpo.map((f) => '<tr>' + f.map((c) => `<td>${enLinea(c)}</td>`).join('') + '</tr>').join('') +
          '</tbody></table>',
      );
    } else if (linea.startsWith('- ')) {
      const items: string[] = [];
      for (; i < lineas.length && lineas[i].startsWith('- '); i++) {
        items.push(`<li>${enLinea(lineas[i].slice(2))}</li>`);
      }
      html.push(`<ul>${items.join('')}</ul>`);
    } else if (linea.startsWith('> ')) {
      html.push(`<blockquote>${enLinea(linea.slice(2))}</blockquote>`);
      i++;
    } else if (linea.trim()) {
      html.push(`<p>${enLinea(linea.trim())}</p>`);
      i++;
    } else {
      i++;
    }
  }
  return html.join('\n');
}

/** Documento completo, con estilos de impresión y un botón para imprimir que no sale en el papel. */
export function paginaImprimible(md: string, titulo: string): string {
  return `<!doctype html>
<html lang="es"><head><meta charset="utf-8"><title>${escapar(titulo)}</title>
<style>
  body { font: 14px/1.45 system-ui, sans-serif; color: #111; max-width: 60rem; margin: 2rem auto; padding: 0 1rem; }
  h1 { font-size: 1.5rem; } h2 { font-size: 1.2rem; margin-top: 2rem; border-bottom: 1px solid #999; } h3 { font-size: 1rem; }
  table { border-collapse: collapse; width: 100%; margin: .5rem 0 1rem; font-size: 12px; }
  th, td { border: 1px solid #999; padding: .25rem .4rem; text-align: left; vertical-align: top; overflow-wrap: anywhere; }
  code, pre { font-family: ui-monospace, monospace; font-size: 11px; overflow-wrap: anywhere; white-space: pre-wrap; }
  pre { background: #f3f3f3; padding: .5rem; }
  blockquote { border-left: 4px solid #999; margin: 0; padding-left: .75rem; }
  .imprimir { position: fixed; top: 1rem; right: 1rem; padding: .5rem 1rem; }
  @media print { .imprimir { display: none; } body { margin: 0; max-width: none; } h2 { break-after: avoid; } tr { break-inside: avoid; } }
</style></head>
<body><button class="imprimir" type="button" onclick="window.print()">Imprimir</button>
${markdownAHtml(md)}
</body></html>`;
}
