(() => {
  const form = document.getElementById('report-save-form');
  if (!form) return;
  const rows = document.getElementById('report-manual-rows');
  const template = document.getElementById('report-activity-template');
  const add = document.getElementById('report-add-activity');
  const submit = document.getElementById('report-submit');
  const importLink = document.getElementById('report-import-link');
  const message = document.getElementById('report-unsaved');
  const confirmation = document.querySelector('#report-submit-form input[name="accuracyConfirmed"]');
  const incomplete = submit?.dataset.reportIncomplete === 'true';
  const serverUnsaved = !!(message && !message.hidden);
  const snapshot = () => JSON.stringify([...new FormData(form).entries()].sort((a, b) => a[0].localeCompare(b[0])));
  const initial = snapshot();
  let dirty = serverUnsaved;
  function updateSubmission() {
    if (confirmation) {
      confirmation.disabled = dirty || incomplete;
      if (dirty || incomplete) confirmation.checked = false;
    }
    if (submit) submit.disabled = dirty || incomplete || !confirmation?.checked;
  }
  confirmation?.addEventListener('change', updateSubmission);
  updateSubmission();
  function changed() {
    dirty = serverUnsaved || snapshot() !== initial;
    updateSubmission();
    if (message) message.hidden = !dirty;
    if (importLink) {
      if (dirty) importLink.setAttribute('aria-disabled', 'true');
      else importLink.removeAttribute('aria-disabled');
    }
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
  document.getElementById('report-submit-form')?.addEventListener('submit', event => { if (dirty || incomplete || !confirmation?.checked) event.preventDefault(); });
})();
