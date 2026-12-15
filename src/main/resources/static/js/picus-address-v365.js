/* V36.5.2: indirizzo con suggerimenti (ANNCSU locale) e verifica automatica. Solo presentazione:
   la verifica definitiva e le coordinate restano sul server, il browser non le vede né le invia. */
'use strict';
(() => {
  const API = '/banco/api/address';
  const SEARCH_DELAY = 180;      // debounce dei suggerimenti
  const VERIFY_DELAY = 700;      // pausa dopo l'ultima digitazione prima di verificare
  const SLOW_HINT = 350;         // dopo quanto mostrare "Ricerca in corso…"
  const LOWER = new Set(['di', 'del', 'dello', 'della', 'dei', 'degli', 'delle', 'da', 'a', 'al', 'alla', 'in', 'e', 'il', 'la', 'le', 'lo', 'dal', 'dalla']);
  const ROMAN = /^(?:[ivx]{1,4})$/i;
  const fold = value => value.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLocaleLowerCase('it').replace(/['’`´]/g, ' ').replace(/\s+/g, ' ').trim();

  /* "VIA SANT'ANTONIO ABATE" -> "Via Sant'Antonio Abate"; i numeri romani restano maiuscoli. */
  function pretty(text) {
    return text.toLocaleLowerCase('it').split(' ').map((word, index) => {
      if (index > 0 && LOWER.has(word)) return word;
      if (ROMAN.test(word) && word.length <= 4 && /^(i|ii|iii|iv|v|vi|vii|viii|ix|x)$/i.test(word)) return word.toUpperCase();
      return word.replace(/(^|['’-])(\p{L})/gu, (_, sep, letter) => sep + letter.toLocaleUpperCase('it'));
    }).join(' ');
  }

  const ICONS = {
    ok: '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
    warn: '<path d="M12 4 2.8 19.5h18.4L12 4Z"/><path d="M12 10v4.2M12 17.2v.01"/>',
    off: '<circle cx="12" cy="12" r="8.5"/><path d="M12 8v4.5M12 16v.01"/>',
    busy: '<path d="M12 3.5a8.5 8.5 0 1 0 8.5 8.5"/>'
  };
  const icon = name => `<svg aria-hidden="true" viewBox="0 0 24 24">${ICONS[name]}</svg>`;

  let uid = 0;

  /* ---------------------------------------------------------------- combobox ---- */
  class Combo {
    constructor(host, { input, minChars, fetchItems, describe, onPick, onType, unavailableHint, emptyText }) {
      this.input = input;
      this.minChars = minChars;
      this.fetchItems = fetchItems;
      this.describe = describe;
      this.onPick = onPick;
      this.onType = onType;
      this.hint = unavailableHint;
      this.emptyText = emptyText;
      this.items = [];
      this.active = -1;
      this.seq = 0;
      this.timer = 0;
      this.slow = 0;
      this.abort = null;

      const id = `addr-${++uid}`;
      this.list = host.querySelector('.addr-list');
      this.list.id = `${id}-list`;
      input.setAttribute('role', 'combobox');
      input.setAttribute('aria-autocomplete', 'list');
      input.setAttribute('aria-expanded', 'false');
      input.setAttribute('aria-controls', this.list.id);
      input.setAttribute('autocomplete', 'off');
      input.setAttribute('autocapitalize', 'off');
      input.setAttribute('spellcheck', 'false');
      this.id = id;

      input.addEventListener('input', () => { this.onType?.(); this.schedule(); });
      input.addEventListener('focus', () => { if (this.minChars === 0) this.schedule(0); });
      input.addEventListener('keydown', event => this.key(event));
      input.addEventListener('blur', () => { this.cancel(); this.close(); });
      this.list.addEventListener('pointerdown', event => event.preventDefault()); // il campo non perde il focus
      this.list.addEventListener('click', event => {
        const option = event.target.closest('[role=option]');
        if (option) this.pick(Number(option.dataset.index), true);
      });
    }

    get open() { return !this.list.hidden; }

    schedule(delay = SEARCH_DELAY) {
      this.cancel();
      const text = this.input.value.trim();
      if (text.length < this.minChars) { this.close(); return; }
      const seq = ++this.seq;
      this.timer = setTimeout(() => this.run(text, seq), delay);
    }

    async run(text, seq) {
      this.abort = new AbortController();
      this.slow = setTimeout(() => { if (seq === this.seq) this.message('Ricerca in corso…'); }, SLOW_HINT);
      try {
        const result = await this.fetchItems(text, this.abort.signal);
        if (seq !== this.seq) return;                      // risposta obsoleta: ignorata
        clearTimeout(this.slow);
        if (document.activeElement !== this.input) return; // l'utente è già altrove
        if (!result.available) this.message(this.hint);
        else if (!result.items.length) {
          const text = result.note ?? this.emptyText;
          if (text) this.message(text); else this.close();
        }
        else this.show(result.items);
      } catch (error) {
        if (error.name === 'AbortError' || seq !== this.seq) return;
        clearTimeout(this.slow);
        this.message(this.hint);
      }
    }

    cancel() {
      clearTimeout(this.timer);
      clearTimeout(this.slow);
      this.abort?.abort();
      this.seq++;
    }

    show(items) {
      this.items = items;
      this.active = -1;
      this.list.replaceChildren(...items.map((item, index) => {
        const { primary, secondary } = this.describe(item);
        const li = document.createElement('li');
        li.id = `${this.id}-opt-${index}`;
        li.className = 'addr-option';
        li.setAttribute('role', 'option');
        li.setAttribute('aria-selected', 'false');
        li.dataset.index = index;
        const main = document.createElement('span');
        main.className = 'addr-option-main';
        main.textContent = primary;
        li.append(main);
        if (secondary) {
          const sub = document.createElement('span');
          sub.className = 'addr-option-sub';
          sub.textContent = secondary;
          li.append(sub);
        }
        return li;
      }));
      this.reveal();
      this.announce(`${items.length} ${items.length === 1 ? 'suggerimento disponibile' : 'suggerimenti disponibili'}`);
    }

    message(text) {
      this.items = [];
      this.active = -1;
      const li = document.createElement('li');
      li.className = 'addr-empty';
      li.setAttribute('role', 'presentation');
      li.textContent = text;
      this.list.replaceChildren(li);
      this.reveal();
    }

    reveal() {
      this.list.hidden = false;
      this.input.setAttribute('aria-expanded', 'true');
      this.input.removeAttribute('aria-activedescendant');
      this.list.scrollTop = 0;
      this.list.scrollIntoView?.({ block: 'nearest' });
    }

    close() {
      this.list.hidden = true;
      this.list.replaceChildren();
      this.items = [];
      this.active = -1;
      this.input.setAttribute('aria-expanded', 'false');
      this.input.removeAttribute('aria-activedescendant');
    }

    move(delta) {
      if (!this.items.length) return;
      const count = this.items.length;
      this.active = this.active < 0 ? (delta > 0 ? 0 : count - 1) : (this.active + delta + count) % count;
      [...this.list.querySelectorAll('[role=option]')].forEach((li, index) => li.setAttribute('aria-selected', String(index === this.active)));
      const option = this.list.children[this.active];
      this.input.setAttribute('aria-activedescendant', option.id);
      option.scrollIntoView?.({ block: 'nearest' });
    }

    pick(index, byPointer) {
      const item = this.items[index];
      if (!item) return;
      this.cancel();
      this.close();
      this.onPick(item, byPointer);
    }

    key(event) {
      if (event.isComposing) return;
      switch (event.key) {
        case 'ArrowDown':
          event.preventDefault();
          if (!this.open) this.schedule(0); else this.move(1);
          break;
        case 'ArrowUp':
          if (this.open) { event.preventDefault(); this.move(-1); }
          break;
        case 'Enter':
          if (this.open && this.active >= 0) { event.preventDefault(); this.pick(this.active, false); }
          break;
        case 'Escape':
          if (this.open) { event.preventDefault(); event.stopPropagation(); this.cancel(); this.close(); } // chiude solo l'elenco, non la finestra
          break;
        case 'Tab':
          this.cancel();
          this.close();
          break;
        default:
      }
    }

    announce(text) { this.input.closest('[data-address-group]')?.querySelector('[data-address-live]')?.replaceChildren(text); }
  }

  /* ------------------------------------------------------------------ gruppo ---- */
  function bindGroup(group) {
    const form = group.closest('form');
    const csrf = form?.querySelector('input[name=_csrf]')?.value;
    const field = name => group.querySelector(`[data-addr=${name}]`);
    const city = field('city'), street = field('street'), civic = field('civic'), province = field('province');
    const status = group.querySelector('[data-address-status]');
    const live = group.querySelector('[data-address-live]');
    const state = { istat: '', streetId: '', verifyTimer: 0, verifySeq: 0, verifyAbort: null, resolving: null };

    const getJson = async (path, params, signal) => {
      const response = await fetch(`${API}/${path}?${new URLSearchParams(params)}`, { signal, headers: { Accept: 'application/json' }, credentials: 'same-origin' });
      if (!response.ok) throw new Error(String(response.status));
      return response.json();
    };

    /* Il comune/la strada digitati a mano vengono riconosciuti se coincidono con un elemento dell'archivio. */
    const ensureIstat = async signal => {
      if (state.istat) return state.istat;
      const text = city.value.trim();
      if (text.length < 2) return '';
      const result = await getJson('municipalities', { q: text }, signal);
      const exact = result.items?.find(item => fold(item.name) === fold(text));
      if (exact) { state.istat = exact.istat; province.value = exact.province || ''; }
      return state.istat;
    };
    const ensureStreet = async signal => {
      if (state.streetId) return state.streetId;
      const istat = await ensureIstat(signal);
      const text = street.value.trim();
      if (!istat || !text) return '';
      const result = await getJson('streets', { istat, q: text }, signal);
      const exact = result.items?.find(item => fold(item.name) === fold(text)) ?? (result.items?.length === 1 ? result.items[0] : null);
      if (exact) state.streetId = String(exact.id);
      return state.streetId;
    };

    /* ----- stato / verifica ----- */
    const render = (kind, title, detail, suggestions = []) => {
      status.dataset.state = kind;
      const tone = { recognized: 'ok', approximate: 'warn', ambiguous: 'warn', unverified: 'off', verifying: 'busy' }[kind];
      status.replaceChildren();
      const body = document.createElement('div');
      body.className = 'addr-status-body';
      body.innerHTML = `<span class="addr-status-icon" data-tone="${tone}">${icon(tone)}</span>`;
      const text = document.createElement('span');
      text.className = 'addr-status-text';
      const strong = document.createElement('strong');
      strong.textContent = title;
      text.append(strong);
      if (detail) { const small = document.createElement('span'); small.textContent = detail; text.append(small); }
      body.append(text);
      status.append(body);
      if (suggestions.length) {
        const row = document.createElement('div');
        row.className = 'addr-suggest';
        suggestions.slice(0, 6).forEach(suggestion => {
          const button = document.createElement('button');
          button.type = 'button';
          button.className = 'addr-chip';
          button.textContent = suggestion.detail ? `${pretty(suggestion.label)} · ${suggestion.detail}` : pretty(suggestion.label);
          button.addEventListener('click', () => applySuggestion(suggestion));
          row.append(button);
        });
        status.append(row);
      }
    };
    const clearStatus = () => { status.replaceChildren(); delete status.dataset.state; };

    const TITLES = { recognized: 'Indirizzo riconosciuto', approximate: 'Posizione approssimativa', ambiguous: 'Indirizzo da confermare', unverified: 'Indirizzo non verificato' };

    const invalidate = () => {
      clearTimeout(state.verifyTimer);
      state.verifyAbort?.abort();
      state.verifySeq++;
      clearStatus();
    };
    const scheduleVerify = (delay = VERIFY_DELAY) => {
      invalidate();
      if (!city.value.trim() || !street.value.trim() || !civic.value.trim()) return;
      state.verifyTimer = setTimeout(verify, delay);
    };

    async function verify() {
      const seq = ++state.verifySeq;
      state.verifyAbort = new AbortController();
      render('verifying', 'Verifica dell’indirizzo…', '');
      const body = new URLSearchParams({ municipality: city.value.trim(), street: street.value.trim(), civic: civic.value.trim(), province: province.value || '' });
      if (csrf) body.set('_csrf', csrf);
      try {
        const response = await fetch(`${API}/verify`, { method: 'POST', body, signal: state.verifyAbort.signal, credentials: 'same-origin', headers: { Accept: 'application/json' } });
        if (seq !== state.verifySeq) return;           // l'indirizzo è cambiato nel frattempo
        if (!response.ok && response.status !== 429) throw new Error(String(response.status));
        const result = await response.json();
        if (seq !== state.verifySeq) return;
        render(result.state, TITLES[result.state] ?? TITLES.unverified, result.message, result.suggestions ?? []);
      } catch (error) {
        if (error.name === 'AbortError' || seq !== state.verifySeq) return;
        render('unverified', TITLES.unverified, 'Verifica non disponibile al momento: puoi salvare comunque.');
      }
    }

    function applySuggestion(suggestion) {
      if (suggestion.kind === 'municipality') { city.value = pretty(suggestion.value); state.istat = ''; state.streetId = ''; province.value = suggestion.province || ''; }
      else if (suggestion.kind === 'street') { street.value = pretty(suggestion.value); state.streetId = ''; }
      else civic.value = suggestion.value;
      scheduleVerify(120);
    }

    /* ----- combobox ----- */
    new Combo(city.closest('.addr-field'), {
      input: city, minChars: 2,
      unavailableHint: 'Suggerimenti non disponibili: inserisci il comune a mano.',
      emptyText: 'Nessun comune trovato: controlla il nome.',
      fetchItems: (q, signal) => getJson('municipalities', { q }, signal),
      describe: item => ({ primary: item.name, secondary: item.provinceName ? `Provincia di ${item.provinceName}` : item.province }),
      onType: () => { state.istat = ''; state.streetId = ''; province.value = ''; invalidate(); },
      onPick: item => {
        city.value = item.name; state.istat = item.istat; state.streetId = ''; province.value = item.province || '';
        scheduleVerify(); street.focus();
      }
    });
    new Combo(street.closest('.addr-field'), {
      input: street, minChars: 1,
      unavailableHint: 'Suggerimenti non disponibili: inserisci la strada a mano.',
      emptyText: 'Nessuna strada in archivio: puoi inserirla a mano.',
      fetchItems: async (q, signal) => {
        const istat = await ensureIstat(signal);
        return istat ? getJson('streets', { istat, q }, signal)
          : { available: true, items: [], note: 'Comune non riconosciuto: sceglilo dall’elenco dei suggerimenti.' };
      },
      describe: item => ({ primary: pretty(item.name), secondary: item.locality ? pretty(item.locality) : '' }),
      onType: () => { state.streetId = ''; invalidate(); },
      onPick: item => { street.value = pretty(item.name); state.streetId = String(item.id); scheduleVerify(); civic.focus(); }
    });
    new Combo(civic.closest('.addr-field'), {
      input: civic, minChars: 0,
      unavailableHint: 'Suggerimenti non disponibili: inserisci il civico a mano.',
      fetchItems: async (q, signal) => {
        const streetId = await ensureStreet(signal);
        return streetId ? getJson('civics', { istat: state.istat, street: streetId, q }, signal) : { available: true, items: [] };
      },
      describe: item => ({ primary: item.label, secondary: '' }),
      onType: () => invalidate(),
      onPick: item => { civic.value = item.label; scheduleVerify(150); }
    });

    /* Digitazione manuale o incolla: dopo la pausa si verifica comunque. */
    [city, street, civic].forEach(input => input.addEventListener('input', () => scheduleVerify()));
    city.addEventListener('input', () => { state.istat = ''; });

    form?.addEventListener('reset', () => { state.istat = ''; state.streetId = ''; province.value = ''; invalidate(); });
    form?.addEventListener('submit', () => { clearTimeout(state.verifyTimer); state.verifyAbort?.abort(); });
    group.closest('dialog')?.addEventListener('close', () => { invalidate(); });
    if (live) live.setAttribute('aria-atomic', 'true');
  }

  document.querySelectorAll('[data-address-group]').forEach(bindGroup);
})();
