/* US-INT-01/02: luogo dell'appuntamento. La mappa e un aiuto: l'indirizzo scritto resta sempre il dato di riferimento. */
(() => {
  'use strict';

  const el = (tag, cls, text) => {
    const node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text !== undefined) node.textContent = text;
    return node;
  };
  const coordinate = value => value === undefined || value === null || value === '' ? null : Number(value);
  // The Banco drawer replaces its contents when a different row is opened.
  const activeMaps = new Set();

  // Appointment behaviour on the same frame, municipality layer and markers as the candidate board.
  function locationMap(holder, { townCode, address, onPick }) {
    const P = window.PicusMap;
    const frame = el('div', 'v366-frame appt-frame');
    const legend = el('ul', 'v366-legend');
    legend.setAttribute('aria-label', 'Legenda della mappa');
    const townKey = el('li');
    const precisionKey = el('li');
    const street = el('button', 'appt-street', 'Dettaglio strada');
    street.type = 'button';
    const streetItem = el('li');
    streetItem.append(street);
    legend.append(townKey, precisionKey, streetItem);
    const note = el('p', 'appt-precision');
    note.setAttribute('role', 'status');
    holder.before(frame);
    frame.append(holder, legend);
    frame.after(note);
    holder.classList.add('v366-map');
    holder.setAttribute('role', 'region');
    holder.setAttribute('aria-label', onPick ? 'Scegli il luogo dell’appuntamento' : 'Luogo dell’appuntamento');

    let pin = null, approximate = false, feature = null;
    const map = P.create(holder, {
      note, recenter: overview, zoomSnap: 0.25,
      tileError: 'Sfondo cartografico non disponibile.',
      style: f => f.properties.com_istat_code === townCode() ? P.selectedTown() : {}
    });

    activeMaps.add(map);
    const region = map.getCenter();
    let showingTown = true;
    map.on('zoomstart dragstart', () => { showingTown = false; });
    map.on('resize', () => {
      if (showingTown && holder.clientWidth) overview();
    });
    function overview() {
      map.closePopup();
      const bounds = feature ? L.geoJSON(feature).getBounds() : L.latLngBounds([]);
      if (pin) bounds.extend(pin.getLatLng());
      if (bounds.isValid()) {
        map.fitBounds(bounds, { padding: [30, 30], maxZoom: feature ? 14 : 15, animate: false });
      } else {
        map.setView(region, 9, { animate: false });
      }
      showingTown = true;
    }

    async function municipality() {
      const code = townCode();
      feature = null;
      note.textContent = '';
      townKey.replaceChildren();
      map.restyle();
      try {
        const geo = await P.boundaries();
        if (code !== townCode() || !activeMaps.has(map)) return;
        feature = geo.features.find(f => f.properties.com_istat_code === code);
        if (feature) townKey.append(el('i', 'appt-area'), feature.properties.name);
        else if (code) note.textContent = 'Confine del comune non disponibile.';
      } catch {
        note.textContent = 'Confini comunali non disponibili.';
      }
      overview();
    }

    const precision = () => !pin ? 'Posizione non disponibile' :
      approximate ? 'Posizione approssimativa' : 'Posizione precisa';

    function popup() {
      const box = el('div', 'appt-popup');
      box.append(el('strong', '', address()), el('span', '', precision()));
      L.popup({ offset: [0, -16], maxWidth: 225 }).setLatLng(pin.getLatLng()).setContent(box).openOn(map);
    }

    function update(point, isApproximate) {
      map.closePopup();
      approximate = isApproximate;
      const kind = !point ? 'none' : approximate ? 'approx' : 'precise';
      const key = el('i', 'v366-dot');
      key.dataset.kind = kind;
      streetItem.hidden = !point;
      if (!point) {
        pin?.remove();
        pin = null;
      } else {
        const glyph = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true"><path d="M20 10c0 5-8 12-8 12S4 15 4 10a8 8 0 1 1 16 0Z"/><circle cx="12" cy="10" r="3"/></svg>';
        const icon = P.icon(kind, glyph);
        if (pin) pin.setLatLng(point).setIcon(icon);
        else {
          pin = P.marker(map, point, { icon, draggable: !!onPick, bubblingMouseEvents: false }, popup);
          if (onPick) pin.on('dragend', () => onPick(pin.getLatLng()));
        }
        pin.getElement().setAttribute('aria-label', 'Luogo dell’appuntamento. ' + precision());
      }
      precisionKey.replaceChildren(key, precision());
    }

    street.addEventListener('click', () => {
      if (pin) {
        map.closePopup();
        map.setView(pin.getLatLng(), 16);
      }
    });
    if (onPick) map.on('click', event => onPick(event.latlng));
    municipality();
    return { update, municipality, overview };
  }

  /* ------------------------------------------------------------ consultazione ---- */
  const rendered = new WeakSet();

  function showPlace(host) {
    rendered.add(host);
    visibility.unobserve(host);
    host.replaceChildren();
    const latitude = coordinate(host.dataset.lat), longitude = coordinate(host.dataset.lon);
    const approximate = host.dataset.approx === 'true';
    const link = el('a', 'secondary-button appt-external', 'Apri in Google Maps');
    link.target = '_blank';
    link.rel = 'noopener noreferrer';
    const located = Number.isFinite(latitude) && Number.isFinite(longitude);
    const query = located && !approximate ? `${latitude},${longitude}` : host.dataset.label;
    link.href = 'https://www.google.com/maps/search/?api=1&query=' + encodeURIComponent(query || '');
    const actions = el('div', 'appt-actions');
    if (query) actions.append(link);
    const drawer = host.closest('[data-appointment-drawer]');
    const calendar = drawer?.querySelector('[data-drawer-actions] .appt-ics') || (host.nextElementSibling?.matches('.appt-ics') ? host.nextElementSibling
      : host.parentElement.nextElementSibling?.matches('.appt-ics') ? host.parentElement.nextElementSibling : null);
    if (calendar) actions.append(calendar);
    const note = el('p', 'appt-precision', !located ? 'Cerca il luogo per indirizzo.'
      : approximate ? 'Fa fede l’indirizzo indicato.' : '');
    if (!window.L || !window.PicusMap || (!located && !host.dataset.townCode)) {
      if (approximate) note.textContent = 'Posizione approssimativa. Fa fede l’indirizzo.';
      host.append(note, actions);
      return;
    }
    const holder = el('div', 'appt-map');
    host.append(holder, note, actions);
    const view = locationMap(holder, {
      townCode: () => host.dataset.townCode, address: () => host.dataset.label
    });
    view.update(located ? [latitude, longitude] : null, approximate);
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
    let view = null, ticket = 0, timer = 0, active = -1;
    /* Testo a cui il punto e legato quando viene da un suggerimento o dalla sede; null se indicato a mano. */
    let anchor = null;

    const say = text => { status.textContent = text; };
    const offer = text => {
      propose.hidden = !text;
      if (text) { propose.textContent = `Usa «${text}»`; propose.dataset.address = text; }
    };
    const current = () => lat.value && lon.value ? [Number(lat.value), Number(lon.value)] : null;

    function place(point, approximate, move = true) {
      lat.value = point[0].toFixed(6);
      lon.value = point[1].toFixed(6);
      approx.value = String(approximate);
      clear.hidden = false;
      view?.update(point, approximate);
      if (move) view?.overview();
      say(approximate ? 'Posizione approssimativa: trascina il punto sull’ingresso.' : 'Posizione sulla mappa impostata.');
    }

    function removePoint(message) {
      lat.value = lon.value = approx.value = '';
      anchor = null;
      ++ticket;
      view?.update(null, false);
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
      ++ticket;
      close();
      offer('');
      if (anchor && venue.value.trim().toLowerCase() !== anchor.toLowerCase()) removePoint('');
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
    function build() {
      if (view || !window.L || !window.PicusMap) return;
      view = locationMap(holder, {
        townCode: () => town.value,
        address: () => [venue.value, town.selectedOptions[0]?.textContent].filter(Boolean).join(', '),
        onPick: pick
      });
      view.update(current(), approx.value === 'true');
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
      ++ticket;
      view?.municipality();
    });
    if (current()) anchor = venue.value;
    prefillFromSeat();
    if (!window.L || !window.PicusMap) { holder.hidden = true; say('Mappa non disponibile: fa fede l’indirizzo scritto.'); return; }
    const observer = new IntersectionObserver(entries => {
      if (entries.some(entry => entry.isIntersecting)) {
        observer.disconnect();
        build();
      }
    });
    observer.observe(holder);
  }

  /* I pannelli laterali creano i contenuti dopo il caricamento: si osservano anche quelli. */
  function scan(root) {
    for (const map of activeMaps) {
      if (!map.getContainer().isConnected) {
        map.remove();
        activeMaps.delete(map);
      }
    }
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
