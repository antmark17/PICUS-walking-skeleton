/* PICUS Banco — ricerca e paginazione locali; conferma di un POST vero verso G2. */
'use strict';
document.addEventListener('DOMContentLoaded', () => {
  const dialog = document.getElementById('bancoConfirmDialog');
  const cancel = document.getElementById('bancoCancelProcessing');
  const confirm = document.getElementById('bancoConfirmProcessing');
  let pendingForm = null;
  if (dialog && cancel && confirm && typeof dialog.showModal === 'function') {
    document.querySelectorAll('form.js-confirm-start').forEach(form => {
      form.addEventListener('submit', event => {
        event.preventDefault();
        pendingForm = form;
        dialog.showModal();
      });
    });
    cancel.addEventListener('click', () => window.PicusMotion ? window.PicusMotion.closeDialog(dialog) : dialog.close());
    dialog.addEventListener('click', event => { if (event.target === dialog && !window.PicusMotion) dialog.close(); });
    dialog.addEventListener('close', () => { pendingForm?.querySelector('button')?.focus(); });
    confirm.addEventListener('click', () => {
      if (!pendingForm) return;
      const form = pendingForm;
      pendingForm = null;
      confirm.disabled = true;
      form.submit(); // Invia il form vero con token CSRF, senza fetch/sessionStorage.
    });
  }

  const search = document.getElementById('bancoSearchRequests');
  const status = document.getElementById('bancoStatusFilter');
  if (!search || !status) return; // Nella pagina dettaglio esiste soltanto il popup.
  const rows = [...document.querySelectorAll('#bancoRequestsBody .request-row')];
  const cards = [...document.querySelectorAll('#bancoMobileCards .request-card')];
  const perPage = 25;
  let page = 1;
  const byId = id => document.getElementById(id);
  const reset = byId('bancoResetFilters');
  const measure = byId('bancoMeasureFilter');
  const org = byId('bancoOrgFilter');
  function fill(select, values) {
    if (!select) return;
    [...values].sort((a,b) => a[1].localeCompare(b[1], 'it')).forEach(([value,label]) => {
      const option = document.createElement('option'); option.value = value; option.textContent = label; select.append(option);
    });
  }
  fill(measure, new Map(rows.map(r => [r.dataset.measure, r.dataset.measure])));
  fill(org, new Map(rows.map(r => [r.dataset.org, r.dataset.orgLabel])));
  const empty = byId('bancoEmptyState');
  const count = byId('bancoResultCount');
  const range = byId('bancoRangeCount');
  const current = byId('bancoPageNumber');
  const previous = byId('bancoPreviousPage');
  const next = byId('bancoNextPage');
  const matches = el => {
    const q = search.value.trim().toLocaleLowerCase('it');
    return (status.value === 'all' || el.dataset.status === status.value)
      && (!measure || measure.value === 'all' || el.dataset.measure === measure.value)
      && (!org || org.value === 'all' || el.dataset.org === org.value)
      && (el.dataset.search || '').toLocaleLowerCase('it').includes(q);
  };
  function render() {
    const matching = rows.filter(matches);
    const total = matching.length;
    const pages = Math.max(1, Math.ceil(total / perPage));
    page = Math.min(page, pages);
    const start = (page - 1) * perPage;
    rows.forEach(r => { r.hidden = true; });
    cards.forEach(c => { c.hidden = true; });
    matching.slice(start, start + perPage).forEach(r => { r.hidden = false; });
    cards.filter(matches).slice(start, start + perPage).forEach(c => { c.hidden = false; });
    count.textContent = `${total} di ${rows.length} richieste`;
    range.textContent = total ? `${start + 1}–${Math.min(start + perPage, total)} di ${total} richieste` : '0 richieste';
    current.textContent = `${page} / ${pages}`;
    previous.disabled = page <= 1;
    next.disabled = page >= pages;
    reset.hidden = false;
    document.querySelector('.g3-requests-v7 .pagination')?.toggleAttribute('hidden',pages <= 1);
    empty.hidden = total !== 0;
  }
  search.addEventListener('input', () => { page = 1; render(); });
  status.addEventListener('change', () => { page = 1; render(); });
  [measure, org].forEach(el => el?.addEventListener('change', () => { page = 1; render(); }));
  reset.addEventListener('click', () => { search.value = ''; status.value = 'all'; if(measure) measure.value = 'all'; if(org) org.value = 'all'; page = 1; render(); search.focus(); });
  previous.addEventListener('click', () => { if (page > 1) { page--; render(); } });
  next.addEventListener('click', () => { page++; render(); });
  render();
});

// Mostra solo i campi pertinenti alla modalità; il servizio valida comunque i dettagli.
function g3InitModes(scope) {
  scope.querySelectorAll('select[data-mode-select]').forEach(select => {
    if(select.dataset.modeInitialized)return;select.dataset.modeInitialized='true';
    const form = select.closest('form');
    const update = () => {
      for (const [selector, visible] of [['[data-in-person]', select.value === 'IN_PERSON'], ['[data-remote]', select.value === 'REMOTE']]) {
        const fieldset = form.querySelector(selector);
        if (!fieldset) continue;
        fieldset.hidden = !visible; fieldset.disabled = !visible;
        fieldset.querySelectorAll('input,select').forEach(field => {field.required = visible;});
      }
    };
    select.addEventListener('change', update); update();
  });
}
document.addEventListener('DOMContentLoaded',()=>g3InitModes(document));
