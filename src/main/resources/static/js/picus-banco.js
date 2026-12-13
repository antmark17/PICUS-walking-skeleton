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
  const actor = byId('bancoActorFilter');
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
  const normalizeSearch = value => String(value || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase('it');
  const initialStatus = new URLSearchParams(location.search).get('g3Status');
  if ([...status.options].some(o => o.value === initialStatus)) status.value = initialStatus;
  const shortcuts = document.createElement('div');
  shortcuts.className = 'v355-quick-filters'; shortcuts.setAttribute('role','group');
  shortcuts.setAttribute('aria-label','Filtri rapidi per stato');
  const shortcutButtons = new Map();
  for (const option of status.options) {
    const n = rows.filter(r => option.value === 'all' || r.dataset.status === option.value || (option.value === 'programmazione' && ['DA_VALUTARE','IN_ELABORAZIONE'].includes(r.dataset.status))).length;
    const button = document.createElement('button'); button.type = 'button';
    const label = document.createElement('span'); label.textContent = option.value === 'all' ? 'Tutte' : option.textContent.trim();
    const badge = document.createElement('span'); badge.className = 'v355-filter-count'; badge.textContent = String(n);
    button.append(label,badge); button.setAttribute('aria-pressed','false');
    button.addEventListener('click',()=>{ status.value=option.value; status.dispatchEvent(new Event('change',{bubbles:true})); });
    shortcutButtons.set(option.value,button); shortcuts.append(button);
  }
  const toolbar = search.closest('[role="search"]');
  if (toolbar) toolbar.before(shortcuts);
  const syncShortcuts = () => shortcutButtons.forEach((button,value)=>button.setAttribute('aria-pressed',String(status.value===value)));
  const matches = el => {
    const q = normalizeSearch(search.value.trim());
    return (status.value === 'all' || el.dataset.status === status.value)
      && (!measure || measure.value === 'all' || el.dataset.measure === measure.value)
      && (!org || org.value === 'all' || el.dataset.org === org.value)
      && (!actor || actor.value === 'all' || el.dataset.actor === actor.value)
      && normalizeSearch(el.dataset.search).includes(q);
  };
  function render() {
    syncShortcuts();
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
  [measure, org, actor].forEach(el => el?.addEventListener('change', () => { page = 1; render(); }));
  reset.addEventListener('click', () => { search.value = ''; status.value = 'all'; if(measure) measure.value = 'all'; if(org) org.value = 'all'; if(actor) actor.value = 'all'; page = 1; render(); search.focus(); });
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
// Keep controls in a permanent toolbar. Only the associated form panel expands.
let g3ActionSequence = 0;
function g3BuildActionGroup(group) {
 if (group.dataset.actionReady) return;
 const details = [...group.children].filter(el => el.tagName === 'DETAILS');
 if (!details.length) return;
 group.dataset.actionReady = 'true';
 const toolbar = document.createElement('div'); toolbar.className = 'g3-action-toolbar'; toolbar.setAttribute('role','group'); toolbar.setAttribute('aria-label', group.getAttribute('aria-label') || 'Azioni');
 const panels = document.createElement('div'); panels.className = 'g3-action-panels';
 const entries = details.map(detail => {
   const summary = detail.querySelector(':scope > summary');
   const button = document.createElement('button'); button.type = 'button';
   button.className = 'g3-action-trigger'; button.textContent = summary.textContent.trim();
   if (detail.matches('.g3-appointment-cancel,.g3-critical-disclosure')) button.classList.add('g3-action-danger');
   const panel = document.createElement('section'); panel.className = 'g3-action-editor';
   const id = 'g3-action-' + (++g3ActionSequence); button.id = id + '-button'; panel.id = id;
   button.setAttribute('aria-controls', id); panel.setAttribute('aria-labelledby', button.id);
   const initiallyOpen = detail.open || !!detail.querySelector('[aria-invalid=true],.g3-appointment-feedback');
   [...detail.childNodes].filter(node => node !== summary).forEach(node => panel.append(node));
   toolbar.append(button); panels.append(panel); detail.remove();
   return {button,panel,initiallyOpen};
 });
 group.append(toolbar,panels);
 let selected = null;
 function activate(entry) {
   selected = entry;
   entries.forEach(item => {const open = item === selected; item.button.setAttribute('aria-expanded', String(open)); item.panel.hidden = !open;});
   panels.hidden = !selected;
 }
 entries.forEach(entry => entry.button.addEventListener('click', () => activate(selected === entry ? null : entry)));
 activate(entries.find(entry => entry.initiallyOpen) || null);
}
function g3PolishWorkflow(scope){
 scope.querySelectorAll('#g3-workflow-content [aria-invalid=true]').forEach(field=>{let parent=field.closest('details');while(parent){parent.open=true;parent=parent.parentElement?.closest('details');}});
 scope.querySelectorAll('#g3-workflow-content').forEach(content=>{
   if(content.dataset.workspaceReady)return;
   content.dataset.workspaceReady='true';
   const intro=content.querySelector(':scope > .g3-workflow-intro'), timeline=content.querySelector(':scope > .g3-workflow-timeline'), history=content.querySelector(':scope > .g3-proposal-history'), decision=content.querySelector(':scope > .g3-decision-panel'), appointments=content.querySelector(':scope > .g3-appointment-history');
   const matching=content.querySelector(':scope > .g3-matching-panel'), schedule=content.querySelector(':scope > .g3-schedule-panel');
   if(appointments && !appointments.querySelector('.g3-item') && (matching || schedule)) appointments.classList.add('g3-no-appointments');
   // The current task comes first. History is still reachable, including pending proposal withdrawal.
   const archive=document.createElement('section');archive.className='dashboard-panel g3-workflow-archive';
   const title=document.createElement('h2');title.textContent='Storico e attività';archive.append(title);
   if(timeline){const disclosure=timeline.querySelector('details');if(disclosure){archive.append(disclosure);disclosure.classList.add('g3-archive-disclosure');}timeline.remove();}
   if(history){const disclosure=document.createElement('details');disclosure.className='g3-archive-disclosure';const summary=document.createElement('summary');summary.textContent='Storico delle proposte';disclosure.append(summary);const heading=history.querySelector(':scope > h2');heading?.remove();while(history.firstChild)disclosure.append(history.firstChild);disclosure.open=!!disclosure.querySelector('form,[aria-invalid=true]');archive.append(disclosure);history.remove();}
   if(decision) content.insertBefore(archive,decision);else content.append(archive);
   content.querySelectorAll('[data-g3-action-group]').forEach(g3BuildActionGroup);
 });
 scope.querySelectorAll('.g3-event-meta time[datetime]').forEach(time=>{const date=new Date(time.dateTime);if(!Number.isNaN(date.getTime()))time.textContent=new Intl.DateTimeFormat('it-IT',{dateStyle:'short',timeStyle:'short',timeZone:'Europe/Rome'}).format(date);});
 scope.querySelectorAll('form.g3-final-decision').forEach(form=>{const reason=form.querySelector('select[name=reason]'),confirm=form.querySelector('input[name=confirmed]'),button=form.querySelector('button[type=submit]');if(!reason||!confirm||!button)return;const sync=()=>{button.disabled=!reason.value||!confirm.checked;};form.addEventListener('change',sync);sync();});
}
function g3InitCandidates(scope){
 scope.querySelectorAll('.g3-matching-panel').forEach(panel=>{
  const rows=[...panel.querySelectorAll('[data-candidate-row]')];
  const buttons=[...panel.querySelectorAll('[data-candidate-choose]')];
  const forms=[...panel.querySelectorAll('[data-candidate-panel]')];
  const search=panel.querySelector('[data-candidate-search]');
  if(!search || panel.dataset.candidatesInitialized) return;
  panel.dataset.candidatesInitialized='true';
  let selected=null;
  function selectCandidate(next){
   selected=next;
   buttons.forEach(b=>{
    const chosen=selected!==null && b.dataset.candidateChoose===selected;
    b.setAttribute('aria-pressed',String(chosen));
    b.classList.remove('primary-button');
    b.classList.add('secondary-button');
    b.textContent=chosen?'Selezionato':'Scegli';
    b.closest('[data-candidate-row]')?.classList.toggle('g3-candidate-selected',chosen);
   });
   forms.forEach(f=>{
    const active=selected!==null && f.dataset.candidatePanel===selected;
    f.hidden=!active;
    if(!active) f.querySelectorAll('input[type=checkbox]').forEach(c=>c.checked=false);
   });
  }
  selectCandidate(null);
  buttons.forEach(b=>{
   b.hidden=false;
   b.addEventListener('click',()=>selectCandidate(selected===b.dataset.candidateChoose?null:b.dataset.candidateChoose));
  });
  search.addEventListener('input',()=>{
   const q=search.value.trim().toLocaleLowerCase('it');
   rows.forEach(row=>row.hidden=!row.textContent.toLocaleLowerCase('it').includes(q));
   if(selected!==null && buttons.some(b=>b.dataset.candidateChoose===selected && b.closest('[data-candidate-row]')?.hidden)) selectCandidate(null);
   panel.querySelectorAll('.g3-match-group').forEach(g=>g.hidden=!g.querySelector('[data-candidate-row]:not([hidden])'));
   const empty=panel.querySelector('[data-candidate-empty]');
   if(empty) empty.hidden=rows.some(r=>!r.hidden);
  });
 });
 window.PicusTerritory?.scan(scope);
}
window.addEventListener('load',()=>{
 g3PolishWorkflow(document);
 g3InitCandidates(document);
 const period=document.getElementById('g3-appointment-period'),status=document.getElementById('g3-appointment-status');
 if(period&&status){
   const rows=[...document.querySelectorAll('[data-appointment-status]')];
   const grid=document.getElementById('g3-calendar-days');
   const monthLabel=document.getElementById('g3-calendar-month');
   const selection=document.getElementById('g3-calendar-selection');
   const formatMonth=new Intl.DateTimeFormat('it-IT',{month:'long',year:'numeric'});
   const formatDay=new Intl.DateTimeFormat('it-IT',{dateStyle:'full'});
   const today=new Date(); let month=new Date(today.getFullYear(),today.getMonth(),1), selected='';
   const key=d=>`${d.getFullYear()}-${String(d.getMonth()+1).padStart(2,'0')}-${String(d.getDate()).padStart(2,'0')}`;
   const matches=row=>{const s=row.dataset.appointmentStatus;const historical=['PERFORMED','CANCELLED','SUPERSEDED'].includes(s);return (status.value==='all'||status.value===s)&&(period.value==='all'||(period.value==='history')===historical);};
   function update(){
     let n=0;rows.forEach(row=>{row.hidden=!matches(row)||!!selected&&row.dataset.appointmentDate!==selected;if(!row.hidden)n++;});
     document.getElementById('g3-appointment-empty').hidden=n!==0;
     const countLabel=document.getElementById('g3-appointment-count');
     if(countLabel)countLabel.textContent=n===1?'1 appuntamento':`${n} appuntamenti`;
     const list=document.getElementById('g3-appointment-list');if(list)list.scrollTop=0;
     if(!grid)return;
     monthLabel.textContent=formatMonth.format(month);
     grid.replaceChildren();
     const counts=new Map();rows.filter(matches).forEach(row=>{const k=row.dataset.appointmentDate;counts.set(k,(counts.get(k)||0)+1);});
     const offset=(month.getDay()+6)%7; const days=new Date(month.getFullYear(),month.getMonth()+1,0).getDate();
     for(let i=0;i<offset;i++){const blank=document.createElement('span');blank.setAttribute('aria-hidden','true');grid.append(blank);}
     for(let i=1;i<=days;i++){
       const date=new Date(month.getFullYear(),month.getMonth(),i), k=key(date), count=counts.get(k)||0;
       const button=document.createElement('button');button.type='button';button.className='g3-calendar-day';button.dataset.day=k;
       button.setAttribute('aria-pressed',String(selected===k));button.setAttribute('aria-label',`${formatDay.format(date)}, ${count} appuntamenti`);
       if(k===key(today))button.setAttribute('aria-current','date');
       const number=document.createElement('span');number.textContent=i;button.append(number);
       if(count){const badge=document.createElement('small');badge.textContent=count;badge.setAttribute('aria-hidden','true');button.append(badge);}
       button.addEventListener('click',()=>{selected=selected===k?'':k;update();grid.querySelector(`[data-day="${k}"]`)?.focus();});grid.append(button);
     }
     if(selection){selection.hidden=!selected;selection.textContent=selected?formatDay.format(new Date(selected+'T12:00:00')):'';}
     const reset=document.getElementById('g3-calendar-reset');if(reset)reset.disabled=!selected;
   }
   function move(delta){month=new Date(month.getFullYear(),month.getMonth()+delta,1);selected='';update();}
   document.getElementById('g3-calendar-prev')?.addEventListener('click',()=>move(-1));
   document.getElementById('g3-calendar-next')?.addEventListener('click',()=>move(1));
   document.getElementById('g3-calendar-reset')?.addEventListener('click',()=>{selected='';update();});
   period.addEventListener('change',update);status.addEventListener('change',update);update();
 }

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

// V34.10: dismiss the refresh disclosure without closing the request dialog.
document.addEventListener('click', event => {
  document.querySelectorAll('.g3-search-refresh[open]').forEach(disclosure => {
    if (!disclosure.contains(event.target)) disclosure.open = false;
  });
});
document.addEventListener('keydown', event => {
  if (event.key !== 'Escape') return;
  const disclosure = event.target.closest?.('.g3-search-refresh[open]');
  if (!disclosure) return;
  event.preventDefault();
  event.stopPropagation();
  disclosure.open = false;
  disclosure.querySelector('summary')?.focus();
}, true);
