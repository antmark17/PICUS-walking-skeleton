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
  let map = null, layer = null, selected = null, fitted = '';

  let town = '';
  const P = window.PicusMap;

  function pin(row, kind) {
    const label = `${row.dataset.name}. ${row.dataset.precisionLabel}`;
    P.marker(layer, point(row), { icon: P.icon(kind, ''), title: label, alt: label, zIndexOffset: kind === 'selected' ? 1000 : 0 }, keyboard => {
      select(row, false);
      if (keyboard) detail.querySelector('[data-detail-name]').focus();
    });
  }

  function draw() {
    if (!map) return;
    layer.clearLayers();
    P.cluster(map, layer, rows.filter(row => !row.hidden && point(row) && row !== selected), {
      at: point, label: row => row.dataset.name,
      pin: (row, chosen) => chosen ? select(row, true) : pin(row, row.dataset.precision)
    });
    if (selected && !selected.hidden && point(selected)) pin(selected, 'selected');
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

  map = P?.create(holder, {
    note,
    recenter: () => { fitted = ''; fit(); },
    style: feature => feature.properties.com_istat_code === town ? { weight: 2.5, opacity: 1, fill: true, fillOpacity: 0.25 } : {}
  });
  if (!map) return fromHash();
  layer = L.layerGroup().addTo(map);
  map.on('zoomend', draw);

  /* The municipality register below drives the same filter and highlights the area. */
  const filter = root.querySelector('[data-list-filter=municipality]');
  function highlight(code) {
    town = code;
    map.restyle();
    if (!code) return;
    P.boundaries().then(geo => {
      const feature = geo.features.find(f => f.properties.com_istat_code === code);
      if (feature) map.fitBounds(L.geoJSON(feature).getBounds(), { padding: [24, 24], animate: false });
    });
  }
  filter.addEventListener('change', () => requestAnimationFrame(() => requestAnimationFrame(() => highlight(filter.value))));
  document.querySelectorAll('[data-show-town]').forEach(button => button.addEventListener('click', () => {
    filter.value = button.dataset.showTown;
    filter.dispatchEvent(new Event('change', { bubbles: true }));
    root.scrollIntoView({ block: 'start' });
    holder.focus({ preventScroll: true });
  }));
  fit();
  fromHash();
})();
