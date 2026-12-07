/* Presentation only: real Spring forms, ownership checks and CSRF stay server-side. */
(()=>{'use strict';
 const labels={REQUEST_SUBMITTED:'Richiesta inviata al Banco',PROCESSING_STARTED:'Elaborazione avviata',APPOINTMENT_PUBLISHED:'Appuntamento pubblicato',APPOINTMENT_SUPERSEDED:'Appuntamento riprogrammato',APPOINTMENT_CANCELLED:'Appuntamento annullato',APPOINTMENT_PERFORMED:'Prestazione verificata',REQUEST_COMPLETED:'Richiesta completata',REQUEST_CANCELLED:'Richiesta annullata',REQUEST_REJECTED:'Richiesta rifiutata',APPOINTMENT_CHANGE_REPORTED:'Segnalazione inviata',APPOINTMENT_CHANGE_RESOLVED:'Segnalazione risolta',APPOINTMENT_CHANGE_DISMISSED:'Segnalazione respinta',PENDING_APPROVAL:'In attesa di approvazione',APPROVED:'Approvata',REJECTED:'Rifiutata',SUSPENDED:'Sospesa',PENDING:'In attesa di risposta',ACCEPTED:'Accettata',DECLINED:'Rifiutata',WITHDRAWN:'Ritirata',CLOSED:'Chiusa',PENDING_CONFIRMATION:'Da confermare',CONFIRMED:'Confermato',PUBLISHED:'Pubblicato',PERFORMED:'Prestazione verificata',CANCELLED:'Annullato',SUPERSEDED:'Riprogrammato',RESCHEDULE:'Riprogrammazione',CANCEL:'Annullamento',PROVIDER_UNAVAILABLE:'Indisponibilità erogatore',OPEN:'Aperta',RESOLVED:'Risolta',DISMISSED:'Respinta'};
 
 function enhanceSignals(scope){
  scope.querySelectorAll('details.g3-opt-signal:not([data-opt-signal-ready])').forEach(panel=>{
   const summary=panel.querySelector('summary'),form=panel.querySelector('form'),article=panel.closest('article');
   if(!summary||!form||!article)return;
   const actions=panel.closest('.g3-opt-appointment-actions');
   const button=document.createElement('button');button.type='button';button.className='secondary-button g3-opt-signal-toggle';button.textContent='Segnala modifica';button.setAttribute('aria-expanded','false');
   let i=0;while(document.getElementById('opt-signal-panel-'+i))i++;
   panel.id='opt-signal-panel-'+i;button.setAttribute('aria-controls',panel.id);
   if(actions){actions.insertBefore(button,panel);actions.after(panel);}else{panel.before(button);}
   panel.dataset.optSignalReady='';panel.open=false;panel.hidden=true;
   const close=document.createElement('button');close.type='button';close.className='secondary-button g3-opt-signal-close';close.textContent='Chiudi';
   const footer=document.createElement('div');footer.className='g3-opt-signal-footer';const submit=form.querySelector('button:not([type]),button[type=submit]');
   if(submit){form.append(footer);footer.append(close,submit);}
   const toggle=open=>{panel.open=open;panel.hidden=!open;button.setAttribute('aria-expanded',String(open));if(!open)button.focus({preventScroll:true});};
   button.addEventListener('click',()=>{const open=!panel.open;if(open){const area=article.closest('.g3-opt-agenda-v2,.g3-opt-detail-appointments');area?.querySelectorAll('details[data-opt-signal-ready][open]').forEach(other=>{if(other!==panel){other.open=false;other.hidden=true;area.querySelector('[aria-controls="'+other.id+'"]')?.setAttribute('aria-expanded','false');}});}toggle(open);});
   close.addEventListener('click',()=>toggle(false));
  });
 }
 function setupAgenda(period,status,role){
  const agenda=document.querySelector('.g3-opt-agenda-v2');if(!agenda)return false;
  const originals=[...agenda.querySelectorAll('[data-opt-appointment-group]')];if(!originals.length)return false;
  const historyStates=['PERFORMED','CANCELLED','SUPERSEDED'];
  const groupDefs=[['confirm','Da confermare'],['active','Appuntamenti programmati'],['history','Storico']];
  const groups=new Map(groupDefs.map(([key,label])=>{const section=document.createElement('section');section.className='dashboard-panel g3-opt-phase';const heading=document.createElement('h2');heading.textContent=label;const count=document.createElement('span');count.className='g3-opt-phase-count';heading.append(count);section.append(heading);return [key,{section,count}];}));
  const container=document.createElement('div');container.className='g3-opt-phases';originals[0].before(container);groups.forEach(g=>container.append(g.section));
  const rows=[];originals.forEach(original=>{const kind=original.dataset.optAppointmentGroup;original.querySelectorAll('[data-opt-appointment]').forEach(row=>{
   const s=row.dataset.optAppointment;const phase=s==='PENDING_CONFIRMATION'?'confirm':historyStates.includes(s)?'history':'active';
   const label=document.createElement('span');label.className='g3-opt-role-label';label.textContent=kind==='requested'?'Richiesto dalla nostra OPT':'Assegnato alla nostra OPT';row.querySelector('.g3-item-heading')?.after(label);
   if(s==='CONFIRMED'){const badge=row.querySelector('[data-opt-label]');if(badge)badge.textContent='In attesa di pubblicazione';}
   groups.get(phase).section.append(row);rows.push({row,kind,s,phase});
  });original.remove();});
  const empty=document.createElement('p');empty.className='dashboard-panel g3-muted g3-opt-agenda-empty';empty.setAttribute('role','status');empty.textContent='Nessun appuntamento per i filtri selezionati.';container.append(empty);
  const update=()=>{const counts={confirm:0,active:0,history:0};rows.forEach(({row,kind,s,phase})=>{row.hidden=!(role.value==='all'||role.value===kind)||!(status.value==='all'||status.value===s)||!(period.value==='all'||(period.value==='history')===(phase==='history'));if(!row.hidden)counts[phase]++;});groups.forEach((g,key)=>{g.section.hidden=counts[key]===0;g.count.textContent=String(counts[key]);});empty.hidden=Object.values(counts).some(n=>n>0);};
  [period,status,role].forEach(el=>el.addEventListener('change',update));update();return true;
 }


 // Progressive enhancement: same form, action, field names and server validation.
 function setupRequestReview(form){
  if(form.dataset.requestReviewReady)return;
  const fields=form.querySelector('.g3-opt-fields'),actions=form.querySelector('.g3-opt-form-actions'),select=form.querySelector('select[name="misuraRichiesta"]'),submit=form.querySelector('[data-opt-submit]');
  const org=form.querySelector('#request-org'),town=form.querySelector('#request-comune');
  if(!fields||!actions||!select||!submit||!org||!town)return;
  const node=(tag,cls,txt)=>{const el=document.createElement(tag);if(cls)el.className=cls;if(txt)el.textContent=txt;return el;};
  const steps=node('ol','g3-request-review-steps');steps.setAttribute('aria-label','Passaggi della richiesta');
  const stepLabels=['Scegli misura','Riepilogo'];
  const stepNodes=stepLabels.map((label,i)=>{const li=node('li','',null);li.append(node('span','g3-review-number',String(i+1)),node('span','',label));steps.append(li);return li;});
  const review=node('section','g3-request-review-summary');review.hidden=true;
  const heading=node('h3','','Controlla la richiesta');heading.tabIndex=-1;review.append(heading);
  const summary=node('dl','g3-review-values');
  const values=['Organizzazione','Comune','Misura richiesta'].map(label=>{const row=node('div','');const value=node('dd','');row.append(node('dt','',label),value);summary.append(row);return value;});
  review.append(summary,node('p','g3-muted','La richiesta sarà inviata al Banco Alimentare.'));
  const back=node('button','secondary-button g3-review-back','Indietro');back.type='button';back.hidden=true;
  const next=node('button','primary-button g3-review-next','Continua');next.type='button';
  form.classList.add('g3-request-review');fields.before(steps);actions.before(review);actions.insertBefore(back,submit);actions.insertBefore(next,submit);
  form.dataset.requestReviewReady='true';
  let current=0;
  const valid=()=>!!select.value && select.validity.valid && !select.selectedOptions[0]?.disabled;
  const sync=()=>{next.disabled=!valid();values[0].textContent=org.value;values[1].textContent=town.value;values[2].textContent=select.selectedOptions[0]?.textContent.trim()||'';};
  const focusSelect=()=>{const trigger=fields.querySelector('.g3-select-trigger');(trigger||select).focus({preventScroll:true});};
  const show=(step,focus=true)=>{current=step;fields.hidden=step===1;review.hidden=step===0;next.hidden=step===1;back.hidden=step===0;submit.hidden=step===0;
   stepNodes.forEach((el,i)=>{if(i===step)el.setAttribute('aria-current','step');else el.removeAttribute('aria-current');el.classList.toggle('is-done',i<step);});sync();
   if(focus){if(step===1)heading.focus();else focusSelect();}
  };
  select.addEventListener('change',sync);select.addEventListener('invalid',()=>{if(current===1)show(0,false);},true);
  next.addEventListener('click',()=>{if(valid())show(1);else select.reportValidity();});
  back.addEventListener('click',()=>show(0));
  form.addEventListener('submit',e=>{if(current===0){e.preventDefault();if(valid())show(1);else select.reportValidity();}else if(!valid()){e.preventDefault();show(0);select.reportValidity();}});
  show(0,false);
 }
 function polish(scope){enhanceSignals(scope);scope.querySelectorAll('[data-opt-label]').forEach(n=>{const key=n.textContent.trim();if(labels[key])n.textContent=labels[key];});scope.querySelectorAll('time[datetime]').forEach(n=>{const d=new Date(n.dateTime);if(!isNaN(d.getTime()))n.textContent=new Intl.DateTimeFormat('it-IT',{day:'2-digit',month:'2-digit',year:'numeric',hour:'2-digit',minute:'2-digit',hourCycle:'h23',timeZone:'Europe/Rome'}).format(d);});scope.querySelectorAll('.g3-opt-new-form').forEach(form=>{const select=form.querySelector('select[name=misuraRichiesta]'),submit=form.querySelector('[data-opt-submit]');if(!select||!submit)return;const sync=()=>{submit.disabled=!select.value;};select.addEventListener('change',sync);sync();setupRequestReview(form);});}
 document.addEventListener('DOMContentLoaded',()=>{polish(document);const tabs=[...document.querySelectorAll('[data-opt-tab]')];if(tabs.length){const select=key=>{tabs.forEach(t=>t.setAttribute('aria-pressed',String(t.dataset.optTab===key)));document.querySelectorAll('[data-opt-panel]').forEach(p=>p.hidden=p.dataset.optPanel!==key);};tabs.forEach(t=>t.addEventListener('click',()=>select(t.dataset.optTab)));select(new URLSearchParams(location.search).get('tab')==='offers'||document.querySelector('.dashboard-notice[role=status],.dashboard-notice[role=alert]')?'offers':'catalog');}
 const period=document.getElementById('g3-opt-period'),status=document.getElementById('g3-opt-appointment-status'),role=document.getElementById('g3-opt-role');
 if(period&&status&&role&&!setupAgenda(period,status,role)){const update=()=>document.querySelectorAll('[data-opt-appointment-group]').forEach(g=>{g.hidden=!!role&&role.value!=='all'&&role.value!==g.dataset.optAppointmentGroup;let count=0;g.querySelectorAll('[data-opt-appointment]').forEach(a=>{const s=a.dataset.optAppointment,history=['PERFORMED','CANCELLED','SUPERSEDED'].includes(s);a.hidden=!(status.value==='all'||s===status.value)||!(period.value==='all'||(period.value==='history')===history);if(!a.hidden)count++;});const empty=g.querySelector('[data-opt-empty]');if(empty)empty.hidden=count!==0;});[period,status,role].filter(Boolean).forEach(el=>el.addEventListener('change',update));update();}
 const modal=document.getElementById('g3-opt-modal');if(!modal?.showModal)return;const body=document.getElementById('g3-opt-modal-body'),footer=document.getElementById('g3-opt-modal-footer'),fallback=document.getElementById('g3-opt-modal-fallback'),title=document.getElementById('g3-opt-modal-title'),subtitle=document.getElementById('g3-opt-modal-subtitle');let abort,trigger,loading=false;
 modal.addEventListener('close',()=>{abort?.abort();body.replaceChildren();trigger?.focus({preventScroll:true});});modal.addEventListener('click',e=>{if(e.target.closest('[data-opt-cancel]')){e.preventDefault();window.PicusMotion?.closeDialog(modal);}});
 document.querySelectorAll('a[data-opt-popup]').forEach(a=>{a.setAttribute('aria-haspopup','dialog');a.addEventListener('click',async e=>{if(e.ctrlKey||e.metaKey||e.altKey||e.shiftKey||e.button!==0)return;const url=new URL(a.href,location.href);if(url.origin!==location.origin)return;e.preventDefault();if(modal.open||loading)return;trigger=a;modal.dataset.kind=a.dataset.optPopup;title.textContent=modal.dataset.kind==='new'?'Nuova richiesta':'Richiesta';subtitle.textContent='';body.textContent='Caricamento…';footer.hidden=false;fallback.hidden=true;fallback.href=a.href;const mobile=modal.dataset.kind!=='new'&&matchMedia('(max-width:767px)').matches;
 const controller=new AbortController();abort=controller;loading=true;let timedOut=false;
 if(mobile){a.setAttribute('aria-busy','true');a.setAttribute('data-g3-request-loading','');}else modal.showModal();
 const timeout=mobile?setTimeout(()=>{timedOut=true;controller.abort();},10000):null;
 try{const response=await fetch(url,{credentials:'same-origin',cache:'no-store',signal:controller.signal,headers:{Accept:'text/html'}});if(!response.ok||response.redirected)throw Error('Non disponibile');const doc=new DOMParser().parseFromString(await response.text(),'text/html');const content=doc.getElementById(modal.dataset.kind==='new'?'g3-opt-new-content':'g3-opt-detail-content');if(!content)throw Error('Non disponibile');if(controller.signal.aborted||(!mobile&&!modal.open))return;content.querySelectorAll('script,iframe,object,embed').forEach(el=>el.remove());title.textContent=content.dataset.modalTitle||title.textContent;subtitle.textContent=content.dataset.modalSubtitle||'';const payload=modal.dataset.kind==='new'?content.querySelector('form'):content;if(!payload)throw Error('Form non disponibile');body.replaceChildren(document.importNode(payload,true));footer.hidden=modal.dataset.kind==='new';polish(body);if(mobile){title.tabIndex=-1;modal.showModal();title.focus({preventScroll:true});}if(modal.dataset.kind==='new')requestAnimationFrame(()=>(body.querySelector('.g3-select-trigger')||body.querySelector('select[name=misuraRichiesta]'))?.focus({preventScroll:true}));}catch(err){if(!controller.signal.aborted||timedOut){body.textContent='Impossibile caricare il contenuto. Apri la pagina per continuare.';fallback.hidden=false;footer.hidden=false;if(mobile&&!modal.open)modal.showModal();}}
 finally{clearTimeout(timeout);loading=false;a.removeAttribute('aria-busy');a.removeAttribute('data-g3-request-loading');}});});
 });
})();