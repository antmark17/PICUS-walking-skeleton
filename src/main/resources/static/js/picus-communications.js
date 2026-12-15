/* PICUS V36.2: presentation only; recipient eligibility and delivery remain server-owned. */
(() => {
  'use strict';
  const root = document.querySelector('.comm-page');
  if (!root) return;
  const $ = (s, scope = root) => scope.querySelector(s);
  const $$ = (s, scope = root) => [...scope.querySelectorAll(s)];
  const normalize = value => value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase('it');
  const draftKey = 'picus.communications.draft.v362';
  const readDraft = () => {
    try { const draft = JSON.parse(sessionStorage.getItem(draftKey)); return draft && (draft.subject || draft.body) && Date.now() - draft.saved < 8 * 3600000 ? draft : null; }
    catch { return null; }
  };
  const clearDraft = () => { try { sessionStorage.removeItem(draftKey); } catch { /* Storage may be disabled. */ } };
  if (root.dataset.messageSent === 'true') clearDraft();
  document.querySelectorAll('form[action$="/logout"]').forEach(form => form.addEventListener('submit', clearDraft));
  const draftNotice = $('[data-draft-notice]');
  if (draftNotice && readDraft()) draftNotice.hidden = false;

  $$('[data-comm-list]').forEach(list => {
    const controls = $('[data-list-controls]', list), rows = $$('[data-comm-row]', list);
    if (!controls || !rows.length) return;
    controls.hidden = false;
    const search = $('[data-search]', controls), from = $('[data-date-from]', controls), to = $('[data-date-to]', controls), category = $('[data-category]', controls);
    const filter = () => {
      let count = 0;
      if (from && to) to.min = from.value;
      rows.forEach(row => {
        const date = new Date(row.dataset.date);
        const localDay = row.dataset.date ? [date.getFullYear(), String(date.getMonth() + 1).padStart(2, '0'), String(date.getDate()).padStart(2, '0')].join('-') : '';
        const match = normalize(row.dataset.search || '').includes(normalize(search.value.trim()))
          && (!from?.value || localDay >= from.value) && (!to?.value || localDay <= to.value)
          && (!category?.value || row.dataset.category === category.value);
        row.hidden = !match; if (match) count++;
      });
      $('[data-result-count]', list).textContent = `${count} di ${rows.length} ${category ? 'gruppi' : 'comunicazioni'}`;
      $('[data-no-results]', list).hidden = count > 0;
      $('.comm-table-wrap', list).hidden = count === 0;
    };
    controls.addEventListener('input', filter); controls.addEventListener('change', filter);
    $$('[data-reset]', list).forEach(button => button.addEventListener('click', () => { $$('input,select', controls).forEach(input => { input.value = ''; }); filter(); search.focus(); }));
    filter();
  });

  const selection = $('[data-recipient-selection]');
  if (selection) {
    const role = $('[name=role]', selection), group = $('[name=groupId]', selection);
    const updateGroups = () => {
      $$('option[data-role]', group).forEach(option => { option.hidden = option.dataset.role !== role.value; option.disabled = option.hidden; });
      if (group.selectedOptions[0]?.disabled) group.value = '';
    };
    role.addEventListener('change', updateGroups); updateGroups();
  }

  const groupForm = $('[data-group-form]');
  if (groupForm) {
    const name = $('[name=name]', groupForm);
    name.addEventListener('input', () => name.setCustomValidity(name.value.trim() ? '' : 'Inserisci il nome del gruppo.'));
    const members = $$('[data-member-search]', groupForm).filter(el => el.tagName === 'LABEL');
    const search = $('input[data-member-search]', groupForm);
    $('[data-member-controls]', groupForm).hidden = false;
    const update = () => {
      members.forEach(member => { member.hidden = !normalize(member.dataset.memberSearch).includes(normalize(search.value.trim())); });
      $('[data-member-count]', groupForm).textContent = `${$$('input[name=members]:checked', groupForm).length} selezionati · ${members.filter(m => !m.hidden).length} visibili`;
      $('[data-members-empty]', groupForm).hidden = !members.length || members.some(m => !m.hidden);
    };
    search.addEventListener('input', update); groupForm.addEventListener('change', update);
    $('[data-select-visible]', groupForm).addEventListener('click', () => { members.filter(m => !m.hidden).forEach(m => { $('input', m).checked = true; }); update(); });
    $('[data-clear-members]', groupForm).addEventListener('click', () => { $$('input[name=members]', groupForm).forEach(input => { input.checked = false; }); update(); });
    update();
    groupForm.addEventListener('submit', event => {
      if (!$$('input[name=members]:checked', groupForm).length) { event.preventDefault(); $('[data-members-error]', groupForm).hidden = false; search.focus(); return; }
      $('[data-members-error]', groupForm).hidden = true;
      const button = $('button[type=submit]', groupForm); button.disabled = true; button.textContent = 'Salvataggio…';
    });
    window.addEventListener('pageshow', () => { const button = $('button[type=submit]', groupForm); button.disabled = false; button.textContent = 'Salva gruppo'; });
  }

  const form = $('[data-message-form]');
  if (!form) return;
  const subject = $('[name=subject]', form), body = $('[name=body]', form), filesInput = $('[name=attachments]', form);
  const feedback = $('[data-draft-feedback]');
  const inform = message => { feedback.textContent = message; feedback.hidden = false; };
  const draft = readDraft();
  if (draft && !subject.value && !body.value) { subject.value = draft.subject || ''; body.value = draft.body || ''; inform('Testo recuperato in questa scheda. Verifica i destinatari e seleziona nuovamente gli eventuali allegati.'); }
  const save = () => {
    try { sessionStorage.setItem(draftKey, JSON.stringify({subject: subject.value, body: body.value, saved: Date.now()})); }
    catch { inform('Il browser non consente di conservare il testo. Copialo prima di cambiare pagina o destinatari.'); }
  };
  const counts = () => { $('[data-subject-count]').textContent = `${subject.value.length} / 200 caratteri`; $('[data-body-count]').textContent = `${body.value.length.toLocaleString('it')} / 10.000 caratteri`; };
  [subject, body].forEach(input => input.addEventListener('input', () => { input.setCustomValidity(''); counts(); save(); }));
  counts();
  const sizeLabel = size => size < 1024 ? `${size} byte` : size < 1048576 ? `${(size / 1024).toFixed(1)} KiB` : `${(size / 1048576).toFixed(1)} MiB`;
  let files = [...filesInput.files];
  const validateFiles = () => {
    let message = '';
    if (files.length > 5) message = 'Puoi allegare al massimo 5 file. Rimuovi quelli in eccesso.';
    else if (files.reduce((sum, file) => sum + file.size, 0) > 15 * 1048576) message = 'Gli allegati superano 15 MiB in totale. Rimuovi alcuni file.';
    else for (const file of files) {
      if (file.size > 5 * 1048576) { message = `«${file.name}» supera 5 MiB. Rimuovilo e scegli un file più piccolo.`; break; }
      if (!file.size) { message = `«${file.name}» è vuoto. Scegli un file con contenuto.`; break; }
      if (file.name.length > 120 || !/^[A-Za-z0-9][A-Za-z0-9._ -]*$/.test(file.name) || file.name.includes('..') || file.name.endsWith(' ')) { message = `Nome non ammesso: «${file.name}». Rinomina il file seguendo le indicazioni e selezionalo di nuovo.`; break; }
      if (!/\.(pdf|txt)$/i.test(file.name)) { message = `«${file.name}»: formato non ammesso. Seleziona un PDF o TXT.`; break; }
    }
    filesInput.setCustomValidity(message); filesInput.setAttribute('aria-invalid', String(Boolean(message)));
    const error = $('#file-error'); error.textContent = message; error.hidden = !message;
    return !message;
  };
  const renderFiles = (target, editable) => {
    target.replaceChildren();
    if (!files.length) { const li = document.createElement('li'); li.textContent = 'Nessun allegato selezionato.'; target.append(li); return; }
    files.forEach((file, index) => {
      const li = document.createElement('li'), info = document.createElement('div'), name = document.createElement('strong'), size = document.createElement('span');
      name.textContent = file.name; size.textContent = sizeLabel(file.size); size.className = 'comm-muted'; info.append(name, size); li.append(info);
      if (editable) { const remove = document.createElement('button'); remove.type = 'button'; remove.className = 'secondary-button'; remove.textContent = 'Rimuovi'; remove.setAttribute('aria-label', `Rimuovi ${file.name}`);
        remove.addEventListener('click', () => { files.splice(index, 1); const transfer = new DataTransfer(); files.forEach(f => transfer.items.add(f)); filesInput.files = transfer.files; renderFiles(target, true); validateFiles(); filesInput.focus(); }); li.append(remove); }
      target.append(li);
    });
  };
  filesInput.addEventListener('change', () => { files = [...filesInput.files]; renderFiles($('[data-files]'), true); validateFiles(); });
  renderFiles($('[data-files]'), true);
  const editor = $('[data-editor-fields]'), review = $('[data-message-review]'), openReview = $('[data-open-review]');
  openReview.hidden = false;
  const setReview = show => {
    editor.hidden = show; $('[data-editor-heading]').hidden = show; review.hidden = !show;
    $('[data-write-step]').removeAttribute('aria-current'); $('[data-review-step]').removeAttribute('aria-current');
    $(show ? '[data-review-step]' : '[data-write-step]').setAttribute('aria-current', 'step');
    if (show) { $('[data-review-subject]').textContent = subject.value; $('[data-review-body]').textContent = body.value; renderFiles($('[data-review-files]'), false); $('#review-title').focus(); }
    else subject.focus();
  };
  const valid = () => {
    subject.setCustomValidity(subject.value.trim() ? '' : 'Inserisci un oggetto.'); body.setCustomValidity(body.value.trim() ? '' : 'Inserisci il messaggio.');
    validateFiles(); return form.reportValidity();
  };
  openReview.addEventListener('click', () => { if (valid()) { save(); setReview(true); } });
  $('[data-edit-message]').addEventListener('click', () => setReview(false));
  let sending = false;
  form.addEventListener('submit', event => {
    if (sending) { event.preventDefault(); return; }
    if (review.hidden) { event.preventDefault(); if (valid()) setReview(true); return; }
    save(); sending = true; const button = $('[data-send]'); button.disabled = true; button.textContent = 'Invio in corso…';
  });
  window.addEventListener('pageshow', () => { sending = false; const button = $('[data-send]'); button.disabled = false; button.textContent = 'Conferma e invia'; });
})();
