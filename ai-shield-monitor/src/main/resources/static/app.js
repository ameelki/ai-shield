'use strict';
const $ = id => document.getElementById(id);
const nf = new Intl.NumberFormat('fr');
const CONTROLS = { RATE_LIMIT: 'Limite de débit', INPUT_GUARD: "Garde d'entrée", TOOL_GUARD: "Garde d'outils", OUTPUT_GUARD: 'Garde de sortie' };
const DECISIONS = { BLOCKED: ['critical', '✕', 'Bloqué'], MASKED: ['warning', '▲', 'Masqué'], OBSERVED: ['', '○', 'Observé'], ALLOWED: ['good', '✓', 'Autorisé'] };
const RULES = {
  'ip-limit': 'trop de requêtes (adresse IP)', 'account-limit': 'trop de requêtes (compte)', 'ignore-instructions': "tente d'effacer les consignes",
  'reveal-prompt': 'tente de lire les consignes', 'role-override': 'tente de changer de rôle', 'fake-system-tag': 'imite un message système',
  'custom-pattern': 'motif personnalisé', 'message-too-long': 'message trop long', 'token-quota': 'quota de jetons atteint',
  'tool-not-listed': 'action non prévue', 'role-not-allowed': 'rôle insuffisant', 'approval-required': 'validation humaine requise', allowed: 'règle respectée'
};
const DATA = { email: 'e-mail', phone: 'téléphone', card: 'carte bancaire', iban: 'IBAN', 'api-key': "clé d'API", jwt: 'jeton', password: 'mot de passe', 'private-key': 'clé privée' };
const rule = r => !r ? '' : r.startsWith('sensitive-data') ? 'donnée sensible : ' + r.split('+').slice(1).map(t => DATA[t] || t).join(', ') : RULES[r] || r;
// Les données viennent d'applications externes : elles passent toujours par textContent.
const el = (tag, text, cls) => { const e = document.createElement(tag); if (text != null) e.textContent = text; if (cls) e.className = cls; return e; };
const svg = (tag, attrs, text) => { const e = document.createElementNS('http://www.w3.org/2000/svg', tag); for (const k in attrs) e.setAttribute(k, attrs[k]); if (text != null) e.textContent = text; return e; };
const badge = (level, icon, text) => { const s = el('span'); const i = el('span', icon, 'dot ' + level); i.setAttribute('aria-hidden', 'true'); s.append(i, text); return s; };
const row = cells => { const tr = el('tr'); for (const c of cells) { const num = c && c.num !== undefined; const td = el('td', num ? c.num : (c instanceof Node ? null : c), num ? 'n' : ''); if (c instanceof Node) td.append(c); tr.append(td); } return tr; };
const fill = (body, rows, columns, empty) => { if (!rows.length) { const td = el('td', empty, 'empty'); td.colSpan = columns; const tr = el('tr'); tr.append(td); rows = [tr]; } body.replaceChildren(...rows); };
const time = (v, long) => new Date(v).toLocaleString('fr', long ? { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' } : { hour: '2-digit', minute: '2-digit', second: '2-digit' });
const decision = d => badge(...(DECISIONS[d] || ['', '', d]));
const times = n => n > 1 ? ' × ' + nf.format(n) : '';

async function get(path, params) {
  const r = await fetch(path + '?' + new URLSearchParams(params), { headers: { Accept: 'application/json' } });
  if (r.redirected || r.status === 401) { location.href = '/login'; throw new Error('session expirée'); }
  if (!r.ok) throw new Error('HTTP ' + r.status);
  return r.json();
}

function chart(buckets, long) {
  const W = Math.max(320, $('chart').clientWidth), H = 220, L = 40, B = 24, T = 12, plot = H - B - T, slot = (W - L) / buckets.length;
  const raw = Math.max(4, ...buckets.map(b => b.blocked + b.masked + b.observed));
  const mag = 10 ** Math.floor(Math.log10(raw / 4)), step = [1, 2, 5, 10].map(m => m * mag).find(s => s >= 1 && s * 4 >= raw) || 10 * mag;
  const max = step * 4, y = v => T + plot * (1 - v / max);
  const root = svg('svg', { viewBox: `0 0 ${W} ${H}`, role: 'group', 'aria-label': 'Décisions de sécurité par intervalle' });
  for (let i = 0; i <= 4; i++) {
    root.append(svg('line', { x1: L, x2: W, y1: y(i * step), y2: y(i * step), class: i ? 'grid' : 'axis' }), svg('text', { x: L - 8, y: y(i * step) + 4, 'text-anchor': 'end' }, nf.format(i * step)));
  }
  const every = Math.ceil(buckets.length * (long ? 90 : 64) / (W - L));
  buckets.forEach((b, i) => {
    const w = Math.min(24, slot - 2), x = L + i * slot + (slot - w) / 2; let sum = 0;
    const parts = [['s1', b.blocked], ['s2', b.masked], ['s3', b.observed]].filter(p => p[1]);
    parts.forEach(([cls, v], j) => {
      const low = y(sum) - (j ? 2 : 0), high = y(sum + v), h = Math.max(1, low - high), r = j === parts.length - 1 ? Math.min(4, h, w / 2) : 0; sum += v;
      root.append(svg('path', { class: cls, d: `M${x} ${low}v${-(h - r)}q0 ${-r} ${r} ${-r}h${w - 2 * r}q${r} 0 ${r} ${r}v${h - r}z` }));
    });
    if (i % every === 0 && x + 40 < W) root.append(svg('text', { x: L + i * slot, y: H - 6 }, time(b.start, long).replace(/:\d\d$/, m => long ? m : '')));
    const text = `${time(b.start, true)}\nBloqué : ${b.blocked}\nMasqué : ${b.masked}\nObservé : ${b.observed}`;
    const hit = svg('rect', { x: L + i * slot, y: T, width: slot, height: plot, class: 'hit', tabindex: 0, role: 'img', 'aria-label': text.replaceAll('\n', ', ') });
    const show = () => { const t = $('tip'); t.textContent = text; t.hidden = false; t.style.left = Math.min(L + i * slot + 24, W - 130) + 'px'; t.style.top = '90px'; };
    const hide = () => { $('tip').hidden = true; };
    hit.addEventListener('pointerenter', show); hit.addEventListener('focus', show); hit.addEventListener('pointerleave', hide); hit.addEventListener('blur', hide);
    root.append(hit);
  });
  $('chart').replaceChildren(root);
  const table = el('table'), head = el('tr'); ['Début', 'Bloqué', 'Masqué', 'Observé'].forEach((h, i) => head.append(el('th', h, i ? 'n' : '')));
  table.append(head, ...buckets.map(b => row([time(b.start, true), { num: b.blocked }, { num: b.masked }, { num: b.observed }])));
  $('chart-table').replaceChildren(table);
}

let run = 0, drawn = '';
async function refresh() {
  const mine = ++run, app = $('app').value, minutes = $('minutes').value, long = minutes > 60;
  try {
    const [o, agents, events] = await Promise.all([get('/api/overview', { minutes, app }), get('/api/events', { minutes, app, control: 'TOOL_GUARD', limit: 50 }),
      get('/api/events', { minutes, app, control: $('control').value, decision: $('decision').value, limit: 200 })]);
    if (mine !== run) return;
    for (const k of ['blocked', 'masked', 'observed']) $('k-' + k).textContent = nf.format(o[k]);
    $('k-allowed').textContent = nf.format(o.allowedTools);
    const names = o.apps.map(a => a.name);
    if (names.join() !== [...$('app').options].slice(1).map(x => x.value).join()) {
      $('app').replaceChildren(new Option('Toutes', ''), ...names.map(n => new Option(n, n))); $('app').value = names.includes(app) ? app : '';
    }
    const alerts = o.alerts.filter(a => !app || a.app === app).map(a => { const li = el('li'); const b = badge(a.level, a.level === 'critical' ? '✕' : '▲', ''); b.append(el('b', a.app), ' : ' + a.message); li.append(b); return li; });
    if (!alerts.length) { const li = el('li'); li.append(o.apps.length ? badge('good', '✓', 'Aucune alerte') : "Aucune application connectée pour l'instant."); alerts.push(li); }
    $('alerts').replaceChildren(...alerts);
    const signature = JSON.stringify(o.buckets.map(b => [b.blocked, b.masked, b.observed])) + minutes + $('chart').clientWidth;
    if (signature !== drawn && !$('chart').contains(document.activeElement)) { chart(o.buckets, long); drawn = signature; }
    fill($('apps'), o.apps.filter(a => !app || a.name === app).map(a => row([a.name, a.online ? badge('good', '✓', 'En ligne') : badge('critical', '✕', 'Hors ligne'), a.bootVersion, a.mode === 'BLOCK' ? 'Blocage' : 'Observation',
      { num: nf.format(a.requests) }, { num: nf.format(Math.round(a.errorPercent * 10) / 10) + ' %' }, { num: nf.format(a.averageMillis) + ' ms' }, { num: `${nf.format(a.heapUsedMb)} / ${nf.format(a.heapMaxMb)} Mo` }])), 8, 'Aucune application connectée.');
    fill($('agents'), agents.map(e => row([time(e.ts, long), e.app, e.userRef, e.tool + times(e.occurrences), decision(e.decision), rule(e.ruleName)])), 6, "Aucune action d'IA sur cette période.");
    fill($('events'), events.map(e => row([time(e.ts, long), e.app, CONTROLS[e.control] || e.control, decision(e.decision), rule(e.ruleName) + (e.tool ? ` (${e.tool})` : ''), e.userRef, e.requestId || '', { num: nf.format(e.occurrences) }])), 8, 'Aucun événement sur cette période.');
    $('status').textContent = 'Mis à jour à ' + time(Date.now());
  } catch (e) { if (mine === run) $('status').textContent = 'Mise à jour impossible (' + e.message + '), nouvel essai dans 5 s'; }
}
for (const id of ['app', 'minutes', 'control', 'decision']) $(id).addEventListener('change', refresh);
$('toggle').addEventListener('click', () => { const table = $('chart').hidden; $('chart').hidden = !table; $('chart-table').hidden = table; $('toggle').textContent = table ? 'Voir en tableau' : 'Voir en graphique'; $('toggle').setAttribute('aria-pressed', String(!table)); if (table) { drawn = ''; refresh(); } });
addEventListener('resize', () => { drawn = ''; refresh(); });
refresh(); setInterval(refresh, 5000);
