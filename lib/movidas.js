const TIME_RE = /^([01]\d|2[0-3]):[0-5]\d$/;

export function hoyMx(ahora = new Date()) {
    return new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Mexico_City', year: 'numeric', month: '2-digit', day: '2-digit' }).format(ahora);
}

export function horasBase(bell, fecha) {
    if ((bell.specials || {})[fecha]) return bell.specials[fecha];
    if ((bell.offDates || []).includes(fecha)) return null;
    const dia = new Date(fecha + 'T12:00:00Z').getUTCDay();
    return (bell.days || []).includes(dia) ? (bell.times || []) : null;
}

export function especialesConMovidas(bell, hoy) {
    const out = { ...(bell.specials || {}) };
    for (const [fecha, mapa] of Object.entries(bell.moves || {})) {
        if (fecha < hoy) continue;
        const base = horasBase(bell, fecha);
        if (!base) continue;
        const horas = base.map(t => (Object.prototype.hasOwnProperty.call(mapa, t) ? mapa[t] : t)).filter(Boolean);
        out[fecha] = [...new Set(horas)].sort().slice(0, 16);
    }
    const fechas = Object.keys(out).sort();
    const orden = [...fechas.filter(f => f >= hoy), ...fechas.filter(f => f < hoy)].slice(0, 8);
    return Object.fromEntries(orden.map(f => [f, out[f]]));
}

export function limpiarMovidas(moves, hoy, validDate) {
    if (!moves || typeof moves !== 'object' || Array.isArray(moves)) return null;
    const fechas = Object.entries(moves).filter(([f]) => f >= hoy);
    if (fechas.length > 4) return null;
    const limpio = {};
    for (const [fecha, mapa] of fechas) {
        if (!validDate(fecha) || !mapa || typeof mapa !== 'object' || Array.isArray(mapa)) return null;
        const pares = Object.entries(mapa);
        if (pares.length > 16 || !pares.every(([a, b]) => TIME_RE.test(a) && (b === '' || TIME_RE.test(b)))) return null;
        const utiles = pares.filter(([a, b]) => a !== b).sort();
        if (utiles.length) limpio[fecha] = Object.fromEntries(utiles);
    }
    return limpio;
}
