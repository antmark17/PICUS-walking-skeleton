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
;
/* GET-only progressive enhancement. All mutations remain existing Spring POST forms. */
'use strict';
function g3PolishWorkflow(scope){
 scope.querySelectorAll('.g3-workflow-v11[data-request-status=IN_ELABORAZIONE]').forEach(content=>{const match=content.querySelector('.g3-matching-panel'),history=content.querySelector('.g3-proposal-history'),appointments=content.querySelector('.g3-appointment-history'),schedule=content.querySelector('.g3-schedule-panel'),anchor=match||history;if(anchor&&appointments)content.insertBefore(appointments,anchor);if(anchor&&schedule)content.insertBefore(schedule,anchor);if(match&&history){history.classList.add('g3-embedded-history');match.append(history);}});
 scope.querySelectorAll('.g3-event-meta time[datetime]').forEach(time=>{const date=new Date(time.dateTime);if(!Number.isNaN(date.getTime()))time.textContent=new Intl.DateTimeFormat('it-IT',{dateStyle:'short',timeStyle:'short',timeZone:'Europe/Rome'}).format(date);});
 scope.querySelectorAll('form.g3-final-decision').forEach(form=>{const reason=form.querySelector('select[name=reason]'),confirm=form.querySelector('input[name=confirmed]'),button=form.querySelector('button[type=submit]');if(!reason||!confirm||!button)return;const sync=()=>{button.disabled=!reason.value||!confirm.checked;};form.addEventListener('change',sync);sync();});
}
function g3InitCandidates(scope){
 scope.querySelectorAll('.g3-matching-panel').forEach(panel=>{
  const rows=[...panel.querySelectorAll('[data-candidate-row]')], buttons=[...panel.querySelectorAll('[data-candidate-choose]')], forms=[...panel.querySelectorAll('[data-candidate-panel]')], search=panel.querySelector('[data-candidate-search]');
  if(!search)return;forms.forEach(f=>f.hidden=true);buttons.forEach(b=>{b.hidden=false;b.addEventListener('click',()=>{buttons.forEach(x=>{const chosen=x===b;x.setAttribute('aria-pressed',String(chosen));x.classList.toggle('primary-button',chosen);x.classList.toggle('secondary-button',!chosen);x.textContent=chosen?'Selezionato':'Scegli';});forms.forEach(f=>{f.hidden=f.dataset.candidatePanel!==b.dataset.candidateChoose;});});});
  search.addEventListener('input',()=>{const q=search.value.trim().toLocaleLowerCase('it');rows.forEach(row=>row.hidden=!row.textContent.toLocaleLowerCase('it').includes(q));panel.querySelectorAll('.g3-match-group').forEach(g=>g.hidden=!g.querySelector('[data-candidate-row]:not([hidden])'));panel.querySelector('[data-candidate-empty]').hidden=rows.some(r=>!r.hidden);});
 });
}
window.addEventListener('load',()=>{
 g3PolishWorkflow(document);
 g3InitCandidates(document);
 const period=document.getElementById('g3-appointment-period'),status=document.getElementById('g3-appointment-status');
 if(period&&status){const rows=[...document.querySelectorAll('[data-appointment-status]')];const update=()=>{let n=0;rows.forEach(row=>{const s=row.dataset.appointmentStatus;const historical=['PERFORMED','CANCELLED','SUPERSEDED'].includes(s);row.hidden=!(status.value==='all'||status.value===s)||!(period.value==='all'||(period.value==='history')===historical);if(!row.hidden)n++;});document.getElementById('g3-appointment-empty').hidden=n!==0;};period.addEventListener('change',update);status.addEventListener('change',update);update();}
 const modal=document.getElementById('g3-request-modal');if(!modal?.showModal)return;
 const body=document.getElementById('g3-request-modal-body'),action=document.getElementById('g3-request-modal-action'),page=document.getElementById('g3-request-modal-page');let abort=null,trigger=null,workflowUrl=null,busy=false,dirty=false,loading=false;
 function clean(doc){const content=doc.getElementById('g3-workflow-content');if(!content)throw Error('Dettaglio non disponibile');content.querySelectorAll('script,iframe,object,embed').forEach(el=>el.remove());return document.importNode(content,true);}
 function render(doc,notice){const previousScroll=body.scrollTop;const content=clean(doc);body.replaceChildren(content);if(notice){const p=document.createElement('p');p.className=notice.error?'banco-error':'dashboard-notice';p.setAttribute('role',notice.error?'alert':'status');p.textContent=notice.text;content.prepend(p);}document.getElementById('g3-request-modal-title').textContent=content.dataset.modalTitle||'Richiesta';document.getElementById('g3-request-modal-subtitle').textContent=content.dataset.modalSubtitle||'';action.replaceChildren();const start=content.querySelector('form[data-workflow-start]');if(start&&content.dataset.requestStatus==='DA_VALUTARE')action.append(start);g3InitModes(body);g3PolishWorkflow(body);g3InitCandidates(body);body.scrollTop=0;modal.scrollTop=0;const invalid=body.querySelector('[aria-invalid=true]:not([disabled])');if(invalid){body.inert=false;body.scrollTop=previousScroll;invalid.focus({preventScroll:true});const field=invalid.closest('label')||invalid;const bounds=body.getBoundingClientRect(),rect=field.getBoundingClientRect();if(rect.top<bounds.top||rect.bottom>bounds.bottom)field.scrollIntoView({block:'nearest'});}else{const title=modal.querySelector('#g3-request-modal-title');title.tabIndex=-1;title.focus({preventScroll:true});}}
 async function getWorkflow(signal){const response=await fetch(workflowUrl,{credentials:'same-origin',signal,headers:{Accept:'text/html'},cache:'no-store'});if(!response.ok||response.redirected)throw Error('Dettaglio non disponibile');return new DOMParser().parseFromString(await response.text(),'text/html');}
 function showError(text){const p=document.createElement('p');p.className='banco-error';p.setAttribute('role','alert');p.textContent=text;body.prepend(p);page.hidden=false;body.scrollTop=0;modal.scrollTop=0;}
 modal.addEventListener('close',()=>{abort?.abort();abort=null;body.replaceChildren();action.replaceChildren();if(dirty){location.reload();return;}trigger?.focus({preventScroll:true});});
 modal.addEventListener('cancel',e=>{if(busy){e.preventDefault();e.stopImmediatePropagation();}},true);
 modal.addEventListener('click',e=>{if(busy&&(e.target===modal||e.target.closest('[data-close-dialog]'))){e.preventDefault();e.stopImmediatePropagation();}},true);
 modal.addEventListener('submit',async e=>{
  const form=e.target;if(!(form instanceof HTMLFormElement)||form.method.toLowerCase()!=='post')return;
  const url=new URL(form.action,location.href);const base=workflowUrl?.pathname.replace(/\/workflow$/,'');if(url.origin!==location.origin||!base||!(url.pathname===base+'/start'||url.pathname.startsWith(base+'/workflow/')))return;
  e.preventDefault();if(busy)return;const data=new URLSearchParams(new FormData(form));if(e.submitter?.name)data.append(e.submitter.name,e.submitter.value);
  busy=true;dirty=true;body.inert=true;action.inert=true;modal.setAttribute('aria-busy','true');modal.querySelectorAll('[data-close-dialog]').forEach(b=>b.disabled=true);
  try{const response=await fetch(url,{method:'POST',credentials:'same-origin',body:data,headers:{Accept:'text/html'},cache:'no-store'});if(!response.ok)throw Error('Operazione non confermata');const destination=new URL(response.url||workflowUrl.href);if(destination.origin!==location.origin||![base,workflowUrl.pathname].includes(destination.pathname))throw Error('Sessione o risposta non valida');let doc=new DOMParser().parseFromString(await response.text(),'text/html');let notice=null;if(!doc.getElementById('g3-workflow-content')){const message=doc.querySelector('.banco-feedback,.banco-error');notice=message?{text:message.textContent.trim(),error:message.classList.contains('banco-error')}:null;doc=await getWorkflow();}render(doc,notice);}
  catch(err){showError('Non è stato possibile verificare l’esito. Chiudi e aggiorna la lista prima di riprovare; nessun invio automatico verrà ripetuto.');action.replaceChildren();body.querySelectorAll('form button[type=submit]').forEach(b=>b.disabled=true);}
  finally{busy=false;body.inert=false;action.inert=false;modal.removeAttribute('aria-busy');modal.querySelectorAll('[data-close-dialog]').forEach(b=>b.disabled=false);}
 });
 document.querySelectorAll('a[data-workflow-url]').forEach(link=>{link.setAttribute('aria-haspopup','dialog');link.addEventListener('click',async e=>{
  if(e.ctrlKey||e.metaKey||e.shiftKey||e.altKey||e.button!==0)return;const url=new URL(link.dataset.workflowUrl,location.href);if(url.origin!==location.origin)return;e.preventDefault();if(modal.open||loading)return;trigger=link;workflowUrl=url;dirty=false;page.href=url.href;page.hidden=true;document.getElementById('g3-request-modal-title').textContent=link.dataset.requestTitle||'Richiesta';document.getElementById('g3-request-modal-subtitle').textContent=link.dataset.requestSubtitle||'';body.textContent='Caricamento della richiesta…';action.replaceChildren();const mobile=matchMedia('(max-width:767px)').matches;
  const controller=new AbortController();abort=controller;loading=true;let timedOut=false;
  if(mobile){link.setAttribute('aria-busy','true');link.setAttribute('data-g3-request-loading','');}else modal.showModal();
  const timeout=mobile?setTimeout(()=>{timedOut=true;controller.abort();},10000):null;
  try{const doc=await getWorkflow(controller.signal);if(!controller.signal.aborted&&(mobile||modal.open)){render(doc);if(mobile){modal.showModal();document.getElementById('g3-request-modal-title').focus({preventScroll:true});}}}
  catch(err){if(!controller.signal.aborted||timedOut){page.hidden=false;body.textContent='Non è stato possibile caricare il dettaglio. Usa Apri pagina per continuare.';if(mobile&&!modal.open)modal.showModal();}}
  finally{clearTimeout(timeout);loading=false;link.removeAttribute('aria-busy');link.removeAttribute('data-g3-request-loading');}
 });});
});
