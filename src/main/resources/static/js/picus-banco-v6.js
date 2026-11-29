/* GET-only progressive enhancement. All mutations remain existing Spring POST forms. */
'use strict';
function g3PolishWorkflow(scope){
 scope.querySelectorAll('.g3-event-meta time[datetime]').forEach(time=>{const date=new Date(time.dateTime);if(!Number.isNaN(date.getTime()))time.textContent=new Intl.DateTimeFormat('it-IT',{dateStyle:'short',timeStyle:'short',timeZone:'Europe/Rome'}).format(date);});
 scope.querySelectorAll('form.g3-final-decision').forEach(form=>{const reason=form.querySelector('select[name=reason]'),confirm=form.querySelector('input[name=confirmed]'),button=form.querySelector('button[type=submit]');if(!reason||!confirm||!button)return;const sync=()=>{button.disabled=!reason.value||!confirm.checked;};form.addEventListener('change',sync);sync();});
}
window.addEventListener('load',()=>{
 g3PolishWorkflow(document);
 const period=document.getElementById('g3-appointment-period'),status=document.getElementById('g3-appointment-status');
 if(period&&status){const rows=[...document.querySelectorAll('[data-appointment-status]')];const update=()=>{let n=0;rows.forEach(row=>{const s=row.dataset.appointmentStatus;const historical=['PERFORMED','CANCELLED','SUPERSEDED'].includes(s);row.hidden=!(status.value==='all'||status.value===s)||!(period.value==='all'||(period.value==='history')===historical);if(!row.hidden)n++;});document.getElementById('g3-appointment-empty').hidden=n!==0;};period.addEventListener('change',update);status.addEventListener('change',update);update();}
 const modal=document.getElementById('g3-request-modal');if(!modal?.showModal)return;
 const body=document.getElementById('g3-request-modal-body'), action=document.getElementById('g3-request-modal-action'), page=document.getElementById('g3-request-modal-page');let abort=null, trigger=null;
 modal.addEventListener('close',()=>{abort?.abort();abort=null;body.replaceChildren();action.replaceChildren();trigger?.focus({preventScroll:true});});
 document.querySelectorAll('a[data-workflow-url]').forEach(link=>{link.setAttribute('aria-haspopup','dialog');link.addEventListener('click',async e=>{
  if(e.ctrlKey||e.metaKey||e.shiftKey||e.altKey||e.button!==0)return;
  const url=new URL(link.dataset.workflowUrl,location.href);if(url.origin!==location.origin)return;
  e.preventDefault();if(modal.open)return;trigger=link;page.href=link.href;page.hidden=true;document.getElementById('g3-request-modal-title').textContent=link.dataset.requestTitle;document.getElementById('g3-request-modal-subtitle').textContent=link.dataset.requestSubtitle;
  body.textContent='Caricamento della richiesta…';action.replaceChildren();modal.showModal();const controller=new AbortController();abort=controller;
  try{const response=await fetch(url,{credentials:'same-origin',signal:controller.signal,headers:{Accept:'text/html'},cache:'no-store'});if(!response.ok||response.redirected)throw new Error('Dettaglio non disponibile');const doc=new DOMParser().parseFromString(await response.text(),'text/html');const content=doc.getElementById('g3-workflow-content');if(!content)throw new Error('Dettaglio non disponibile');if(controller.signal.aborted||!modal.open)return;
   // Only the trusted same-origin server fragment. Never execute scripts from fetched documents.
   content.querySelectorAll('script,iframe,object,embed').forEach(el=>el.remove());body.replaceChildren(document.importNode(content,true));g3InitModes(body);g3PolishWorkflow(body);
   const start=link.closest('tr,article')?.querySelector('form.js-confirm-start');if(start){const form=start.cloneNode(true);form.className='g3-form';form.hidden=false;const button=form.querySelector('button');button.className='primary-button';action.append(form);}
  }catch(err){if(!controller.signal.aborted){page.hidden=false;body.textContent='Non è stato possibile caricare il dettaglio. Usa Apri pagina per continuare.';}}
 });});
});
