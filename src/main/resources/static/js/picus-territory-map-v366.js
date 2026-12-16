/* V36.6 - organisations map. Markers come from the rows already rendered by the server: no coordinates are invented. */
'use strict';
(() => {
  const root = document.querySelector('[data-territory]');
  const holder = root?.querySelector('[data-map]');
  if (!holder) return;
  const rows = [...root.querySelectorAll('[data-list-row]')];
  const list = root.querySelector('.v366-list');
  const note = root.querySelector('[data-map-note]');
  const detail = root.querySelector('[data-detail]');
  const form = root.querySelector('[data-detail-form]');
  const actionTemplate = form.getAttribute('action');
  const point = row => row.dataset.lat ? [Number(row.dataset.lat), Number(row.dataset.lon)] : null;
  const el = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text) e.textContent = text; return e; };
  let map = null, layer = null, selected = null, fitted = '';

  const icon = (kind, text) => L.divIcon({ className: 'v366-marker', html: `<i class="v366-dot" data-kind="${kind}">${text || ''}</i>`, iconSize: [36, 36], iconAnchor: [18, 18] });

  /* Leaflet markers are focusable but do not activate from the keyboard on their own. */
  function marker(at, options, action) {
    const m = L.marker(at, options).addTo(layer);
    m.getElement().addEventListener('keydown', event => {
      if (event.key !== 'Enter' && event.key !== ' ') return;
      event.preventDefault();
      action(true);
    });
    m.on('click', () => action(false));
  }

  /* Grid clustering in screen pixels: enough for a few hundred points, no extra library. */
  function draw() {
    if (!map) return;
    layer.clearLayers();
    const cells = new Map();
    rows.filter(row => !row.hidden && point(row) && row !== selected).forEach(row => {
      const px = map.project(point(row), map.getZoom());
      const key = `${Math.floor(px.x / 48)}:${Math.floor(px.y / 48)}`;
      if (!cells.has(key)) cells.set(key, []);
      cells.get(key).push(row);
    });
    cells.forEach(group => {
      if (group.length === 1) return pin(group[0], group[0].dataset.precision);
      const bounds = L.latLngBounds(group.map(point));
      const label = `${group.length} organizzazioni vicine`;
      marker(bounds.getCenter(), { icon: icon('cluster', group.length), title: label, alt: label }, () => {
        if (map.getZoom() < map.getMaxZoom() && !bounds.getNorthEast().equals(bounds.getSouthWest())) {
          map.fitBounds(bounds, { padding: [48, 48], maxZoom: map.getMaxZoom() });
          return;
        }
        const box = el('div', 'v366-cluster-list');
        group.forEach(row => {
          const b = el('button', 'secondary-button', row.dataset.name);
          b.type = 'button';
          b.addEventListener('click', () => { map.closePopup(); select(row, true); });
          box.append(b);
        });
        L.popup().setLatLng(bounds.getCenter()).setContent(box).openOn(map);
      });
    });
    if (selected && !selected.hidden && point(selected)) pin(selected, 'selected');
  }

  function pin(row, kind) {
    const label = `${row.dataset.name}. ${row.dataset.precisionLabel}`;
    marker(point(row), { icon: icon(kind), title: label, alt: label, zIndexOffset: kind === 'selected' ? 1000 : 0 }, keyboard => {
      select(row, false);
      if (keyboard) detail.querySelector('[data-detail-name]').focus();
    });
  }

  function select(row, move) {
    selected?.querySelector('[data-select]').removeAttribute('aria-current');
    selected = row;
    detail.hidden = !row;
    if (!row) return draw();
    row.querySelector('[data-select]').setAttribute('aria-current', 'true');
    const d = row.dataset;
    detail.querySelector('[data-detail-name]').textContent = d.name;
    detail.querySelector('[data-detail-address]').textContent = d.address;
    const badge = detail.querySelector('[data-detail-precision]');
    badge.textContent = d.precisionLabel;
    badge.dataset.tone = d.precision === 'precise' ? 'ok' : d.precision === 'none' ? 'neutral' : 'warn';
    const link = detail.querySelector('[data-detail-link]');
    link.href = `${link.dataset.base}/${d.id}`;
    form.action = actionTemplate.replace('00000000-0000-0000-0000-000000000000', d.id);
    form.elements.version.value = d.version || '';
    form.elements.municipalityCode.value = d.code || '';
    form.elements.municipalityCode.dispatchEvent(new Event('change', { bubbles: true }));
    if (map && move && point(row)) map.setView(point(row), Math.max(map.getZoom(), 15), { animate: false });
    draw();
    list.scrollTop += row.getBoundingClientRect().top - list.getBoundingClientRect().top - 8;
  }

  function fit() {
    if (!map) return;
    const points = rows.filter(row => !row.hidden).map(point).filter(Boolean);
    const signature = points.join('|');
    if (signature === fitted) return draw();
    fitted = signature;
    if (points.length) map.fitBounds(points, { padding: [32, 32], maxZoom: 15, animate: false });
    draw();
  }

  rows.forEach(row => row.querySelector('[data-select]').addEventListener('click', () => {
    select(row, true);
    detail.querySelector('[data-detail-name]').focus();
  }));
  root.querySelector('[data-detail-close]').addEventListener('click', () => {
    const button = selected?.querySelector('[data-select]');
    select(null);
    button?.focus();
  });
  let queued = 0;
  new MutationObserver(() => {
    cancelAnimationFrame(queued);
    queued = requestAnimationFrame(() => { if (selected?.hidden) select(null); fit(); });
  }).observe(list, { subtree: true, attributes: true, attributeFilter: ['hidden'] });

  function fromHash() {
    const row = location.hash.startsWith('#opt-') && rows.find(r => r.id === location.hash.slice(1));
    if (row) select(row, true);
  }
  window.addEventListener('hashchange', fromHash);

  if (!window.L) {
    holder.hidden = true;
    note.textContent = 'Cartografia non disponibile. L’elenco delle organizzazioni resta consultabile.';
    return fromHash();
  }
  map = L.map(holder, { scrollWheelZoom: false, minZoom: 8, maxZoom: 17 }).setView([40.85, 14.9], 9);
  const esri = name => L.tileLayer(`https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/${name}/MapServer/tile/{z}/{y}/{x}`,
    { maxNativeZoom: 16, maxZoom: 17, referrerPolicy: 'strict-origin-when-cross-origin', attribution: 'Tiles © Esri' });
  const base = esri('World_Light_Gray_Base').addTo(map);
  esri('World_Light_Gray_Reference').addTo(map);
  base.on('tileerror', () => { note.textContent = 'Cartografia Esri non disponibile: restano visibili confini, marker ed elenco.'; });
  layer = L.layerGroup().addTo(map);
  map.on('zoomend', draw);
  const orange = getComputedStyle(root).getPropertyValue('--brand-orange').trim() || 'orange';
  fetch(root.dataset.boundaries, { credentials: 'same-origin' })
    .then(response => { if (!response.ok) throw new Error(String(response.status)); return response.json(); })
    .then(data => {
      L.geoJSON(data, { interactive: false, renderer: L.canvas(), style: { color: orange, weight: 0.8, opacity: 0.7, fill: false } }).addTo(map);
      map.attributionControl.addAttribution('Confini ISTAT 2023');
    })
    .catch(() => { note.textContent = 'Confini comunali non disponibili.'; });
  new ResizeObserver(() => map.invalidateSize({ pan: false })).observe(holder);
  fit();
  fromHash();
})();
