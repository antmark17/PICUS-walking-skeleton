/* Registri e profilo OPT: aiuti alla compilazione. Regole e validazione restano nel server. */
'use strict';
(() => {
  const MAX_PASSWORD_BYTES = 72;

  function checkPassword(input) {
    const bytes = new TextEncoder().encode(input.value).length;
    let message = '';
    if (input.value && !input.value.trim()) message = 'La password non può contenere solo spazi.';
    else if (bytes > MAX_PASSWORD_BYTES) message = 'Password troppo lunga: accenti e simboli occupano più spazio. Usane una più breve.';
    input.setCustomValidity(message);
  }

  /* I campi nascosti sono disabilitati, quindi non vengono inviati. */
  function toggle(element, visible) {
    element.hidden = !visible;
    if (element.matches('fieldset')) element.disabled = !visible;
    else element.querySelectorAll('input,select').forEach(control => { control.disabled = !visible; });
  }

  function bindOperatorType(form) {
    const type = form.querySelector('[data-operator-type]');
    if (!type) return;
    const active = form.querySelector('[data-operator-active]');
    const organization = form.querySelector('[data-organization-field]');
    const account = form.querySelector('[data-account-fields]');
    const update = () => {
      const eligible = type.selectedOptions[0]?.dataset.account;
      if (organization) {
        toggle(organization, eligible === 'false');
        organization.querySelector('select').required = eligible === 'false';
      }
      if (account) {
        // In registrazione il profilo nasce attivo; in modifica conta lo stato scelto.
        const needed = eligible === 'true' && (!active || active.value === 'true');
        toggle(account, needed);
        account.querySelectorAll('input').forEach(input => { input.required = needed; });
      }
    };
    type.addEventListener('change', update);
    active?.addEventListener('change', update);
    update();
  }

  function bindSubmit(form) {
    const buttons = form.querySelectorAll('button[type=submit]');
    const release = () => { delete form.dataset.submitting; buttons.forEach(button => { button.disabled = false; }); };
    form.addEventListener('submit', event => {
      if (form.dataset.submitting) { event.preventDefault(); return; }
      form.dataset.submitting = 'true';
      buttons.forEach(button => { button.disabled = true; });
    });
    window.addEventListener('pageshow', event => { if (event.persisted) release(); });
  }

  /* Ricerca, chip e filtri degli elenchi: solo presentazione, sulle righe già ricevute. */
  function bindList(root) {
    const rows = [...root.querySelectorAll('[data-list-row]')];
    const search = root.querySelector('[data-list-search]');
    const selects = [...root.querySelectorAll('[data-list-filter]')];
    const chips = [...root.querySelectorAll('[data-list-chip]')];
    const total = root.querySelector('[data-list-total]');
    const empty = root.querySelector('[data-list-empty]');
    const reset = root.querySelector('[data-list-reset]');
    const noun = total?.textContent.trim().replace(/^\d+\s*/, '');
    const fold = value => value.normalize('NFD').replace(/\p{Diacritic}/gu, '').toLocaleLowerCase('it');
    const text = row => fold([row.dataset.search,
      ...[...row.querySelectorAll('[data-search-extra]')].map(element => element.textContent)].join(' '));
    let chip = '';
    const size = Number(root.dataset.pageSize) || 0;
    const pager = root.querySelector('[data-list-pager]');
    let page = 0;

    chips.forEach(button => {
      const { listChip: key, value } = button.dataset;
      button.querySelector('[data-chip-count]').textContent =
        rows.filter(row => !value || row.dataset[key] === value).length;
    });

    const update = () => {
      const query = fold(search?.value.trim() ?? '');
      let shown = 0;
      const found = [];
      rows.forEach(row => {
        const matches = (!query || text(row).includes(query))
          && (!chip || row.dataset[chips[0].dataset.listChip] === chip)
          && selects.every(select => !select.value || row.dataset[select.dataset.listFilter] === select.value);
        row.hidden = !matches;
        if (matches) { shown++; found.push(row); }
      });
      if (size && pager) {
        const pages = Math.max(1, Math.ceil(shown / size));
        page = Math.min(page, pages - 1);
        found.forEach((row, index) => { row.hidden = Math.floor(index / size) !== page; });
        pager.hidden = pages === 1;
        pager.querySelector('[data-page-label]').textContent = `Pagina ${page + 1} di ${pages}`;
        pager.querySelector('[data-page-prev]').disabled = page === 0;
        pager.querySelector('[data-page-next]').disabled = page === pages - 1;
      }
      const filtered = Boolean(query || chip || selects.some(select => select.value));
      if (total) total.textContent = filtered ? `${shown} di ${rows.length} ${noun}` : `${rows.length} ${noun}`;
      if (empty) empty.hidden = shown !== 0;
      if (reset) reset.hidden = !filtered;
    };
    const choose = value => {
      chip = value;
      chips.forEach(button => button.setAttribute('aria-pressed', String(button.dataset.value === value)));
    };

    const restart = () => { page = 0; update(); };
    pager?.querySelector('[data-page-prev]').addEventListener('click', () => { page--; update(); });
    pager?.querySelector('[data-page-next]').addEventListener('click', () => { page++; update(); });
    chips.forEach(button => button.addEventListener('click', () => { choose(button.dataset.value); restart(); }));
    search?.addEventListener('input', restart);
    selects.forEach(select => select.addEventListener('change', restart));
    reset?.addEventListener('click', () => {
      if (search) search.value = '';
      choose('');
      selects.forEach(select => { select.value = ''; select.dispatchEvent(new Event('change', { bubbles: true })); });
      restart();
      search?.focus();
    });
    if (size) update();
  }

  document.querySelectorAll('[data-registry-list]').forEach(bindList);

  document.querySelectorAll('[data-registry-form]').forEach(form => {
    form.querySelectorAll('[data-password]').forEach(input => {
      input.addEventListener('input', () => checkPassword(input));
    });
    bindOperatorType(form);
    bindSubmit(form);
  });
})();
