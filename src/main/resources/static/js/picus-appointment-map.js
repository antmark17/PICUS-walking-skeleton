/* US-INT-01/02: luogo dell'appuntamento. La mappa e un aiuto: l'indirizzo scritto resta sempre il dato di riferimento. */
(() => {
  'use strict';
  const CAMPANIA = [40.85, 14.9];

  const el = (tag, cls, text) => {
    const node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text !== undefined) node.textContent = text;
    return node;
  };
  const coordinate = value => value === undefined || value === null || value === '' ? null : Number(value);
  const marker = approximate => window.L.divIcon({
    className: 'appt-marker' + (approximate ? ' appt-marker--approx' : ''), iconSize: [28, 28], iconAnchor: [14, 28],
    html: '<svg viewBox="0 0 24 24" width="28" height="28" aria-hidden="true"><path d="M12 22s7-6.200 7-12a7 7 0 1 0-14 0c0 5.800 7 12 7 12z"/><circle cx="12" cy="10" r="2.600"/></svg>'
  });

  /* Stesso fondo cartografico della mappa dei candidati (PicusMap.tiles). */
  function createMap(holder, center, zoom, onTileError) {
    const map = window.L.map(holder, { scrollWheelZoom: false, minZoom: 8, maxZoom: 17 }).setView(center, zoom);
    window.PicusMap.tiles(map, onTileError);
    const tools = window.L.control({position: 'topright'});
    tools.onAdd = () => {
      const bar = el('div', 'leaflet-bar appt-tools');
      window.L.DomEvent.disableClickPropagation(bar);
      function action(label, symbol, run) {
        const button = el('button', '', symbol);
        button.type = 'button';
        button.title = label;
        button.setAttribute('aria-label', label);
        button.addEventListener('click', run);
        bar.append(button);
      }
      action('Ricentra la mappa', '◎', () => map.setView(holder.picusCenter || center, zoom));
      if (document.fullscreenEnabled) {
        action('Attiva o disattiva lo schermo intero', '⛶', () =>
          document.fullscreenElement === holder ? document.exitFullscreen() : holder.requestFullscreen());
      }
      return bar;
    };
    tools.addTo(map);
    // Il contenitore puo essere stato appena mostrato in un pannello o in un dettaglio.
    new ResizeObserver(() => { if (holder.clientWidth) map.invalidateSize({ pan: false }); }).observe(holder);
    return map;
  }

  /* ------------------------------------------------------------ consultazione ---- */
  const rendered = new WeakSet();

  function showPlace(host) {
    rendered.add(host);
    host.replaceChildren();
    const latitude = coordinate(host.dataset.lat), longitude = coordinate(host.dataset.lon);
    const approximate = host.dataset.approx === 'true';
    const link = el('a', 'secondary-button appt-external', 'Apri in Google Maps');
    link.target = '_blank';
    link.rel = 'noopener noreferrer';
    const located = latitude !== null && longitude !== null;
    const query = located && !approximate ? `${latitude},${longitude}` : host.dataset.label;
    link.href = 'https://www.google.com/maps/search/?api=1&query=' + encodeURIComponent(query || '');
    const actions = el('div', 'appt-actions');
    if (query) actions.append(link);
    const drawer = host.closest('[data-appointment-drawer]');
    const calendar = drawer?.querySelector('[data-drawer-actions] .appt-ics') || (host.nextElementSibling?.matches('.appt-ics') ? host.nextElementSibling
      : host.parentElement.nextElementSibling?.matches('.appt-ics') ? host.parentElement.nextElementSibling : null);
    if (calendar) actions.append(calendar);
    if (!located) {
      host.append(el('p', 'appt-precision', 'Posizione non verificata. Cerca per indirizzo.'), actions);
      return;
    }
    const note = el('p', 'appt-precision', approximate ? 'Posizione approssimativa: fa fede l’indirizzo.' : '');
    if (!window.L || !window.PicusMap) { host.append(note, actions); return; }
    const holder = el('div', 'appt-map');
    holder.setAttribute('role', 'region');
    holder.setAttribute('aria-label', 'Mappa del luogo: ' + (host.dataset.label || ''));
    host.append(holder, note, actions);
    const map = createMap(holder, [latitude, longitude], approximate ? 15 : 16,
      () => {
        note.textContent = approximate
          ? 'Posizione approssimativa. Cartografia non disponibile. Fa fede l’indirizzo.'
          : 'Cartografia non disponibile. Fa fede l’indirizzo.';
      });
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
    const venue = picker.querySelector('input[name=venue]');
    const lat = picker.querySelector('input[name=latitude]');
    const lon = picker.querySelector('input[name=longitude]');
    const approx = picker.querySelector('input[name=positionApproximate]');
    const holder = picker.querySelector('[data-appt-canvas]');
    const list = picker.querySelector('[data-appt-results]');
    const status = picker.querySelector('[data-appt-status]');
    const clear = picker.querySelector('[data-appt-clear]');
    const propose = picker.querySelector('[data-appt-propose]');
    let map = null, pin = null, ticket = 0, timer = 0, active = -1;
    /* Testo a cui il punto e legato quando viene da un suggerimento o dalla sede; null se indicato a mano. */
    let anchor = null;

    const say = text => { status.textContent = text; };
    const offer = text => {
      propose.hidden = !text;
      if (text) { propose.textContent = `Usa «${text}»`; propose.dataset.address = text; }
    };
    const current = () => lat.value && lon.value ? [Number(lat.value), Number(lon.value)] : null;

    function drawPin(point, approximate) {
      if (!map) return;
      if (!pin) {
        map.getContainer().picusCenter = point;
        pin = window.L.marker(point, { draggable: true, icon: marker(approximate), title: 'Trascina per correggere' }).addTo(map);
        pin.on('dragend', () => pick(pin.getLatLng()));
      } else {
        map.getContainer().picusCenter = point;
        pin.setLatLng(point).setIcon(marker(approximate));
      }
    }

    function place(point, approximate, move = true) {
      lat.value = point[0].toFixed(6);
      lon.value = point[1].toFixed(6);
      approx.value = String(approximate);
      clear.hidden = false;
      drawPin(point, approximate);
      if (map && move) map.setView(point, approximate ? 15 : 16);
      say(approximate ? 'Posizione approssimativa: trascina il punto sull’ingresso.' : 'Posizione sulla mappa impostata.');
    }

    function removePoint(message) {
      lat.value = lon.value = approx.value = '';
      anchor = null;
      if (pin) { pin.remove(); pin = null; }
      clear.hidden = true;
      offer('');
      say(message);
    }

    async function pick(latlng) {
      close();
      anchor = null;
      place([latlng.lat, latlng.lng], false, false);
      offer('');
      const mine = ++ticket;
      if (!town.value) return;
      try {
        const response = await fetch(`/banco/api/location/reverse?istat=${encodeURIComponent(town.value)}&lat=${lat.value}&lon=${lon.value}`);
        if (!response.ok) return;
        const body = await response.json();
        if (mine !== ticket || !body.label) return;
        if (!venue.value.trim()) { venue.value = body.label; say('Indirizzo compilato dal punto scelto: controllalo.'); }
        else if (venue.value.trim().toLowerCase() !== body.label.toLowerCase()) offer(body.label);
      } catch (_) { /* resta l'indirizzo scritto */ }
    }

    /* ---- suggerimenti (combobox) ---- */
    const options = () => [...list.querySelectorAll('[role=option]')];
    function close() {
      clearTimeout(timer);
      list.replaceChildren();
      active = -1;
      venue.setAttribute('aria-expanded', 'false');
      venue.removeAttribute('aria-activedescendant');
    }
    function highlight(index) {
      const all = options();
      if (!all.length) return;
      active = (index + all.length) % all.length;
      all.forEach((node, i) => node.setAttribute('aria-selected', String(i === active)));
      venue.setAttribute('aria-activedescendant', all[active].id);
      all[active].scrollIntoView({ block: 'nearest' });
    }
    function choose(item) {
      venue.value = item.label;
      close();
      offer('');
      anchor = item.label;
      place([item.latitude, item.longitude], item.approximate);
    }

    async function search(thorough) {
      const text = venue.value.trim();
      if (text.length < 3) { close(); return; }
      if (!town.value) { say('Scegli il comune per cercare l’indirizzo.'); return; }
      const mine = ++ticket;
      try {
        const response = await fetch(`/banco/api/location/search?istat=${encodeURIComponent(town.value)}&q=${encodeURIComponent(text)}&thorough=${thorough}`);
        if (!response.ok) throw new Error();
        const body = await response.json();
        if (mine !== ticket) return;
        close();
        if (!body.items.length) {
          if (!current()) say('Nessun suggerimento: tocca la mappa per indicare il punto.');
          return;
        }
        body.items.forEach((item, i) => {
          const row = el('li', 'appt-result');
          row.id = `${list.id}-${i}`;
          row.setAttribute('role', 'option');
          row.setAttribute('aria-selected', 'false');
          row.append(el('span', 'appt-result-label', item.label));
          const detail = [item.detail, item.approximate ? 'posizione approssimativa' : null].filter(Boolean).join(' · ');
          if (detail) row.append(el('span', 'appt-result-detail', detail));
          row.addEventListener('mousedown', event => event.preventDefault());
          row.addEventListener('click', () => choose(item));
          list.append(row);
        });
        venue.setAttribute('aria-expanded', 'true');
      } catch (_) {
        if (mine === ticket) say('Ricerca non riuscita: puoi scrivere l’indirizzo e toccare la mappa.');
      }
    }

    venue.addEventListener('input', () => {
      offer('');
      if (anchor && !venue.value.toLowerCase().startsWith(anchor.toLowerCase())) removePoint('');
      clearTimeout(timer);
      timer = setTimeout(() => search(false), 250);
    });
    venue.addEventListener('keydown', event => {
      const all = options();
      if (event.key === 'ArrowDown' && all.length) { event.preventDefault(); highlight(active + 1); }
      else if (event.key === 'ArrowUp' && all.length) { event.preventDefault(); highlight(active < 0 ? all.length - 1 : active - 1); }
      else if (event.key === 'Escape' && all.length) { event.preventDefault(); event.stopPropagation(); close(); }
      else if (event.key === 'Enter') {
        event.preventDefault();
        if (active >= 0 && all[active]) all[active].click();
        else { clearTimeout(timer); search(true); }
      }
    });
    venue.addEventListener('blur', close);

    /* ---- mappa ---- */
    async function centreOnTown() {
      if (!map || !town.value || current()) return;
      try {
        const geo = await window.PicusMap.boundaries();
        const feature = geo.features.find(f => f.properties.com_istat_code === town.value);
        if (feature && !current()) map.fitBounds(window.L.geoJSON(feature).getBounds(), { maxZoom: 15 });
      } catch (_) { /* la mappa resta sulla regione */ }
    }

    function build() {
      if (map || !window.L || !window.PicusMap) return;
      const point = current();
      map = createMap(holder, point || CAMPANIA, point ? 16 : 9,
        () => say('Cartografia non disponibile: fa fede l’indirizzo scritto.'));
      map.on('click', event => pick(event.latlng));
      if (point) drawPin(point, approx.value === 'true');
      else centreOnTown();
    }

    /* Nuovo appuntamento: si parte dalla sede dichiarata da chi eroga, se c'e. */
    function prefillFromSeat() {
      const seat = picker.dataset;
      if (!seat.seatVenue || venue.value.trim() || current()) return;
      if (seat.seatTown) {
        const known = [...town.options].some(o => o.value === seat.seatTown);
        if (!known || (town.value && town.value !== seat.seatTown)) return;
        town.value = seat.seatTown;
        town.dispatchEvent(new Event('change', { bubbles: true }));
      }
      venue.value = seat.seatVenue;
      if (seat.seatLat && seat.seatLon) {
        anchor = seat.seatVenue;
        place([Number(seat.seatLat), Number(seat.seatLon)], seat.seatApprox === 'true');
      }
      say('Sede dell’erogatore: modificala se l’incontro è altrove.');
    }

    clear.hidden = !current();
    clear.addEventListener('click', () => removePoint('Posizione rimossa.'));
    propose.addEventListener('click', () => { venue.value = propose.dataset.address || venue.value; offer(''); });
    town.addEventListener('change', () => {
      close();
      if (current()) removePoint('Comune cambiato: indica di nuovo il punto.');
      centreOnTown();
    });
    prefillFromSeat();
    if (!window.L) { say('Mappa non disponibile: fa fede l’indirizzo scritto.'); return; }
    new IntersectionObserver(entries => entries.forEach(entry => { if (entry.isIntersecting) build(); })).observe(holder);
  }

  /* I pannelli laterali creano i contenuti dopo il caricamento: si osservano anche quelli. */
  function scan(root) {
    root.querySelectorAll('[data-appt-place]').forEach(node => {
      if (rendered.has(node)) return;
      if (node.closest('[data-appointment-drawer][open]')) showPlace(node);
      else visibility.observe(node);
    });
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
