(() => {
  const form = document.getElementById('report-save-form');
  if (!form) return;
  const rows = document.getElementById('report-manual-rows');
  const template = document.getElementById('report-activity-template');
  const add = document.getElementById('report-add-activity');
  const submit = document.getElementById('report-submit');
  const importLink = document.getElementById('report-import-link');
  const message = document.getElementById('report-unsaved');
  let dirty = false;
  function changed() {
    dirty = true;
    if (submit) submit.disabled = true;
    if (message) message.hidden = false;
    if (importLink) importLink.setAttribute('aria-disabled', 'true');
  }
  form.addEventListener('input', changed);
  form.addEventListener('change', changed);
  add?.addEventListener('click', () => {
    if (!template || !rows) return;
    rows.append(template.content.cloneNode(true));
    rows.lastElementChild?.querySelector('input[type=date]')?.focus();
    changed();
  });
  rows?.addEventListener('click', event => {
    const button = event.target.closest('[data-remove-activity]');
    if (!button) return;
    button.closest('.report-manual-row')?.remove();
    add?.focus();
    changed();
  });
  importLink?.addEventListener('click', event => { if (dirty) event.preventDefault(); });
  document.getElementById('report-submit-form')?.addEventListener('submit', event => { if (dirty) event.preventDefault(); });
})();
