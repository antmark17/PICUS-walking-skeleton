/* US-INT-01/02: luogo dell'appuntamento. La mappa e un aiuto: l'indirizzo scritto resta sempre il dato di riferimento. */
(() => {
  'use strict';
  const CAMPANIA = [40.85, 14.9];
  const TILES = 'https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}';

  const el = (tag, cls, text) => {
    const node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text !== undefined) node.textContent = text;
    return node;
  };
  const coordinate = value => value === undefined || value === null || value === '' ? null : Number(value);
  const marker = approximate => window.L.divIcon({
    className: 'appt-marker' + (approximate ? ' appt-marker--approx' : ''), iconSize: [22, 22], iconAnchor: [11, 11]
  });

  function createMap(holder, center, zoom, onTileError) {
    const map = window.L.map(holder, { scrollWheelZoom: false, maxZoom: 19 }).setView(center, zoom);
    window.L.tileLayer(TILES, { maxZoom: 19, referrerPolicy: 'strict-origin-when-cross-origin', attribution: 'Tiles © Esri' })
      .on('tileerror', onTileError).addTo(map);
    // Il contenitore puo essere stato appena mostrato in un pannello o in un dettaglio.
    new ResizeObserver(() => map.invalidateSize()).observe(holder);
    return map;
  }

  /* ------------------------------------------------------------ consultazione ---- */
  const rendered = new WeakSet();

  function showPlace(host) {
    rendered.add(host);
    host.replaceChildren();
    const latitude = coordinate(host.dataset.lat), longitude = coordinate(host.dataset.lon);
    const approximate = host.dataset.approx === 'true';
    const link = el('a', 'appt-external', 'Apri in OpenStreetMap');
    link.target = '_blank';
    link.rel = 'noopener noreferrer';
    if (latitude === null || longitude === null) {
      link.textContent = 'Cerca l’indirizzo su OpenStreetMap';
      link.href = 'https://www.openstreetmap.org/search?query=' + encodeURIComponent(host.dataset.label || '');
      host.append(el('p', 'appt-precision', 'Posizione sulla mappa non indicata.'), link);
      return;
    }
    link.href = `https://www.openstreetmap.org/?mlat=${latitude}&mlon=${longitude}#map=17/${latitude}/${longitude}`;
    const note = el('p', 'appt-precision', approximate ? 'Posizione approssimativa: segui l’indirizzo.' : 'Posizione indicata dal Banco.');
    if (!window.L) { host.append(note, link); return; }
    const holder = el('div', 'appt-map');
    holder.setAttribute('role', 'img');
    holder.setAttribute('aria-label', 'Mappa del luogo: ' + (host.dataset.label || ''));
    host.append(holder, note, link);
    const map = createMap(holder, [latitude, longitude], approximate ? 15 : 17,
      () => { note.textContent = 'Cartografia non disponibile: fa fede l’indirizzo.'; });
    window.L.marker([latitude, longitude], { icon: marker(approximate), keyboard: false }).addTo(map);
  }

  const visibility = new IntersectionObserver(entries => entries.forEach(entry => {
    if (entry.isIntersecting && !rendered.has(entry.target)) showPlace(entry.target);
  }));

  /* ---------------------------------------------------------------- selezione ---- */
  const prepared = new WeakSet();

  function setupPicker(picker) {
    prepared.add(picker);
    const form = picker.closest('form');
    if (!form) return;
    const town = form.querySelector('select[name=municipalityCode]');
    const venue = form.querySelector('input[name=venue]');
    const lat = picker.querySelector('input[name=latitude]');
    const lon = picker.querySelector('input[name=longitude]');
    const approx = picker.querySelector('input[name=positionApproximate]');
    const holder = picker.querySelector('[data-appt-canvas]');
    const query = picker.querySelector('[data-appt-query]');
    const results = picker.querySelector('[data-appt-results]');
    const status = picker.querySelector('[data-appt-status]');
    const clear = picker.querySelector('[data-appt-clear]');
    const propose = picker.querySelector('[data-appt-propose]');
    let map = null, pin = null, proposal = 0;

    const say = text => { status.textContent = text; };
    const offer = text => {
      propose.hidden = !text;
      if (text) { propose.textContent = `Usa «${text}» come indirizzo`; propose.dataset.address = text; }
    };
    const current = () => lat.value && lon.value ? [Number(lat.value), Number(lon.value)] : null;

    function place(point, approximate, move = true) {
      lat.value = point[0].toFixed(6);
      lon.value = point[1].toFixed(6);
      approx.value = String(approximate);
      clear.hidden = false;
      if (map) {
        if (!pin) {
          pin = window.L.marker(point, { draggable: true, icon: marker(approximate), title: 'Trascina per correggere' }).addTo(map);
          pin.on('dragend', () => pick(pin.getLatLng()));
        } else {
          pin.setLatLng(point).setIcon(marker(approximate));
        }
        if (move) map.setView(point, approximate ? 16 : 18);
      }
      say(approximate ? 'Posizione approssimativa: trascina il punto sull’ingresso.' : 'Posizione selezionata.');
    }

    async function pick(latlng) {
      place([latlng.lat, latlng.lng], false, false);
      offer('');
      const ticket = ++proposal;
      if (!town.value) return;
      try {
        const response = await fetch(`/banco/api/location/reverse?istat=${encodeURIComponent(town.value)}&lat=${lat.value}&lon=${lon.value}`);
        if (!response.ok) return;
        const body = await response.json();
        if (ticket !== proposal) return;
        if (!body.label) say('Posizione selezionata. Nessun indirizzo trovato nel punto: scrivilo a mano.');
        else if (!venue.value.trim()) { venue.value = body.label; say('Posizione selezionata: indirizzo compilato, controllalo.'); }
        else if (venue.value.trim() !== body.label) offer(body.label);
      } catch (_) { say('Posizione selezionata. Indirizzo non recuperato: resta quello scritto.'); }
    }

    async function search() {
      results.replaceChildren();
      offer('');
      if (!town.value) { say('Scegli prima il comune.'); town.focus(); return; }
      const text = query.value.trim();
      if (text.length < 3) { say('Scrivi almeno tre lettere della via, con il civico se lo conosci.'); return; }
      say('Ricerca in corso…');
      try {
        const response = await fetch(`/banco/api/location/search?istat=${encodeURIComponent(town.value)}&q=${encodeURIComponent(text)}`);
        if (!response.ok) throw new Error();
        const body = await response.json();
        if (!body.available) { say('Ricerca indirizzi non disponibile: scrivi l’indirizzo e, se vuoi, indica il punto sulla mappa.'); return; }
        if (!body.items.length) { say('Nessun risultato. Indica il punto sulla mappa o scrivi l’indirizzo a mano.'); return; }
        say('Scegli un risultato.');
        body.items.forEach(item => {
          const button = el('button', 'appt-result', item.label + (item.approximate ? ' · posizione approssimativa' : ''));
          button.type = 'button';
          button.addEventListener('click', () => {
            venue.value = item.label;
            results.replaceChildren();
            place([item.latitude, item.longitude], item.approximate);
          });
          const row = el('li');
          row.append(button);
          results.append(row);
        });
      } catch (_) { say('Ricerca non riuscita: scrivi l’indirizzo a mano.'); }
    }

    function reset(message) {
      lat.value = lon.value = approx.value = '';
      if (pin) { pin.remove(); pin = null; }
      clear.hidden = true;
      offer('');
      say(message);
    }

    function build() {
      if (map || !window.L) return;
      const point = current();
      map = createMap(holder, point || CAMPANIA, point ? 17 : 9,
        () => say('Cartografia non disponibile: scrivi l’indirizzo a mano.'));
      map.on('click', event => pick(event.latlng));
      if (point) place(point, approx.value === 'true');
      else centreOnTown();
    }

    async function centreOnTown() {
      if (!map || !town.value || current()) return;
      // Prima la selezione del comune, poi il punto: il confine arriva dai dati gia usati dalla mappa dei candidati.
      try {
        const response = await fetch('/banco/api/location/centre?istat=' + encodeURIComponent(town.value));
        if (response.ok) { const body = await response.json(); if (body.latitude !== null) map.setView([body.latitude, body.longitude], 14); }
      } catch (_) { /* la mappa resta sulla regione */ }
    }

    clear.hidden = !current();
    clear.addEventListener('click', () => reset('Posizione rimossa. L’appuntamento si salva anche senza.'));
    propose.addEventListener('click', () => { venue.value = propose.dataset.address || venue.value; offer(''); });
    picker.querySelector('[data-appt-search]').addEventListener('click', search);
    query.addEventListener('keydown', event => { if (event.key === 'Enter') { event.preventDefault(); search(); } });
    town.addEventListener('change', () => { if (current()) reset('Comune cambiato: indica di nuovo il punto.'); centreOnTown(); });
    if (!window.L) { say('Mappa non disponibile: scrivi l’indirizzo a mano.'); return; }
    new IntersectionObserver(entries => entries.forEach(entry => { if (entry.isIntersecting) build(); })).observe(holder);
  }

  /* I pannelli laterali creano i contenuti dopo il caricamento: si osservano anche quelli. */
  function scan(root) {
    root.querySelectorAll('[data-appt-place]').forEach(node => visibility.observe(node));
    root.querySelectorAll('[data-appt-picker]').forEach(node => { if (!prepared.has(node)) setupPicker(node); });
  }
  const start = () => {
    scan(document);
    let frame = 0;
    new MutationObserver(() => { if (!frame) frame = requestAnimationFrame(() => { frame = 0; scan(document); }); })
      .observe(document.body, { childList: true, subtree: true });
  };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
  else start();
})();
