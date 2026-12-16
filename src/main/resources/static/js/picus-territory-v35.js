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

  /* V36.7 - candidate board: the server renders detail cards and the ranked list; this adds the map and keeps them in sync. */
  function initBoard(root) {
    const P = window.PicusMap, board = root.querySelector('[data-v367-board]');
    if (instances.has(root) || !P || !board) return;
    const cards = [...board.querySelectorAll('[data-candidate-row]')];
    const links = [...board.querySelectorAll('[data-rank]')];
    const column = make('div', 'v367-map-column'); const frame = make('div', 'v366-frame');
    const holder = make('div', 'v366-map'); holder.setAttribute('role', 'region'); holder.setAttribute('aria-label', 'Mappa dei candidati, numerati in ordine di priorità'); holder.tabIndex = -1;
    const legend = make('ul', 'v366-legend'); legend.setAttribute('aria-label', 'Legenda');
    for (const [kind, label, text] of [['requester', 'OPT richiedente', 'R'], ['selected', 'Selezionato', '1'], ['precise', 'Posizione precisa', ''], ['approx', 'Approssimativa', ''],
      ['indicative', 'Solo il comune', ''], ['professional', 'Operatore del programma', '']]) {
      const li = make('li'); const dot = make('i', 'v366-dot', text); dot.dataset.kind = kind; li.append(dot, label); legend.append(li);
    }
    const note = make('p', 'v361-note'); note.setAttribute('role', 'status');
    frame.append(holder); column.append(frame, legend, note); board.prepend(column);
    board.classList.add('is-enhanced');

    let map = null, layer = null, selected = cards[0], fitted = false;
    const byCode = new Map(), centres = new Map();
    const requestCode = () => root.dataset.requestCode || '';
    const centre = code => {
      if (!centres.has(code)) centres.set(code, byCode.has(code) ? P.representative(byCode.get(code)) : null);
      return centres.get(code);
    };
    function place(card) {
      if (card.dataset.mapRemote === 'true') return { precision: 'remote', at: null };
      if (card.dataset.mapLat) return { precision: card.dataset.mapPrecision, at: [Number(card.dataset.mapLat), Number(card.dataset.mapLon)] };
      const at = centre(card.dataset.mapCode);
      return { precision: at ? 'indicative' : 'none', at };
    }
    const requesterAt = () => root.dataset.requestLat ? [Number(root.dataset.requestLat), Number(root.dataset.requestLon)] : centre(requestCode());
    const points = () => [...cards.map(card => place(card).at), requesterAt()].filter(Boolean);

    /* Every candidate keeps its own numbered marker: overlapping ones are fanned out on screen instead of merged. */
    function draw() {
      if (!map) return;
      layer.clearLayers();
      const taken = [];
      const free = at => {
        const origin = map.project(at, map.getZoom());
        let p = origin;
        for (let n = 1; n < 60 && taken.some(other => other.distanceTo(p) < 26); n++) {
          const angle = n * 2.4, radius = 14 + 5 * n;
          p = L.point(origin.x + radius * Math.cos(angle), origin.y + radius * Math.sin(angle));
        }
        taken.push(p);
        return map.unproject(p, map.getZoom());
      };
      const home = requesterAt();
      if (home) {
        const label = `OPT richiedente. ${root.dataset.requestLat ? PLACE[root.dataset.requestPrecision] : PLACE.indicative}`;
        L.marker(free(home), { icon: P.icon('requester', 'R'), title: label, alt: label }).bindTooltip(label).addTo(layer);
      }
      cards.forEach((card, i) => {
        const { at, precision } = place(card);
        if (!at) return;
        const chosen = card === selected, professional = card.dataset.kind !== 'OPT';
        const kind = chosen ? 'selected' : professional ? 'professional' : precision;
        const label = `${i + 1}. ${card.querySelector('.g3-match-name').textContent}. ${professional ? 'Operatore del programma' : 'OPT'}. ${PLACE[precision]}`;
        P.marker(layer, free(at), { icon: P.icon(kind, String(i + 1)), title: label, alt: label, zIndexOffset: chosen ? 1000 : 500 - i }, keyboard => {
          select(card, false);
          if (keyboard) card.querySelector('[data-candidate-choose]')?.focus({ preventScroll: true });
        });
      });
    }

    function select(card, move) {
      selected = card;
      cards.forEach(c => { c.hidden = c !== card; });
      links.forEach(a => a.dataset.rank === card.dataset.offer ? a.setAttribute('aria-current', 'true') : a.removeAttribute('aria-current'));
      const at = place(card).at;
      if (map) {
        map.restyle();
        if (move && at && !map.getBounds().pad(-0.1).contains(at)) map.panTo(at, { animate: false });
        draw();
      }
    }

    function fit() {
      if (!map || !holder.clientWidth) return;
      map.invalidateSize({ pan: false });
      const all = points();
      if (all.length) map.fitBounds(all, { padding: [56, 56], maxZoom: 13, animate: false });
      draw();
    }

    function setup() {
      if (map || !holder.clientWidth) return;
      map = P.create(holder, {
        note,
        recenter: fit,
        style: feature => {
          const code = feature.properties.com_istat_code;
          if (code === requestCode()) return { weight: 3, opacity: 1, fill: true, fillOpacity: 0.25 };
          if (cards.some(c => c.dataset.mapRemote !== 'true' && c.dataset.mapCode === code)) {
            const green = getComputedStyle(holder).getPropertyValue('--primary').trim() || 'green';
            const chosen = code === selected.dataset.mapCode;
            return { color: green, weight: chosen ? 3 : 1.5, opacity: 1, fill: true, fillColor: green, fillOpacity: chosen ? 0.22 : 0.08 };
          }
          return {};
        }
      });
      if (!map) return;
      layer = L.layerGroup().addTo(map);
      map.on('zoomend', draw);
      if (points().length) { fitted = true; fit(); }
    }

    links.forEach(a => a.addEventListener('click', event => {
      event.preventDefault();
      select(cards.find(c => c.dataset.offer === a.dataset.rank), true);
    }));
    const workflow = root.closest('#g3-workflow-content');
    const reject = workflow?.querySelector('form.g3-final-decision input[name="operation"][value="reject"]')?.closest('form')?.closest('details');
    if (reject) {
      const foot = make('div', 'v565-foot');
      foot.append(make('span', '', 'Nessuna soluzione?'), button('secondary-button', 'Rifiuta richiesta', () => { reject.open = true; reject.scrollIntoView({ block: 'center' }); reject.querySelector('select,button')?.focus(); }));
      board.querySelector('.v367-rank').append(foot);
    }

    /* The panel may still be inside an inactive tab: build the map as soon as it has a size. */
    const resize = new ResizeObserver(() => { if (!holder.clientWidth) return; setup(); if (!fitted && points().length) { fitted = true; fit(); } });
    resize.observe(holder);
    instances.set(root, () => { resize.disconnect(); map?.remove(); map = null; });
    select(selected, false);
    P.boundaries().then(geo => {
      for (const feature of geo.features) byCode.set(feature.properties.com_istat_code, feature);
      centres.clear(); setup(); map?.restyle(); fit();
    }).catch(() => { note.textContent = 'Confini comunali non disponibili: le posizioni indicative non possono essere mostrate.'; setup(); });
  }

  function init(root) {
    const P = window.PicusMap;
    if (root.matches('.g3-matching-panel')) return initBoard(root);
    if (instances.has(root) || !P) return;
        const rows = [...root.querySelectorAll('[data-offer-row][data-map-code]')];
    const anchor = root.querySelector('#g3-offers-list');
    if (!anchor || !rows.length) return;

    const panel = make('details', 'v356-territory'); panel.open = true;
    const summary = make('summary', 'v356-summary'); const total = make('span', 'v356-summary-count');
    summary.append(make('strong', '', 'Mappa degli erogatori'), total);
    const layout = make('div', 'v366-layout');
    const left = make('div', 'v366-map-column'); const frame = make('div', 'v366-frame');
    const holder = make('div', 'v366-map'); holder.setAttribute('role', 'region'); holder.setAttribute('aria-label', 'Mappa degli erogatori'); holder.tabIndex = -1;
    const note = make('p', 'v361-note'); note.setAttribute('role', 'status');
    const legend = make('ul', 'v366-legend'); legend.setAttribute('aria-label', 'Legenda');
    for (const [kind, label, text] of [['precise', 'OPT, posizione precisa', ''], ['approx', 'OPT, posizione approssimativa', ''],
      ['indicative', 'Posizione indicativa del comune', ''], ['professional', 'Operatore professionale (comune)', 'P'], ['selected', 'Selezionato', '']]) {
      const li = make('li'); const dot = make('i', 'v366-dot', text); dot.dataset.kind = kind; li.append(dot, label); legend.append(li);
    }
    for (const [cls, label] of [['v366-line', 'Verde: comuni con offerte']]) {
      const li = make('li'); li.append(make('i', cls), label); legend.append(li);
    }
    frame.append(holder); left.append(frame, legend, note);
    const side = make('div', 'v366-side'); side.append(make('h3', 'v356-side-title', 'Offerte sulla mappa'));
    const list = make('ul', 'v366-results'); side.append(list);
    layout.append(left, side); panel.append(summary, layout); anchor.before(panel);

    let map = null, layer = null, geo = null, selected = null, fitted = '', town = '';
    const byCode = new Map(), byName = new Map(), centres = new Map();
    const codeOf = row => byCode.has(row.dataset.mapCode) ? row.dataset.mapCode : byName.get(DEMO[row.dataset.mapCode])?.com_istat_code || '';
    const centre = code => {
      if (!centres.has(code)) centres.set(code, byCode.has(code) ? P.representative(byCode.get(code).feature) : null);
      return centres.get(code);
    };
    const kindOf = row => (row.querySelector('.g3-provider-name p')?.textContent || '').includes('Professionista') ? 'professional' : 'opt';
    const title = row => row.querySelector('h3')?.textContent.trim() || 'Risultato';
    function place(row) {
      if (row.dataset.mapRemote === 'true') return { precision: 'remote', at: null };
      if (row.dataset.mapLat) return { precision: row.dataset.mapPrecision, at: [Number(row.dataset.mapLat), Number(row.dataset.mapLon)] };
      const at = centre(codeOf(row));
      return { precision: at ? 'indicative' : 'none', at };
    }
    const townName = row => byCode.get(codeOf(row))?.name || '';
    const visible = () => rows.filter(row => !row.hidden && !row.closest('[hidden]'));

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
    }

    function points() {
      return visible().map(row => place(row).at).filter(Boolean);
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
      row.scrollIntoView({ block: 'center' });
      const target = row.querySelector('a[href],button:not([disabled]):not([hidden])');
      if (target?.getClientRects().length) target.focus({ preventScroll: true });
      else { row.tabIndex = -1; row.focus({ preventScroll: true }); }
    }

    function render() {
      if (!root.isConnected) return;
      const active = visible();
      total.textContent = `${active.length} ${active.length === 1 ? 'offerta' : 'offerte'}`;
      list.replaceChildren();
      if (!active.length) list.append(make('li', 'v361-note', 'Nessun risultato per i filtri correnti.'));
      for (const row of active) {
        const where = place(row);
        const li = make('li', 'v356-result-row' + (row === selected ? ' is-focused' : '')); li.source = row;
        const copy = make('div', 'v356-result-copy');
        copy.append(button('v366-result-name', title(row), () => focus(row, true)),
          make('span', '', [kindOf(row) === 'professional' ? 'Operatore professionale' : 'OPT erogatrice', where.precision === 'remote' ? '' : townName(row)].filter(Boolean).join(', ')),
          make('span', 'v366-item-meta', PLACE[where.precision]));
        li.append(copy, button('secondary-button v356-go', 'Mostra in elenco', () => { focus(row, false); show(row); }));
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
