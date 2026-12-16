/* V36.6 - base shared by the territory map and the candidate map: tiles, ISTAT boundaries, controls, clustering. */
'use strict';
window.PicusMap = (() => {
  const script = document.currentScript?.src;
  const boundaryUrl = script ? new URL('../assets/picus-geo/campania-municipalities-2023.geojson', script).href
    : '/assets/picus-geo/campania-municipalities-2023.geojson';
  let data;
  const boundaries = () => data ||= fetch(boundaryUrl, { credentials: 'same-origin' })
    .then(r => { if (!r.ok) throw new Error(String(r.status)); return r.json(); });

  const svg = path => `<svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" aria-hidden="true">${path}</svg>`;
  const CENTER = '<circle cx="12" cy="12" r="7"/><circle cx="12" cy="12" r="1.5"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3"/>';
  const FULL = '<path d="M8 3H5a2 2 0 0 0-2 2v3M16 3h3a2 2 0 0 1 2 2v3M8 21H5a2 2 0 0 1-2-2v-3M16 21h3a2 2 0 0 0 2-2v-3"/>';

  function color(element, name, fallback) {
    return getComputedStyle(element).getPropertyValue(name).trim() || fallback;
  }

  /** One cartographic style for every map of the application. */
  function tiles(map, onError) {
    const esri = name => L.tileLayer(`https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/${name}/MapServer/tile/{z}/{y}/{x}`,
      { maxNativeZoom: 16, maxZoom: 17, referrerPolicy: 'strict-origin-when-cross-origin', attribution: 'Tiles © Esri' });
    esri('World_Light_Gray_Base').on('tileerror', () => onError?.()).addTo(map);
    esri('World_Light_Gray_Reference').addTo(map);
  }

  // The selected municipality inherits the orange outline from the ISTAT layer.
  const selectedTown = (weight = 3) => ({ weight, opacity: 1, fill: true, fillOpacity: 0.25 });

  /** Returns null when Leaflet is missing: the caller keeps its list usable. */
  function create(holder, { note, recenter, style, tileError, zoomSnap = 1 }) {
    if (!window.L) {
      holder.hidden = true;
      note.textContent = 'Cartografia non disponibile. L’elenco resta consultabile.';
      return null;
    }
    const map = L.map(holder, { zoomSnap, scrollWheelZoom: false, minZoom: 8, maxZoom: 17 }).setView([40.85, 14.9], 9);
    tiles(map, () => { note.textContent = tileError || 'Cartografia Esri non disponibile: restano visibili confini, marker ed elenco.'; });

    const tools = L.control({ position: 'topright' });
    tools.onAdd = () => {
      const bar = L.DomUtil.create('div', 'leaflet-bar v366-tools');
      const add = (label, icon, action) => {
        const b = L.DomUtil.create('button', 'v366-tool', bar);
        b.type = 'button'; b.title = label; b.setAttribute('aria-label', label); b.innerHTML = svg(icon);
        L.DomEvent.on(b, 'click', L.DomEvent.stop).on(b, 'click', () => action(b));
        return b;
      };
      add('Ricentra la mappa', CENTER, recenter);
      const frame = holder.parentElement;
      if (frame.requestFullscreen) {
        const full = add('Schermo intero', FULL, () => document.fullscreenElement === frame ? document.exitFullscreen() : frame.requestFullscreen());
        frame.addEventListener('fullscreenchange', () => full.setAttribute('aria-pressed', String(document.fullscreenElement === frame)));
      }
      L.DomEvent.disableClickPropagation(bar);
      return bar;
    };
    tools.addTo(map);

    const orange = color(holder, '--brand-orange', 'orange');
    let shapes = null;
    boundaries().then(geo => {
      shapes = L.geoJSON(geo, { interactive: false, renderer: L.canvas(), style: f => ({ color: orange, weight: 0.8, opacity: 0.7, fill: false, ...style?.(f) }) }).addTo(map);
      map.attributionControl.addAttribution('Confini ISTAT 2023');
    }).catch(() => { note.textContent = 'Confini comunali non disponibili.'; });
    const resize = new ResizeObserver(() => {
      if (holder.clientWidth) map.invalidateSize({ pan: false });
    });
    resize.observe(holder);
    map.once('unload', () => resize.disconnect());
    map.restyle = () => shapes?.eachLayer(layer => layer.setStyle({ color: orange, weight: 0.8, opacity: 0.7, fill: false, ...style?.(layer.feature) }));
    return map;
  }

  const icon = (kind, text = '', extra = '') =>
    L.divIcon({ className: 'v366-marker', html: `<i class="v366-dot" data-kind="${kind}" ${extra}>${text}</i>`, iconSize: [36, 36], iconAnchor: [18, 18] });

  /* Leaflet markers are focusable but do not activate from the keyboard on their own. */
  function marker(layer, at, options, action) {
    const m = L.marker(at, options).addTo(layer);
    m.getElement().addEventListener('keydown', event => {
      if (event.key !== 'Enter' && event.key !== ' ') return;
      event.preventDefault();
      action(true);
    });
    m.on('click', () => action(false));
    return m;
  }

  /* Grid clustering in screen pixels: enough for a few hundred points, no extra library. */
  function cluster(map, layer, items, { at, label, pin }) {
    const cells = new Map();
    items.forEach(item => {
      const px = map.project(at(item), map.getZoom());
      const key = `${Math.floor(px.x / 48)}:${Math.floor(px.y / 48)}`;
      if (!cells.has(key)) cells.set(key, []);
      cells.get(key).push(item);
    });
    cells.forEach(group => {
      if (group.length === 1) return pin(group[0]);
      const bounds = L.latLngBounds(group.map(at));
      const text = `${group.length} organizzazioni o erogatori vicini`;
      marker(layer, bounds.getCenter(), { icon: icon('cluster', group.length), title: text, alt: text }, () => {
        if (map.getZoom() < map.getMaxZoom() && !bounds.getNorthEast().equals(bounds.getSouthWest())) {
          map.fitBounds(bounds, { padding: [48, 48], maxZoom: map.getMaxZoom() });
          return;
        }
        const box = document.createElement('div');
        box.className = 'v366-cluster-list';
        group.forEach(item => {
          const b = document.createElement('button');
          b.type = 'button'; b.className = 'secondary-button'; b.textContent = label(item);
          b.addEventListener('click', () => { map.closePopup(); pin(item, true); });
          box.append(b);
        });
        L.popup().setLatLng(bounds.getCenter()).setContent(box).openOn(map);
      });
    });
  }

  /** A point certainly inside the municipality: an indication of the area, never a seat. */
  function representative(feature) {
    const g = feature.geometry;
    const ring = (g.type === 'Polygon' ? [g.coordinates] : g.coordinates).map(p => p[0])
      .sort((a, b) => b.length - a.length)[0];
    const lat = ring.reduce((s, p) => s + p[1], 0) / ring.length;
    const cuts = [];
    for (let i = 1; i < ring.length; i++) {
      const [a, b] = [ring[i - 1], ring[i]];
      if ((a[1] > lat) !== (b[1] > lat)) cuts.push(a[0] + (lat - a[1]) * (b[0] - a[0]) / (b[1] - a[1]));
    }
    cuts.sort((a, b) => a - b);
    let best = [ring[0][0], ring[0][0]];
    for (let i = 0; i + 1 < cuts.length; i += 2) if (cuts[i + 1] - cuts[i] > best[1] - best[0]) best = [cuts[i], cuts[i + 1]];
    return [lat, (best[0] + best[1]) / 2];
  }

  return { boundaries, tiles, selectedTown, create, icon, marker, cluster, representative };
})();
