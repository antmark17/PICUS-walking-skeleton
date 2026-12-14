// PICUS local Lucide SVG subset. License: docs/G3-V35.11-UI.md.
const PICUS_ICONS = Object.freeze({
  'chevron-right':'<path d="m9 18 6-6-6-6"/>',
  'arrow-up':'<path d="m5 12 7-7 7 7"/><path d="M12 19V5"/>',
  'arrow-down':'<path d="M12 5v14"/><path d="m19 12-7 7-7-7"/>',
  'copy':'<rect width="14" height="14" x="8" y="8" rx="2" ry="2"/><path d="M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2"/>',
  'ellipsis':'<circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/><circle cx="5" cy="12" r="1"/>',
  'info':'<circle cx="12" cy="12" r="10"/><path d="M12 16v-4"/><path d="M12 8h.01"/>'
});
function picusIcon(name) {
  const svg=document.createElementNS('http://www.w3.org/2000/svg','svg');
  for(const [key,value] of Object.entries({viewBox:'0 0 24 24',width:'16',height:'16',fill:'none',stroke:'currentColor','stroke-width':'1.8','stroke-linecap':'round','stroke-linejoin':'round','aria-hidden':'true',focusable:'false',class:'lucide lucide-'+name+' picus-ui-icon'}))svg.setAttribute(key,value);
  svg.innerHTML=PICUS_ICONS[name]||''; return svg;
}
function picusPaintIcons(scope) {
  scope.querySelectorAll('[data-picus-icon]').forEach(el=>{if(!el.querySelector('svg'))el.replaceChildren(picusIcon(el.dataset.picusIcon));});
}

/* PICUS Banco — ricerca e paginazione locali; conferma di un POST vero verso G2. */
'use strict';
document.addEventListener('DOMContentLoaded', () => {
  window.addEventListener('pageshow', () => {
    document.querySelectorAll('form[data-workflow-start][data-submitting]').forEach(form => {
      delete form.dataset.submitting;form.removeAttribute('aria-busy');
      const button=form.querySelector('button[type="submit"]');
      if(button){button.disabled=false;button.textContent='Avvia elaborazione';}
    });
  });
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
  const params = new URLSearchParams(location.search);
  const controls = [[status,'g3Status'],[measure,'g3Measure'],[org,'g3Org'],[actor,'g3Actor']];
  controls.forEach(([el,key]) => { if(el && [...el.options].some(o=>o.value===params.get(key))) el.value=params.get(key); });
  search.value=params.get('g3Search')||'';
  page=Math.max(1,parseInt(params.get('g3Page'),10)||1);
  let direction=params.get('g3Sort')==='asc'?'asc':'desc';
  const parseDate = value => {const m=/^(\d{2})\/(\d{2})\/(\d{4}),\s*(\d{2}):(\d{2})$/.exec(value.trim());return m?Date.UTC(+m[3],+m[2]-1,+m[1],+m[4],+m[5]):NaN;};
  const todayParts=new Intl.DateTimeFormat('en-CA',{timeZone:'Europe/Rome',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(new Date());
  const part=k=>+todayParts.find(p=>p.type===k).value;
  const today=Date.UTC(part('year'),part('month')-1,part('day'));
  const actions=new Set(['Avvia elaborazione','Scegli erogatore','Verifica prestazione','Pubblica appuntamento','Programma appuntamento','Gestisci segnalazione']);
  const displayAction=value=>({ 'Attesa operatore: conferma':'Attesa conferma appuntamento · operatore', 'Attesa OPT: conferma':'Attesa conferma appuntamento · OPT', 'Attesa operatore: proposta':'Attesa risposta alla proposta · operatore', 'Attesa OPT: proposta':'Attesa risposta alla proposta · OPT' }[value]||value);
  rows.forEach((row,index)=>{
    const task=row.querySelector('.v3510-task');row.dataset.action=task?.textContent.trim()||'Nessuna azione';
    const time=parseDate(row.querySelector('[data-v3510-date]')?.textContent||'');row.dataset.sortTime=String(time);row.dataset.originalIndex=String(index);
    if(Number.isFinite(time)){const days=Math.floor((today-Math.floor(time/86400000)*86400000)/86400000);const age=row.querySelector('[data-v3510-age]');if(age && days>=0)age.textContent=days===0?'Oggi':days===1?'Ieri':`${days} giorni fa`;}
    if(task)task.textContent=displayAction(row.dataset.action);
    picusPaintIcons(row);
    row.addEventListener('click',e=>{if(e.defaultPrevented||e.button!==0||e.ctrlKey||e.metaKey||e.shiftKey||e.altKey||e.target.closest('a,button,input,select,textarea,label')||window.getSelection()?.toString())return;const link=row.querySelector('.v3510-request-link');if(link)location.assign(link.href);});
  });
  const extraActions=[...new Set(rows.filter(r=>r.dataset.actor==='BANCO').map(r=>r.dataset.action).filter(a=>!actions.has(a)))];
  const previousAction=params.get('g3Action');
  const shortcutValues=[...new Set(['all',...actions,...extraActions,...(previousAction&&rows.some(r=>r.dataset.action===previousAction)?[previousAction]:[])])];
  // Only surface additional actions when actually present; counts refer to the full server-rendered list.
  const shortcuts=document.createElement('div');shortcuts.className='v355-quick-filters v3510-action-filters';shortcuts.setAttribute('role','group');shortcuts.setAttribute('aria-label','Filtri rapidi per prossima azione');
  let selectedAction=shortcutValues.includes(params.get('g3Action'))?params.get('g3Action'):'all';
  const shortcutButtons=new Map();
  shortcutValues.forEach(value=>{
    const n=rows.filter(r=>value==='all'||r.dataset.action===value).length;
    if(!n&&!['all','Avvia elaborazione','Scegli erogatore','Verifica prestazione','Pubblica appuntamento','Programma appuntamento'].includes(value))return;
    const button=document.createElement('button');button.type='button';const label=document.createElement('span');label.textContent=value==='all'?'Tutte':value==='Avvia elaborazione'?'Da valutare':displayAction(value);button.classList.toggle('v3511-zero',n===0);
    const badge=document.createElement('span');badge.className='v355-filter-count';badge.textContent=String(n);button.append(label,badge);button.setAttribute('aria-pressed','false');
    button.addEventListener('click',()=>{selectedAction=value;page=1;render();});shortcutButtons.set(value,button);shortcuts.append(button);
  });
  search.closest('[role="search"]')?.before(shortcuts);
  if(!shortcutButtons.has(selectedAction))selectedAction='all';
  const matches=el=>(selectedAction==='all'||el.dataset.action===selectedAction)&&(status.value==='all'||el.dataset.status===status.value)&&(!measure||measure.value==='all'||el.dataset.measure===measure.value)&&(!org||org.value==='all'||el.dataset.org===org.value)&&(!actor||actor.value==='all'||el.dataset.actor===actor.value)&&normalizeSearch(el.dataset.search).includes(normalizeSearch(search.value.trim()));
  const sort=byId('bancoSortDate');
  function persist(){
    const url=new URL(location.href);const set=(key,value,defaultValue)=>value===defaultValue||!value?url.searchParams.delete(key):url.searchParams.set(key,value);
    controls.forEach(([el,key])=>{if(el)set(key,el.value,'all');});set('g3Search',search.value,'');set('g3Action',selectedAction,'all');set('g3Sort',direction,'desc');set('g3Page',String(page),'1');
    try{history.replaceState(history.state,'',url);}catch(e){}try{sessionStorage.setItem('picus:banco:requests:query',url.search);}catch(e){}
  }
  function render(){
    shortcutButtons.forEach((b,v)=>b.setAttribute('aria-pressed',String(selectedAction===v)));
    const ordered=[...rows].sort((a,b)=>{const x=+a.dataset.sortTime,y=+b.dataset.sortTime;return (Number.isFinite(x)&&Number.isFinite(y)?(direction==='asc'?x-y:y-x):0)||+a.dataset.originalIndex-+b.dataset.originalIndex;});
    const tbody=byId('bancoRequestsBody');ordered.forEach(row=>tbody.append(row));
    const matching=ordered.filter(matches),total=matching.length,pages=Math.max(1,Math.ceil(total/perPage));page=Math.min(page,pages);const start=(page-1)*perPage;
    rows.forEach(r=>r.hidden=true);matching.slice(start,start+perPage).forEach(r=>r.hidden=false);
    count.textContent=`${total} di ${rows.length} richieste`;range.textContent=total?`${start+1}–${Math.min(start+perPage,total)} di ${total} richieste`:'0 richieste';current.textContent=`${page} / ${pages}`;previous.disabled=page<=1;next.disabled=page>=pages;
    const active=!!search.value||selectedAction!=='all'||controls.some(([el])=>el&&el.value!=='all');reset.hidden=!active;reset.disabled=!active;empty.hidden=total!==0;empty.textContent=rows.length?'Nessuna richiesta corrisponde ai filtri.':'Nessuna richiesta ricevuta.';
    if(sort){sort.closest('th').setAttribute('aria-sort',direction==='asc'?'ascending':'descending');sort.querySelector('span').replaceChildren(picusIcon(direction==='asc'?'arrow-up':'arrow-down'));}persist();
  }
  search.addEventListener('input',()=>{page=1;render();});controls.forEach(([el])=>el?.addEventListener('change',()=>{page=1;render();}));
  reset.addEventListener('click',()=>{search.value='';selectedAction='all';controls.forEach(([el])=>{if(el)el.value='all';});page=1;render();search.focus();});
  sort?.addEventListener('click',()=>{direction=direction==='asc'?'desc':'asc';page=1;render();});previous.addEventListener('click',()=>{if(page>1){page--;render();}});next.addEventListener('click',()=>{page++;render();});render();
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
// Keep weekly hours out of the card's layout and out of the dialog's scroll flow.
let g3HoursSequence = 0;
function g3InitHoursPopovers(content) {
 if (typeof HTMLElement.prototype.showPopover !== 'function') return;
 const panels = [];
 const closeHours = () => panels.forEach(p => {if(p.matches(':popover-open'))p.hidePopover();});
 content.querySelectorAll('.v359-candidate-card .g3-availability-details').forEach(details => {
   const summary = details.querySelector(':scope > summary');
   if (!summary) return;
   const id = 'g3-hours-' + (++g3HoursSequence);
   const trigger = document.createElement('button');trigger.type='button';trigger.className='v359-hours-trigger';
   trigger.textContent=[...summary.children].filter(el=>!el.classList.contains('v359-hours-hint')).map(el=>el.textContent.trim()).filter(Boolean).join(' · ') + (content.closest('.v3510-detail')?'':' · Mostra orari');
   trigger.setAttribute('aria-expanded','false');trigger.setAttribute('aria-controls',id);trigger.setAttribute('popovertarget',id);
   trigger.dataset.availabilitySummary=summary.querySelector('span')?.textContent.trim() || '';
   const panel=document.createElement('div');panel.id=id;panel.className='v359-hours-popover';panel.setAttribute('popover','auto');panel.setAttribute('role','region');panel.setAttribute('aria-labelledby',id+'-title');
   const header=document.createElement('div');header.className='v359-hours-header';
   const heading=document.createElement('div');const title=document.createElement('strong');title.id=id+'-title';title.textContent='Disponibilità dichiarata';
   const provider=document.createElement('p');provider.textContent=details.closest('.v359-candidate-card')?.querySelector('.g3-match-name')?.textContent.trim() || 'Erogatore';heading.append(title,provider);
   const close=document.createElement('button');close.type='button';close.className='v359-hours-close';close.textContent='×';close.setAttribute('aria-label','Chiudi orari');header.append(heading,close);panel.append(header);
   [...details.children].filter(el=>el!==summary).forEach(el=>panel.append(el));
   details.replaceWith(trigger,panel);panels.push(panel);
   function position(){
     const anchor=trigger.getBoundingClientRect(),width=document.documentElement.clientWidth,height=document.documentElement.clientHeight;
     panel.style.left=Math.max(8,Math.min(anchor.left,width-panel.offsetWidth-8))+'px';
     const below=height-anchor.bottom-12,above=anchor.top-12;
     const useBelow=below>=panel.offsetHeight || below>=above;
     panel.style.top=Math.max(8,Math.min(useBelow?anchor.bottom+6:anchor.top-panel.offsetHeight-6,height-panel.offsetHeight-8))+'px';
   }
   // The toggle event runs after opening. Position synchronously before the first paint.
   trigger.addEventListener('click',event=>{
     event.preventDefault();
     if(panel.matches(':popover-open')){panel.hidePopover();trigger.focus({preventScroll:true});return;}
     closeHours();
     panel.style.visibility='hidden';
     try {
       panel.showPopover();
       position();
       trigger.setAttribute('aria-expanded','true');
     } finally {panel.style.removeProperty('visibility');}
     close.focus({preventScroll:true});
   });
   panel.addEventListener('toggle',()=>{
     trigger.setAttribute('aria-expanded',String(panel.matches(':popover-open')));
   });
   close.addEventListener('click',()=>{panel.hidePopover();trigger.focus({preventScroll:true});});
   panel.addEventListener('keydown',event=>{if(event.key==='Escape'){event.preventDefault();event.stopPropagation();panel.hidePopover();trigger.focus({preventScroll:true});}});
 });
 content.addEventListener('click',event=>{if(event.target.closest('[role=tab]'))closeHours();});
 // Close anchored overlays when their containing scroll area moves, but allow scrolling inside the overlay.
 content.addEventListener('scroll',event=>{if(!event.target.closest?.('.v359-hours-popover'))closeHours();},true);
 if(content.closest('.v3510-detail')){window.addEventListener('scroll',closeHours,{passive:true});window.addEventListener('resize',closeHours,{passive:true});}
}
// Keep the restart control in the toolbar; reveal its existing form in a separate row.
function g3InitRestartEditor(content){
 const details=content.querySelector('.g3-search-refresh');
 const toolbar=details?.closest('.g3-search-toolbar');
 const summary=details?.querySelector(':scope > summary');
 const form=details?.querySelector(':scope > form.g3-restart-form');
 if(!toolbar||!summary||!form)return;
 const initiallyOpen=details.open||!!form.querySelector('[aria-invalid=true]');
 const button=document.createElement('button');button.type='button';button.className='secondary-button v359-restart-trigger';
 button.append(...summary.childNodes);button.setAttribute('aria-controls','v359-restart-editor');
 const editor=document.createElement('section');editor.id='v359-restart-editor';editor.className='v359-restart-editor';editor.setAttribute('aria-labelledby','v359-restart-title');
 const title=document.createElement('h3');title.id='v359-restart-title';title.textContent='Riavvia ricerca';
 const description=document.createElement('p');description.textContent='Indica il motivo per avviare un nuovo ciclo di ricerca.';
 const cancel=document.createElement('button');cancel.type='button';cancel.className='secondary-button v359-restart-cancel';cancel.textContent='Annulla';
 // The cancel control is outside the POST form. All existing form fields remain unchanged.
 editor.append(title,description,form,cancel);details.replaceWith(button);toolbar.after(editor);
 const setOpen=(open,focus=false)=>{
   editor.hidden=!open;button.setAttribute('aria-expanded',String(open));
   if(focus){if(open)form.querySelector('select')?.focus({preventScroll:true});else button.focus({preventScroll:true});}
 };
 button.addEventListener('click',()=>setOpen(editor.hidden,true));
 cancel.addEventListener('click',()=>setOpen(false,true));
 editor.addEventListener('keydown',event=>{if(event.key==='Escape'&&!event.defaultPrevented){event.preventDefault();event.stopPropagation();setOpen(false,true);}});
 setOpen(initiallyOpen);
}
function g3PolishWorkflow(scope){
 scope.querySelectorAll('#g3-workflow-content [aria-invalid=true]').forEach(field=>{let parent=field.closest('details');while(parent){parent.open=true;parent=parent.parentElement?.closest('details');}});
 scope.querySelectorAll('#g3-workflow-content').forEach(content=>{
   if(content.dataset.workspaceReady)return;
   content.dataset.workspaceReady='true';
   const intro=content.querySelector(':scope > .g3-workflow-intro');
   const timeline=content.querySelector(':scope > .g3-workflow-timeline');
   const history=content.querySelector(':scope > .g3-proposal-history');
   const decision=content.querySelector(':scope > .g3-decision-panel');
   const appointments=content.querySelector(':scope > .g3-appointment-history');
   const matching=content.querySelector(':scope > .g3-matching-panel');
   const schedule=content.querySelector(':scope > .g3-schedule-panel');
   const unavailable=content.querySelector(':scope > [data-v359-matching-unavailable]');
   const evaluating=content.dataset.requestStatus==='DA_VALUTARE';
   // Keep the server-rendered forms and their conditions. Tabs only organize existing nodes.
   content.querySelectorAll('[data-g3-action-group]').forEach(g3BuildActionGroup);
   if(!intro)return;
   if(timeline&&!evaluating){
     const disclosure=timeline.querySelector('details');
     if(disclosure){
       const heading=document.createElement('h2');heading.textContent='Storico degli eventi';
       disclosure.querySelector(':scope > summary')?.remove();
       timeline.replaceChildren(heading,...disclosure.childNodes);
     }
   }
   const tabs=document.createElement('div');tabs.className='v359-workflow-tabs';tabs.setAttribute('role','tablist');tabs.setAttribute('aria-label','Sezioni della richiesta');
   const entries=[];
   function add(key,label,sections,count){
     sections=sections.filter(Boolean);if(!sections.length)return;
     const button=document.createElement('button');button.type='button';button.id='v359-tab-'+key;button.setAttribute('role','tab');button.setAttribute('aria-controls','v359-panel-'+key);button.textContent=label;
     if(Number(count)>0){const badge=document.createElement('span');badge.className='v359-tab-count';badge.textContent=count;button.append(badge);}
     const panel=document.createElement('div');panel.className='v359-tab-panel';panel.id='v359-panel-'+key;panel.setAttribute('role','tabpanel');panel.setAttribute('aria-labelledby',button.id);panel.tabIndex=0;
     panel.append(...sections);tabs.append(button);entries.push({key,button,panel});
   }
   // Matching-unavailable notice belongs with providers. Keep all other feedback outside tabs.
   add('providers','Erogatori',[matching,unavailable]);
   if(!evaluating){
     add('proposals','Proposte',[history],content.dataset.proposalCount);
     add('appointments','Appuntamenti',[schedule,appointments],content.dataset.appointmentCount);
     add('history','Storico',[timeline]);
   }else{
     // Keep the received event available without presenting empty future stages as tasks.
     history?.remove();appointments?.remove();
     if(timeline)timeline.classList.add('v3513-evaluation-history');
   }
   const direct=!!content.closest('.v3510-detail');
   if(!direct)add('management','Altre azioni',[decision]);
   if(direct){
     const introHeader=intro.querySelector('.v3510-title-row');
     const metadata=intro.querySelector('.v3510-meta');
     if(metadata){const parts=metadata.textContent.split(' · ');if(parts[1]===introHeader?.querySelector('h1')?.textContent)parts.splice(1,1);const owner=intro.querySelector('.v35-overview-cell:not(.v35-overview-state) strong')?.textContent.trim();metadata.textContent=parts.join(' · ')+(owner?' · In carico a: '+owner:'');}
     if(decision&&introHeader){
       const menu=document.createElement('details');menu.className='v3510-more-menu';
       const trigger=document.createElement('summary');trigger.className='secondary-button v3510-more';trigger.append(picusIcon('ellipsis'));trigger.setAttribute('aria-label','Altre azioni sulla richiesta');trigger.title='Altre azioni';
       const choices=document.createElement('div');choices.className='v3510-more-choices';menu.append(trigger,choices);
       const dialog=document.createElement('dialog');dialog.className='v3510-action-dialog';dialog.setAttribute('aria-label','Altre azioni sulla richiesta');const close=document.createElement('button');close.type='button';close.className='secondary-button';close.textContent='Chiudi';dialog.append(decision,close);introHeader.append(menu);content.append(dialog);
       decision.querySelectorAll('.g3-action-trigger').forEach(action=>{const option=document.createElement('button');option.type='button';option.className='v3510-more-option';option.textContent=action.textContent;if(action.classList.contains('g3-action-danger'))option.classList.add('v3510-danger-option');option.addEventListener('click',()=>{menu.open=false;if(action.getAttribute('aria-expanded')!=='true')action.click();dialog.showModal();});choices.append(option);});
       if(!choices.children.length){const option=document.createElement('button');option.type='button';option.className='v3510-more-option';option.textContent='Mostra altre azioni';option.addEventListener('click',()=>{menu.open=false;dialog.showModal();});choices.append(option);}
       document.addEventListener('click',event=>{if(menu.open&&!menu.contains(event.target))menu.open=false;});menu.addEventListener('keydown',event=>{if(event.key==='Escape'){menu.open=false;trigger.focus();}});
       close.addEventListener('click',()=>dialog.close());dialog.addEventListener('close',()=>trigger.focus({preventScroll:true}));if(decision.querySelector('[aria-invalid=true]'))dialog.showModal();
     }
     const code=intro.querySelector('.v3510-code code');
     if(code){const full=code.textContent.trim();code.dataset.fullCode=full;code.title=full;if(full.length>16)code.textContent=full.slice(0,8)+'…'+full.slice(-4);}
     picusPaintIcons(content);
     intro.querySelector('[data-workflow-start]')?.addEventListener('submit',event=>{
       const form=event.currentTarget;
       if(form.dataset.submitting){event.preventDefault();return;}
       form.dataset.submitting='true';form.setAttribute('aria-busy','true');
       const button=form.querySelector('button[type="submit"]');
       if(button){button.disabled=true;button.textContent='Avvio in corso…';}
     });
     intro.querySelector('[data-v3510-copy]')?.addEventListener('click',async()=>{if(!code)return;const result=intro.querySelector('[data-v3510-copy-result]');try{await navigator.clipboard.writeText(code.dataset.fullCode);result.textContent='Copiato';}catch(e){code.textContent=code.dataset.fullCode;const range=document.createRange();range.selectNodeContents(code);getSelection().removeAllRanges();getSelection().addRange(range);result.textContent='Codice selezionato: premi Ctrl+C';}});
     // Move the existing server-rendered breadcrumb into the shared shell, retaining its real links.
     const localPath=content.parentElement.querySelector('.v3510-breadcrumb');const shellPath=document.querySelector('.header-breadcrumb');
     if(localPath&&shellPath){shellPath.replaceChildren(...localPath.childNodes);localPath.remove();shellPath.querySelectorAll('[data-picus-icon]').forEach(el=>el.replaceChildren(picusIcon(el.dataset.picusIcon)));}

     try{const query=sessionStorage.getItem('picus:banco:requests:query');if(query?.startsWith('?')){const link=document.querySelector('[data-v3510-back]');if(link){const url=new URL(link.href,location.href);url.search=query;link.href=url.href;}}}catch(e){}
   }
   if(!entries.length)return;
   intro.after(tabs,...entries.map(e=>e.panel));
   content.dataset.tabbed='true';
   function activate(entry,focus=false){
     if(!entry)return;
     entries.forEach(e=>{const selected=e===entry;e.button.setAttribute('aria-selected',String(selected));e.button.tabIndex=selected?0:-1;e.panel.hidden=!selected;});
     if(focus){entry.panel.scrollTop=0;entry.button.focus({preventScroll:true});if(!content.closest('#g3-request-modal'))tabs.scrollIntoView({block:'nearest'});}
   }
   entries.forEach((entry,index)=>{
     entry.button.addEventListener('click',()=>activate(entry,true));
     entry.button.addEventListener('keydown',event=>{
       let next;
       if(event.key==='ArrowRight')next=(index+1)%entries.length;
       else if(event.key==='ArrowLeft')next=(index+entries.length-1)%entries.length;
       else if(event.key==='Home')next=0;
       else if(event.key==='End')next=entries.length-1;
       else return;
       event.preventDefault();activate(entries[next],true);
     });
   });
   const byKey=key=>entries.find(e=>e.key===key);
   const invalid=entries.find(e=>e.panel.querySelector('[aria-invalid="true"]:not([disabled])'));
   const operational=content.dataset.terminal==='true'?byKey('history'):
     content.dataset.hasOpenChanges==='true'?byKey('appointments'):
     (matching||unavailable)?byKey('providers'):
     (schedule||content.dataset.activeAppointment==='true')?byKey('appointments'):
     content.dataset.activeProposal==='true'?byKey('proposals'):byKey('history');
   activate(invalid||operational||entries[0]);
   content.querySelector('[data-v359-jump]')?.addEventListener('click',event=>{
     const target=content.querySelector('#v359-candidates');if(!target)return;
     event.preventDefault();activate(byKey('providers'));target.focus({preventScroll:true});target.scrollIntoView({block:'nearest'});
   });
   // Use a native top-layer popover; older browsers keep the original disclosure.
   g3InitRestartEditor(content);
   g3InitHoursPopovers(content);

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
  if(panel.dataset.candidatesInitialized) return;
  panel.dataset.candidatesInitialized='true';
  let selected=null;
  function selectCandidate(next){
   selected=next;
   buttons.forEach(b=>{
    const chosen=selected!==null && b.dataset.candidateChoose===selected;
    b.setAttribute('aria-pressed',String(chosen));
    b.classList.remove('primary-button');
    b.classList.add('secondary-button');
    b.textContent=chosen?'Selezionato':'Scegli erogatore';
    b.closest('[data-candidate-row]')?.classList.toggle('g3-candidate-selected',chosen);
   });
   forms.forEach(f=>{
    const active=selected!==null && f.dataset.candidatePanel===selected;
    f.hidden=!active;
    if(!active) f.querySelectorAll('input[type=checkbox]').forEach(c=>c.checked=false);
   });
  }
  const direct=!!panel.closest('.v3510-detail');
  let confirmation=null,confirmationTrigger=null;
  if(direct&&forms.length&&typeof HTMLDialogElement.prototype.showModal==='function'){
    confirmation=document.createElement('dialog');confirmation.className='v3510-confirm-dialog';confirmation.setAttribute('aria-label','Conferma scelta erogatore');
    const cancel=document.createElement('button');cancel.type='button';cancel.className='secondary-button v3510-confirm-cancel';cancel.textContent='Annulla';confirmation.append(...forms,cancel);panel.append(confirmation);
    cancel.addEventListener('click',()=>confirmation.close());confirmation.addEventListener('close',()=>{selectCandidate(null);confirmationTrigger?.focus({preventScroll:true});});
  }
  selectCandidate(null);
  buttons.forEach(b=>{
   b.hidden=false;
   b.addEventListener('click',()=>{
    const next=confirmation?b.dataset.candidateChoose:(selected===b.dataset.candidateChoose?null:b.dataset.candidateChoose);
    selectCandidate(next);
    if(confirmation&&next!==null){confirmationTrigger=b;if(!confirmation.open)confirmation.showModal();return;}
    if(next!==null){const active=forms.find(f=>f.dataset.candidatePanel===next);const heading=active?.querySelector('h3');if(heading){heading.focus({preventScroll:true});heading.scrollIntoView({block:'nearest'});}}
   });
  });
  search?.addEventListener('input',()=>{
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
 function render(doc,notice){const previousScroll=body.scrollTop;const content=clean(doc);body.replaceChildren(content);if(notice){const p=document.createElement('p');p.className=notice.error?'banco-error':'dashboard-notice';p.setAttribute('role',notice.error?'alert':'status');p.textContent=notice.text;content.prepend(p);}document.getElementById('g3-request-modal-title').textContent=content.dataset.uxTitle||content.dataset.modalTitle||'Richiesta';const parts=(content.dataset.modalSubtitle||'').split(' · ');if(content.dataset.uxTitle&&parts[1]===content.dataset.uxTitle)parts.splice(1,1);document.getElementById('g3-request-modal-subtitle').textContent=[parts.join(' · '),content.dataset.uxTitle?content.dataset.modalTitle:''].filter(Boolean).join(' · ');action.replaceChildren();const start=content.querySelector('form[data-workflow-start]');if(start&&content.dataset.requestStatus==='DA_VALUTARE')action.append(start);g3InitModes(body);g3PolishWorkflow(body);g3InitCandidates(body);body.scrollTop=0;modal.scrollTop=0;const invalid=body.querySelector('[aria-invalid=true]:not([disabled])');if(invalid){body.inert=false;body.scrollTop=previousScroll;invalid.focus({preventScroll:true});const field=invalid.closest('label')||invalid;const bounds=body.getBoundingClientRect(),rect=field.getBoundingClientRect();if(rect.top<bounds.top||rect.bottom>bounds.bottom)field.scrollIntoView({block:'nearest'});}else{const title=modal.querySelector('#g3-request-modal-title');title.tabIndex=-1;title.focus({preventScroll:true});}}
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


/* PICUS V35.14 — conferma invio proposta (solo dialog esistente). */
(() => {
  'use strict';
  let sequence = 0;
  function enhance(dialog) {
    if (dialog.dataset.v3514Ready) return;
    const cancel = dialog.querySelector('.v3510-confirm-cancel');
    const panels = [...dialog.querySelectorAll('[data-candidate-panel]')];
    if (!cancel || !panels.length) return;
    const entries = panels.map(panel => {
      const heading = panel.querySelector('h3');
      const form = panel.querySelector('form.g3-candidate-form');
      const checks = form?.querySelector('.g3-candidate-checks');
      const submit = form?.querySelector('button[type="submit"]');
      const original = heading?.textContent.trim() || '';
      const name = heading?.querySelector('span')?.textContent.trim() ||
        original.replace(/^(?:Candidato scelto\s*:|Invia proposta a)\s*/i, '').trim();
      return {panel, heading, form, checks, submit, name};
    });
    if (entries.some(e => !e.heading || !e.form || !e.checks || !e.submit || !e.name)) return;
    dialog.dataset.v3514Ready = 'true';
    dialog.classList.add('v3514-proposal-dialog');
    dialog.removeAttribute('aria-label');
    entries.forEach(entry => {
      const {heading, form, checks, submit, name} = entry;
      const id = 'v3514-proposal-' + (++sequence);
      heading.id = id + '-title';
      heading.classList.add('v3514-proposal-title');
      heading.tabIndex = -1;
      heading.textContent = 'Conferma invio proposta';
      const description = document.createElement('p');
      description.className = 'v3514-proposal-description';
      description.id = id + '-description';
      const recipient = document.createElement('strong');
      recipient.textContent = name;
      description.append('Stai per inviare una proposta a ', recipient, '.');
      heading.after(description);
      const instruction = document.createElement('p');
      instruction.className = 'v3514-proposal-instruction';
      instruction.textContent = 'Conferma le verifiche richieste prima di proseguire.';
      checks.before(instruction);
      const footer = document.createElement('div');
      footer.className = 'v3514-proposal-footer';
      submit.before(footer);
      footer.append(submit);
      entry.footer = footer;
      entry.description = description;
      entry.sync = () => {
        const required = [...form.querySelectorAll('input[type="checkbox"][required]')];
        submit.disabled = required.some(input => !input.checked);
      };
      checks.addEventListener('change', entry.sync);
      // Mantiene la validazione nativa e il form POST originale, inclusi CSRF e campi nascosti.
      entry.sync();
    });
    function onOpen() {
      if (!dialog.open) return;
      const active = entries.find(e => !e.panel.hidden);
      if (!active) return;
      active.footer.prepend(cancel);
      dialog.setAttribute('aria-labelledby', active.heading.id);
      dialog.setAttribute('aria-describedby', active.description.id);
      active.sync();
      active.heading.focus({preventScroll:true});
    }
    new MutationObserver(onOpen).observe(dialog, {attributes:true, attributeFilter:['open']});
    onOpen();
  }
  function scan() {
    document.querySelectorAll('.v3510-detail dialog.v3510-confirm-dialog').forEach(enhance);
  }
  if (document.readyState === 'complete') scan();
  else window.addEventListener('load', scan, {once:true});
  // Supporta anche la creazione tardiva della conferma, senza toccare altri dialog.
  document.addEventListener('click', event => {
    if (event.target instanceof Element && event.target.closest('[data-candidate-choose]')) scan();
  });
})();
