/* V36.6 - candidate and offer map. It only draws the rows the server returned: order and compatibility stay G2's. */
'use strict';
(() => {
  const DEMO = { 'DEMO-CENTRE': 'vico equense', 'DEMO-NEIGHBOR': 'castellammare di stabia', 'DEMO-OUTSIDE': 'gragnano', 'DEMO-D': 'pompei', 'DEMO-E': 'scafati', 'DEMO-F': 'angri' };
  const SELECTOR = '.g3-matching-panel,.g3-provider-panel';
  const instances = new Map();
  const make = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text !== undefined) e.textContent = text; return e; };
  const button = (cls, text, handler) => { const b = make('button', cls, text); b.type = 'button'; b.addEventListener('click', handler); return b; };
  const PLACE = { precise: 'Posizione precisa', approx: 'Posizione approssimativa', indicative: 'Posizione indicativa del comune, non la sede',
    remote: 'Da remoto, nessuna sede', none: 'Posizione non disponibile' };

  function init(root) {
    const P = window.PicusMap;
    if (instances.has(root) || !P) return;
    const matching = root.matches('.g3-matching-panel');
    const rows = [...root.querySelectorAll(matching ? '[data-candidate-row][data-map-code]' : '[data-filter-row][data-map-code]')];
    const anchor = root.querySelector(matching ? '.g3-match-group' : '#g3-offers-list');
    if (!anchor || !rows.length) return;

    const panel = make('details', 'v356-territory'); panel.open = !matching;
    const summary = make('summary', 'v356-summary'); const total = make('span', 'v356-summary-count');
    summary.append(make('strong', '', matching ? 'Mostra mappa dei candidati' : 'Mappa degli erogatori'), total);
    const layout = make('div', 'v366-layout');
    const left = make('div', 'v366-map-column'); const frame = make('div', 'v366-frame');
    const holder = make('div', 'v366-map'); holder.setAttribute('role', 'region'); holder.setAttribute('aria-label', 'Mappa dei candidati'); holder.tabIndex = -1;
    const note = make('p', 'v361-note'); note.setAttribute('role', 'status');
    const legend = make('ul', 'v366-legend'); legend.setAttribute('aria-label', 'Legenda');
    for (const [kind, label, text] of [...(matching ? [['requester', 'OPT richiedente', 'R']] : []), ['precise', 'OPT, posizione precisa', ''], ['approx', 'OPT, posizione approssimativa', ''],
      ['indicative', 'Posizione indicativa del comune', ''], ['professional', 'Operatore professionale (comune)', 'P'], ['selected', 'Selezionato', '']]) {
      const li = make('li'); const dot = make('i', 'v366-dot', text); dot.dataset.kind = kind; li.append(dot, label); legend.append(li);
    }
    for (const [cls, label] of [['v366-line', matching ? 'Arancione pieno: comune richiedente; verde: comuni con candidati' : 'Verde: comuni con offerte']]) {
      const li = make('li'); li.append(make('i', cls), label); legend.append(li);
    }
    frame.append(holder); left.append(frame, legend, note);
    const side = make('div', 'v366-side'); side.append(make('h3', 'v356-side-title', matching ? 'Candidati sulla mappa' : 'Offerte sulla mappa'));
    const list = make('ul', 'v366-results'); side.append(list);
    layout.append(left, side); panel.append(summary, layout); anchor.before(panel);

    const workflow = root.closest('#g3-workflow-content');
    const reject = workflow?.querySelector('form.g3-final-decision input[name="operation"][value="reject"]')?.closest('form')?.closest('details');
    if (matching && reject) {
      const foot = make('div', 'v565-foot');
      foot.append(make('span', '', 'Nessuna soluzione?'), button('secondary-button', 'Rifiuta richiesta', () => { reject.open = true; reject.scrollIntoView({ block: 'center' }); reject.querySelector('select,button')?.focus(); }));
      side.append(foot);
    }

    let map = null, layer = null, geo = null, selected = null, fitted = '', town = '';
    const byCode = new Map(), byName = new Map(), centres = new Map();
    const codeOf = row => byCode.has(row.dataset.mapCode) ? row.dataset.mapCode : byName.get(DEMO[row.dataset.mapCode])?.com_istat_code || '';
    const requestCode = () => root.dataset.requestCode || '';
    const centre = code => {
      if (!centres.has(code)) centres.set(code, byCode.has(code) ? P.representative(byCode.get(code).feature) : null);
      return centres.get(code);
    };
    const kindOf = row => (row.querySelector('.g3-match-name + .g3-small')?.textContent || row.querySelector('.g3-provider-name p')?.textContent || '').includes('Professionista') ? 'professional' : 'opt';
    const title = row => row.querySelector(matching ? '.g3-match-name' : 'h3')?.textContent.trim() || 'Risultato';
    function place(row) {
      if (row.dataset.mapRemote === 'true') return { precision: 'remote', at: null };
      if (row.dataset.mapLat) return { precision: row.dataset.mapPrecision, at: [Number(row.dataset.mapLat), Number(row.dataset.mapLon)] };
      const at = centre(codeOf(row));
      return { precision: at ? 'indicative' : 'none', at };
    }
    const townName = row => byCode.get(codeOf(row))?.name || '';
    const visible = () => rows.filter(row => !row.hidden && !row.closest('[hidden]'));
    const requesterAt = () => root.dataset.requestLat ? [Number(root.dataset.requestLat), Number(root.dataset.requestLon)] : centre(requestCode());

    function pin(item, chosen) {
      const { row, at, precision } = item;
      if (chosen) return focus(row, true);
      const isSelected = row === selected;
      const professional = kindOf(row) === 'professional';
      const kind = isSelected ? 'selected' : professional ? 'professional' : precision;
      const label = `${title(row)}. ${professional ? 'Operatore professionale' : 'OPT erogatrice'}. ${PLACE[precision]}`;
      P.marker(layer, at, { icon: P.icon(kind, professional && !isSelected ? 'P' : ''), title: label, alt: label, zIndexOffset: isSelected ? 1000 : 0 }, () => focus(row, false, true));
    }

    function draw() {
      if (!map) return;
      layer.clearLayers();
      /* Indicative positions coincide by construction: spread them slightly so each stays selectable. */
      const used = new Map();
      const items = visible().map(row => ({ row, ...place(row) })).filter(item => item.at).map(item => {
        const key = item.at.join();
        const n = used.get(key) || 0; used.set(key, n + 1);
        return n && item.precision === 'indicative' ? { ...item, at: [item.at[0] + 0.0025 * Math.sin(n * 2.4), item.at[1] + 0.0033 * Math.cos(n * 2.4)] } : item;
      });
      P.cluster(map, layer, items.filter(item => item.row !== selected), { at: item => item.at, label: item => title(item.row), pin });
      const chosen = items.find(item => item.row === selected);
      if (chosen) pin(chosen);
      const at = matching && requesterAt();
      if (at) {
        const label = `OPT richiedente. ${root.dataset.requestLat ? PLACE[root.dataset.requestPrecision] : PLACE.indicative}`;
        L.marker(at, { icon: P.icon('requester', 'R'), title: label, alt: label, zIndexOffset: 500 }).bindTooltip(label).addTo(layer);
      }
    }

    function points() {
      const all = visible().map(row => place(row).at).filter(Boolean);
      if (matching && requesterAt()) all.push(requesterAt());
      return all;
    }
    function fit(force) {
      if (!map || !panel.open || !holder.clientWidth) return;
      map.invalidateSize({ pan: false });
      const all = points(), signature = all.join('|');
      if (all.length && (force || signature !== fitted)) { fitted = signature; map.fitBounds(all, { padding: [40, 40], maxZoom: 14, animate: false }); }
      draw();
    }

    function focus(row, move, fromMap) {
      selected = row; town = codeOf(row);
      list.querySelectorAll('li').forEach(li => {
        const on = li.source === row;
        li.classList.toggle('is-focused', on);
        li.querySelector('.v366-result-name')?.toggleAttribute('aria-current', on);
        if (on) { list.scrollTop += li.getBoundingClientRect().top - list.getBoundingClientRect().top - 8; if (fromMap) li.querySelector('.v366-result-name').focus({ preventScroll: true }); }
      });
      const at = place(row).at;
      if (map) { map.restyle(); if (move && at) map.setView(at, Math.max(map.getZoom(), 13), { animate: false }); }
      draw();
    }

    function show(row) {
      if (matching && !root.closest('.v3510-detail')) {
        const choose = row.querySelector('[data-candidate-choose]');
        if (choose && !choose.hidden && !choose.disabled) {
          if (choose.getAttribute('aria-pressed') !== 'true') choose.click();
          const form = [...root.querySelectorAll('[data-candidate-panel]')].find(x => x.dataset.candidatePanel === choose.dataset.candidateChoose && !x.hidden);
          (form || row).scrollIntoView({ block: 'center' });
          (form?.querySelector('input[type=checkbox],button[type=submit]') || choose).focus({ preventScroll: true });
          return;
        }
      }
      row.scrollIntoView({ block: 'center' });
      const target = row.querySelector('a[href],button:not([disabled]):not([hidden])');
      if (target?.getClientRects().length) target.focus({ preventScroll: true });
      else { row.tabIndex = -1; row.focus({ preventScroll: true }); }
    }

    function render() {
      if (!root.isConnected) return;
      const active = visible();
      total.textContent = `${active.length} ${matching ? (active.length === 1 ? 'candidato' : 'candidati') : (active.length === 1 ? 'offerta' : 'offerte')}`;
      list.replaceChildren();
      if (!active.length) list.append(make('li', 'v361-note', 'Nessun risultato per i filtri correnti.'));
      for (const row of active) {
        const where = place(row);
        const li = make('li', 'v356-result-row' + (row === selected ? ' is-focused' : '')); li.source = row;
        const copy = make('div', 'v356-result-copy');
        copy.append(button('v366-result-name', title(row), () => focus(row, true)),
          make('span', '', [kindOf(row) === 'professional' ? 'Operatore professionale' : 'OPT erogatrice', where.precision === 'remote' ? '' : townName(row), row.querySelector('.v359-candidate-area')?.textContent.trim()].filter(Boolean).join(', ')),
          make('span', 'v366-item-meta', PLACE[where.precision]));
        if (matching && row.querySelector('.g3-recommended')) copy.append(make('span', 'v356-recommended-label', 'Prima scelta'));
        const choice = row.querySelector('[data-candidate-choose]');
        const canChoose = matching && !root.closest('.v3510-detail') && choice && !choice.hidden && !choice.disabled;
        li.append(copy, button((canChoose ? 'primary-button' : 'secondary-button') + ' v356-go', canChoose ? 'Scegli erogatore' : matching ? 'Mostra candidato' : 'Mostra in elenco', () => { focus(row, false); show(row); }));
        list.append(li);
      }
      if (map) { map.restyle(); fit(false); }
    }

    function setup() {
      if (map || !panel.open || !holder.clientWidth) return;
      map = P.create(holder, {
        note,
        recenter: () => fit(true),
        style: feature => {
          const code = feature.properties.com_istat_code;
          if (matching && code === requestCode()) return { weight: 3, opacity: 1, fill: true, fillOpacity: 0.3 };
          if (visible().some(row => row.dataset.mapRemote !== 'true' && codeOf(row) === code)) {
            const green = getComputedStyle(holder).getPropertyValue('--primary').trim() || 'green';
            return { color: green, weight: code === town ? 3 : 1.5, opacity: 1, fill: true, fillColor: green, fillOpacity: code === town ? 0.22 : 0.1 };
          }
          return {};
        }
      });
      if (!map) return;
      layer = L.layerGroup().addTo(map);
      map.on('zoomend', draw);
      fit(true);
    }

    const observer = new MutationObserver(render);
    root.querySelectorAll('[data-candidate-choose]').forEach(b => observer.observe(b, { attributes: true, attributeFilter: ['hidden', 'disabled'] }));
    rows.forEach(row => observer.observe(row, { attributes: true, attributeFilter: ['hidden'] }));
    panel.addEventListener('toggle', () => { if (panel.open) { setup(); render(); } });
    const resize = new ResizeObserver(() => { if (holder.clientWidth && panel.open) { setup(); fit(false); } });
    resize.observe(holder);
    instances.set(root, () => { observer.disconnect(); resize.disconnect(); map?.remove(); map = null; });

    render();
    P.boundaries().then(data => {
      geo = data;
      for (const feature of geo.features) {
        const p = feature.properties;
        byCode.set(p.com_istat_code, { name: p.name, feature });
        byName.set(p.name.toLowerCase(), p);
      }
      centres.clear(); render(); setup(); fit(true);
    }).catch(() => { note.textContent = 'Confini comunali non disponibili: le posizioni indicative non possono essere mostrate.'; setup(); });
  }

  function scan(scope = document) {
    for (const [root, dispose] of instances) if (!root.isConnected) { dispose(); instances.delete(root); }
    if (scope.matches?.(SELECTOR)) init(scope);
    scope.querySelectorAll?.(SELECTOR).forEach(init);
  }
  window.PicusTerritory = { scan };
  function start() {
    scan();
    new MutationObserver(records => {
      if (records.some(r => [...r.addedNodes, ...r.removedNodes].some(n => n.nodeType === 1 && (n.matches(SELECTOR) || n.querySelector(SELECTOR))))) scan();
    }).observe(document.body, { childList: true, subtree: true });
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start, { once: true }); else start();
})();
