/**
 * La lluvia de billetes y monedas al cobrar (diseño del dueño), con un aviso corto abajo. Se dibuja encima de la
 * pantalla con la API de animaciones del navegador; si el equipo pide menos movimiento, solo sale el aviso.
 */

/** Lo que una pantalla le pasa a la siguiente para celebrar un cobro (va en el estado de la navegación). */
export interface CobroHecho {
  mesaId: number | null;
  pedidoId: number;
  titulo: string;
  detalle: string;
}

export function lluviaDeBilletes(origen: Element | null, titulo: string, detalle: string): void {
  avisar(titulo, detalle);
  if (!origen || matchMedia('(prefers-reduced-motion: reduce)').matches) {
    return;
  }
  origen.scrollIntoView({ block: 'nearest' });
  const caja = origen.getBoundingClientRect();
  const x = caja.left + caja.width / 2;
  const y = caja.top + caja.height / 2;

  origen.animate(
    [{ transform: 'scale(1)' }, { transform: 'scale(1.05)' }, { transform: 'scale(0.98)' }, { transform: 'scale(1)' }],
    { duration: 550, easing: 'ease-out' },
  );

  for (let i = 0; i < 14; i++) {
    const angulo = -Math.PI + Math.random() * Math.PI; // Abanico hacia arriba y a los lados.
    const distancia = 55 + Math.random() * 115;
    const tx = Math.cos(angulo) * distancia + (Math.random() - 0.5) * 35;
    const ty = Math.sin(angulo) * distancia - 25;
    const giro = (Math.random() - 0.5) * 420;
    volar(billete(i % 4 === 0), x - 18, y - 10, tx, ty, giro, 950 + Math.random() * 550);
  }
  for (let i = 0; i < 6; i++) {
    const tx = (Math.random() - 0.5) * 140;
    const ty = -40 - Math.random() * 90;
    volar(MONEDA, x - 7, y - 7, tx, ty, 0, 800 + Math.random() * 450);
  }
}

function volar(dibujo: string, x: number, y: number, tx: number, ty: number, giro: number, duracion: number): void {
  const pieza = document.createElement('div');
  pieza.setAttribute('aria-hidden', 'true');
  pieza.className = 'yuzu-billete';
  pieza.style.cssText = `position:fixed;left:${x}px;top:${y}px;pointer-events:none;z-index:60;line-height:0;`;
  pieza.innerHTML = dibujo; // Dibujo fijo, sin nada escrito por una persona.
  document.body.appendChild(pieza);
  const animacion = pieza.animate(
    [
      { transform: 'translate(0, 0) rotate(0deg) scale(0.5)', opacity: 0 },
      { opacity: 1, offset: 0.15 },
      { opacity: 1, offset: 0.75 },
      { transform: `translate(${tx.toFixed(0)}px, ${ty.toFixed(0)}px) rotate(${giro.toFixed(0)}deg) scale(1.08)`, opacity: 0 },
    ],
    { duration: duracion, easing: 'cubic-bezier(0.22, 1, 0.36, 1)', fill: 'forwards' },
  );
  animacion.onfinish = () => pieza.remove();
  setTimeout(() => pieza.remove(), duracion + 500);
}

function billete(dorado: boolean): string {
  const fondo = dorado ? '#FACC15' : '#10B981';
  const borde = dorado ? '#144D31' : '#065F46';
  const linea = dorado ? '#144D31' : '#ECFDF5';
  return (
    `<svg width="36" height="20" viewBox="0 0 36 20">` +
    `<rect x="1" y="1" width="34" height="18" rx="3" fill="${fondo}" stroke="${borde}" stroke-width="1.6"/>` +
    `<rect x="4" y="4" width="28" height="12" rx="1.5" fill="none" stroke="${linea}" stroke-width="1" opacity="0.8"/>` +
    `<circle cx="18" cy="10" r="4" fill="${linea}" opacity="0.9"/>` +
    `<text x="18" y="12.5" text-anchor="middle" font-size="7" font-weight="700" fill="${dorado ? '#FACC15' : '#065F46'}">S/</text>` +
    `</svg>`
  );
}

const MONEDA =
  `<svg width="14" height="14" viewBox="0 0 14 14">` +
  `<circle cx="7" cy="7" r="6" fill="#FACC15" stroke="#144D31" stroke-width="1.5"/>` +
  `<circle cx="7" cy="7" r="3" fill="none" stroke="#144D31" stroke-width="1" opacity="0.6"/></svg>`;

/** El aviso "¡Cobro en Mesa 3!" abajo a la derecha, unos segundos. */
function avisar(titulo: string, detalle: string): void {
  document.querySelector('.yuzu-aviso-cobro')?.remove();
  const aviso = document.createElement('div');
  aviso.className = 'yuzu-aviso-cobro';
  aviso.setAttribute('role', 'status');
  aviso.style.cssText =
    'position:fixed;right:16px;bottom:16px;z-index:55;max-width:min(360px, calc(100vw - 32px));padding:12px 16px;' +
    'border:1px solid rgba(250,204,21,0.5);border-radius:12px;background:#144D31;color:#fff;' +
    'box-shadow:0 10px 25px rgba(0,0,0,0.25);';
  const fuerte = document.createElement('strong');
  fuerte.style.display = 'block';
  fuerte.textContent = titulo;
  const texto = document.createElement('span');
  texto.style.fontSize = '0.9rem';
  texto.textContent = detalle;
  aviso.append(fuerte, texto);
  document.body.appendChild(aviso);
  setTimeout(() => aviso.remove(), 3200);
}

/** El cobro que dejó la pantalla anterior (una sola vez: al recargar no se repite). */
export function cobroPendiente(): CobroHecho | null {
  const estado = history.state as { cobro?: CobroHecho | null } | null;
  const cobro = estado?.cobro ?? null;
  if (cobro) {
    history.replaceState({ ...estado, cobro: null }, '');
  }
  return cobro;
}
