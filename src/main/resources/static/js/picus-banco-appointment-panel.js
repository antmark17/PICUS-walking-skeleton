/* Read only the already authorized workflow. Never reconstruct permissions or form fields. */
(() => {
  'use strict';
  function init(){
    const root=document.querySelector('[data-v3515-appointments]'),dialog=root?.querySelector('[data-appointment-drawer]');if(!dialog||!window.PicusAppointmentPanel)return;
    const rows=[...root.querySelectorAll('tr[data-appointment-id]')],map=new Map(rows.map(r=>[r.dataset.appointmentId,r]));let pending=null;
    const panel=window.PicusAppointmentPanel(root,dialog,{onClose:()=>{pending?.abort();pending=null;}});
    const el=(tag,cls,text)=>{const n=document.createElement(tag);if(cls)n.className=cls;if(text!==undefined)n.textContent=text;return n;};
    panel.actions.classList.add('v363-banco-actions');
    // Organize the actual server-authorized controls, without duplicating any form.
    function organizeActions(){
      const footer=panel.actions;
      const secondary=[...footer.children].filter(n=>n.matches('button.v3520c-action-trigger,a.secondary-button'));
      if(!secondary.length)return;
      const disclosure=el('details','v363-more-actions');
      const summary=el('summary','','Altre azioni');
      const items=el('div','v363-more-items');
      disclosure.append(summary,items);
      const request=footer.querySelector(':scope > .v3520c-request-link');
      footer.insertBefore(disclosure,request||null);
      secondary.forEach(n=>items.append(n));
      // Native confirmation dialogs stay outside the disclosure, inside the inspector.
    }

    const validId=s=>/^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i.test(s||'');
    function fullLink(url,label){const a=el('a','secondary-button',label);a.href=url.href;return a;}
    function address(row){const u=new URL(location.href);u.searchParams.set('appointment',row.dataset.appointmentId);return u;}
    rows.forEach(r=>{const a=r.querySelector('[data-v3515-detail]');if(a){a.dataset.bancoAppointment=r.dataset.appointmentId;a.setAttribute('aria-haspopup','dialog');}});
    async function open(row,from){
      if(!row||!validId(row.dataset.appointmentId)||!validId(row.dataset.requestId))return;
      const original=row.querySelector('[data-v3515-detail]'),url=new URL(original.href,location.href);const expected='/banco/requests/'+row.dataset.requestId+'/workflow';
      if(url.origin!==location.origin||url.pathname!==expected)return;
      pending?.abort();const controller=new AbortController();pending=controller;
      panel.title.textContent=original.textContent.trim();panel.setStatus('');panel.body.replaceChildren(el('p','v3515-muted','Caricamento dei dettagli…'));panel.body.setAttribute('aria-busy','true');panel.actions.replaceChildren(fullLink(url,'Apri richiesta'));panel.actions.hidden=false;
      history.replaceState(null,'',address(row));panel.open(from,row);
      const timer=setTimeout(()=>controller.abort(),10000);
      try{
        const response=await fetch(url,{credentials:'same-origin',cache:'no-store',signal:controller.signal,headers:{Accept:'text/html'}});
        if(!response.ok||response.redirected)throw Error('Dettaglio non disponibile');
        const template=document.createElement('template');template.innerHTML=await response.text();const doc=template.content;
        const card=[...doc.querySelectorAll('.g3-appointment-history > article[data-panel-appointment-id]')].find(a=>a.dataset.panelAppointmentId===row.dataset.appointmentId);
        if(!card)throw Error('Appuntamento non disponibile');
        if(pending!==controller||!dialog.open)return;
        const situation=el('div','v3520-situation');const state=row.dataset.appointmentStatus;situation.dataset.tone=state==='CANCELLED'?'negative':state==='CONFIRMED'?'action':state==='PERFORMED'?'positive':'neutral';situation.append(el('strong','',card.querySelector('.g3-banco-appointment-status')?.textContent.trim()||'Stato non disponibile'));
        if(state==='PERFORMED')situation.firstChild.textContent='Prestazione verificata';
        const facts=el('dl','v3520-facts');function field(label,value){if(!value)return;const wrap=el('div'),dd=el('dd','',value);wrap.append(el('dt','',label),dd);facts.append(wrap);return dd;}
        field('Data e ora',card.querySelector('.g3-appointment-identity h3')?.textContent.trim());field('Erogatore',card.querySelector('.g3-appointment-identity p')?.textContent.trim());
        let modeField=null;
        for(const entry of card.querySelectorAll(':scope > .dashboard-profile > div')){
          const label=entry.querySelector('dt')?.textContent.trim(),value=entry.querySelector('dd')?.textContent.trim();if(!label||!value)continue;
          if(label==='Modalità'){modeField=field(label,value);continue;}
          if(label==='Luogo e referente'&&(card.dataset.panelVenue||card.dataset.panelContact||card.dataset.panelPhone)){
            field('Luogo',[card.dataset.panelTown,card.dataset.panelVenue].filter(Boolean).join(' · '));
            const phone=card.dataset.panelPhone,dd=field('Referente',card.dataset.panelContact||phone||'');
            const place = el('div', 'appt-place');
            place.dataset.apptPlace = '';
            place.dataset.townCode = card.dataset.panelTownCode || '';
            place.dataset.label = [card.dataset.panelVenue, card.dataset.panelTown].filter(Boolean).join(', ');
            for (const [key, value] of [['lat', card.dataset.panelLat], ['lon', card.dataset.panelLon], ['approx', card.dataset.panelApprox]]) {
              if (value) place.dataset[key] = value;
            }
            facts.append(place);
            if(phone&&dd){const clean=phone.replace(/[\s().-]/g,'');const a=el('a','',phone);if(/^\+?\d{3,20}$/.test(clean))a.href='tel:'+clean;if(!card.dataset.panelContact)dd.replaceChildren(a);else dd.append(document.createTextNode(' · '),a);}continue;
          }
          if(label==='Link video'){try{const u=new URL(value);if(['http:','https:'].includes(u.protocol)){const a=el('a','','Apri videochiamata');a.href=u.href;a.target='_blank';a.rel='noopener noreferrer';if(modeField)modeField.append(document.createTextNode(' · '),a);else field(label,'Videochiamata').replaceChildren(a);continue;}}catch(_){}}
          field(label,value);
        }
        const ref=row.dataset.requestId,dd=field('Codice richiesta',ref.slice(0,8)+'…'+ref.slice(-4));dd.title=ref;panel.copy(dd,ref);
        panel.setStatus(situation.textContent,situation.dataset.tone);panel.body.replaceChildren(facts);panel.actions.replaceChildren();
        // Import only the actual server-rendered, simple forms. Complex editors remain on the workflow page.
        const simple=new Set(['publish','complete','signal','cancel-appointment','dismiss']);
        const labels={publish:'Pubblica appuntamento',complete:'Conferma prestazione',signal:'Segnala variazione','cancel-appointment':'Annulla appuntamento',dismiss:'Respingi segnalazione'};
        const forms=[...card.querySelectorAll('form')];let edit=false,revise=false;
        for(const form of forms){const action=new URL(form.getAttribute('action')||'',url);const op=action.pathname.split('/').pop();if(action.origin!==location.origin||action.pathname!==expected+'/'+op||form.method.toLowerCase()!=='post')continue;
          if(op==='edit-appointment'){edit=true;continue;}if(op==='revise-change'){revise=true;continue;}if(!simple.has(op)||form.querySelector('input[name=appointmentId]')?.value!==row.dataset.appointmentId)continue;
          const clone=document.importNode(form,true);clone.action=action.href;clone.querySelectorAll('script,iframe,object,embed').forEach(n=>n.remove());clone.querySelectorAll('select').forEach(s=>s.setAttribute('data-native-select',''));
          const submit=clone.querySelector('button[type=submit]');if(submit&&['publish','complete'].includes(op))submit.textContent=labels[op];
          if(['publish','complete'].includes(op)){clone.classList.add('v363-primary-action');panel.actions.append(clone);}else{const d=el('details','v3520b-action');d.append(el('summary','',labels[op]),clone);panel.actions.append(d);}
        }
        for(const c of card.querySelectorAll(':scope > section.g3-item')){const t=c.querySelector('p')?.textContent.trim();if(t)panel.body.append(el('h3','','Segnalazione'),el('p','v3515-muted',t));}
        const target=new URL(url);target.searchParams.set('focusAppointment',row.dataset.appointmentId);if(edit)panel.actions.append(fullLink(target,'Modifica appuntamento nella richiesta'));if(revise)panel.actions.append(fullLink(target,'Riprogramma nella richiesta'));if(['CONFIRMED','PUBLISHED'].includes(row.dataset.appointmentStatus)){const ics=el('a','secondary-button appt-ics','Aggiungi al calendario');ics.href='/banco/appointments/'+row.dataset.appointmentId+'/calendar.ics';ics.download='';panel.actions.append(ics);}panel.actions.append(fullLink(target,'Vai alla richiesta'));panel.prepareActions();organizeActions();panel.actions.hidden=false;
      }catch(_){if(pending===controller&&dialog.open)panel.body.replaceChildren(el('p','','Impossibile caricare il dettaglio. Apri la richiesta per continuare.'));}
      finally{clearTimeout(timer);if(pending===controller)panel.body.removeAttribute('aria-busy');}
    }
    root.addEventListener('click',e=>{const a=e.target.closest('a[data-banco-appointment]');if(!a||e.defaultPrevented||e.button!==0||e.ctrlKey||e.metaKey||e.shiftKey||e.altKey)return;const row=map.get(a.dataset.bancoAppointment);if(!row||!validId(row.dataset.appointmentId)||!validId(row.dataset.requestId))return;e.preventDefault();open(row,a);});
    const id=new URLSearchParams(location.search).get('appointment');if(map.has(id))open(map.get(id),map.get(id).querySelector('a'));
  }
  if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',init,{once:true});else init();
})();
