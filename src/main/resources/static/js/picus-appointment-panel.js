/* Shared appointment inspector. Nonmodal split on desktop, native modal on smaller screens. */
(() => {
  'use strict';
  window.PicusAppointmentPanel=(root,dialog,{onClose=()=>{}}={})=>{
    const body=dialog.querySelector('[data-drawer-body]'),actions=dialog.querySelector('[data-drawer-actions]'),title=dialog.querySelector('h2');
    const workspace=document.createElement('div'),left=document.createElement('div');workspace.className='v3520b-workspace';left.className='v3520b-list';
    const panels=[...root.querySelectorAll(':scope > [data-list-panel],:scope > [data-v352-calendar],:scope > [data-calendar-note]')];
    panels[0].before(workspace);workspace.append(left,dialog);panels.forEach(p=>left.append(p));
    const desktop=matchMedia('(min-width:1180px)');let trigger=null,selected=null;
    const status=document.createElement('p');status.className='v3520c-status';status.hidden=true;title.after(status);
    function setStatus(label,tone='neutral',role=''){status.textContent=[label,role].filter(Boolean).join(' · ');status.dataset.tone=tone;status.hidden=!label;}
    function actionDialog(details){
      const summary=details.querySelector(':scope > summary'),form=details.querySelector('form');if(!summary||!form)return;
      const label=summary.textContent.trim(),button=document.createElement('button');button.type='button';button.className='secondary-button v3520c-action-trigger';button.textContent=label;button.setAttribute('aria-haspopup','dialog');
      if(form.querySelector('.g3-destructive-button')||/^(Annulla|Respingi)/i.test(label))button.classList.add('v3520c-danger');
      const modal=document.createElement('dialog');modal.className='v3520c-action-modal';modal.setAttribute('aria-label',label);
      const heading=document.createElement('h3');heading.textContent=label;modal.append(heading);
      [...details.children].filter(n=>n!==summary).forEach(n=>modal.append(n));
      const submit=form.querySelector('button[type=submit],button:not([type])');
      const cancel=document.createElement('button');cancel.type='button';cancel.className='secondary-button';cancel.textContent='Annulla';
      const bar=document.createElement('div');bar.className='v3520c-modal-actions';form.append(bar);bar.append(cancel);if(submit)bar.append(submit);
      details.replaceWith(button,modal);
      button.addEventListener('click',()=>{if(!modal.open)modal.showModal();});cancel.addEventListener('click',()=>modal.close());
      modal.addEventListener('click',e=>{if(e.target!==modal)return;const r=modal.getBoundingClientRect();if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)modal.close();});
      modal.addEventListener('close',()=>{if(button.isConnected&&dialog.open)button.focus({preventScroll:true});});
    }
    function prepareActions(){actions.querySelectorAll('details').forEach(actionDialog);actions.querySelectorAll('a[href*="/requests/"]').forEach(a=>{if(/^(Vai alla richiesta|Apri richiesta)$/.test(a.textContent.trim())){a.classList.remove('secondary-button');a.classList.add('v3520c-request-link');}});}
    function fit(){if(desktop.matches&&dialog.open)workspace.style.setProperty('--v3520b-panel-height',Math.max(180,window.innerHeight-Math.max(76,workspace.getBoundingClientRect().top)-16)+'px');}
    window.addEventListener('resize',fit,{passive:true});
    let fitFrame=0;window.addEventListener('scroll',()=>{if(dialog.open&&!fitFrame)fitFrame=requestAnimationFrame(()=>{fitFrame=0;fit();});},{passive:true,capture:true});
    function open(from,row){
      trigger=from||row?.querySelector('a');selected?.removeAttribute('data-selected-appointment');selected?.querySelector('[data-v3515-detail]')?.removeAttribute('aria-current');selected=row;selected?.setAttribute('data-selected-appointment','');selected?.querySelector('[data-v3515-detail]')?.setAttribute('aria-current','true');
      workspace.dataset.panelOpen='true';
      if(!dialog.open){desktop.matches?dialog.show():dialog.showModal();}
      if(!desktop.matches||!from||from.matches(':focus-visible'))title.focus({preventScroll:true});
      if (desktop.matches && workspace.getBoundingClientRect().top > 120) {
        workspace.scrollIntoView({block:'start',behavior:'instant'});
      }
      fit();body.scrollTop=0;actions.scrollTop=0;
    }
    function close(){if(dialog.open){dialog.querySelectorAll('dialog[open]').forEach(d=>d.close());dialog.close();}}
    dialog.querySelector('[data-drawer-close]').addEventListener('click',close);
    dialog.addEventListener('cancel',e=>{if(e.target!==dialog)return;e.preventDefault();close();});
    dialog.addEventListener('close',()=>{
      if(dialog.open)return;
      onClose();workspace.removeAttribute('data-panel-open');selected?.removeAttribute('data-selected-appointment');selected?.querySelector('[data-v3515-detail]')?.removeAttribute('aria-current');
      body.replaceChildren();body.removeAttribute('aria-busy');actions.replaceChildren();actions.hidden=true;setStatus('');
      const url=new URL(location.href);url.searchParams.delete('appointment');url.searchParams.delete('appointmentRole');if(url.searchParams.has('appointmentId'))url.searchParams.set('appointmentClosed','1');if(url.hash.startsWith('#appointment-'))url.hash='';history.replaceState(null,'',url);
      const candidates=[trigger,selected?.querySelector('a'),root.querySelector('[data-view][aria-pressed=true]')];candidates.find(n=>n?.isConnected&&n.getClientRects().length)?.focus({preventScroll:true});trigger=null;selected=null;
    });
    document.addEventListener('keydown',e=>{if(e.key==='Escape'&&dialog.open&&desktop.matches&&!e.defaultPrevented&&!document.querySelector('dialog:modal')){e.preventDefault();close();}});
    // Do not close on a different row or calendar appointment; that click replaces the contents.
    document.addEventListener('click',e=>{if(!dialog.open||dialog.contains(e.target))return;if(e.target.closest('[data-open-appointment],[data-banco-appointment],tr[data-appointment-key],tr[data-appointment-id],dialog'))return;close();});
    dialog.addEventListener('click',e=>{if(e.target!==dialog||desktop.matches)return;const r=dialog.getBoundingClientRect();if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)close();});
    desktop.addEventListener('change',()=>{if(!dialog.open)return;dialog.close();desktop.matches?dialog.show():dialog.showModal();fit();});
    function copy(target,value){const b=document.createElement('button');b.type='button';b.className='secondary-button v3520b-copy';b.setAttribute('aria-label','Copia codice richiesta');b.innerHTML='<svg aria-hidden="true" viewBox="0 0 24 24"><rect x="8" y="8" width="13" height="13" rx="2"/><path d="M16 8V5a2 2 0 0 0-2-2H5a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h3"/></svg>';const feedback=document.createElement('span');feedback.className='v3515-muted';feedback.setAttribute('role','status');b.addEventListener('click',async()=>{try{await navigator.clipboard.writeText(value);feedback.textContent='Copiato';}catch(_){feedback.textContent='Copia non disponibile';}});target.append(document.createTextNode(' '),b,feedback);}
    return {open,close,body,actions,title,copy,setStatus,prepareActions};
  };
})();
