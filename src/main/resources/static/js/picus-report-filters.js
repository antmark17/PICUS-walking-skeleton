(() => {
  'use strict';
  const labels = {BOZZA:'Bozza',INVIATA:'Inviata',IN_VERIFICA:'In verifica',DA_CORREGGERE:'Da correggere',VERIFICATA:'Verificata',PENDING:'In attesa',ACCEPTED:'Accettata',DECLINED:'Rifiutata',WITHDRAWN:'Ritirata',CLOSED:'Chiusa',PENDING_CONFIRMATION:'Da confermare',CONFIRMED:'Da pubblicare',PUBLISHED:'Pubblicato',PERFORMED:'Prestazione verificata',CANCELLED:'Annullato',SUPERSEDED:'Sostituito da nuova data',PROVIDER_UNAVAILABLE:'Erogatore indisponibile',SCHEDULE_NOT_COMPATIBLE:'Orari incompatibili',CANNOT_TAKE_ASSIGNMENT:'Impossibile assumere l’incarico'};
  document.addEventListener('DOMContentLoaded', () => {
    document.querySelectorAll('.g3-operator-page [data-opt-label], [data-g3-label]').forEach(node => { const key=node.textContent.trim(); if(labels[key]) node.textContent=labels[key]; });
    document.querySelectorAll('time[data-g3-date]').forEach(node=>{const d=new Date(node.dateTime);if(!isNaN(d.getTime()))node.textContent=new Intl.DateTimeFormat('it-IT',{day:'2-digit',month:'2-digit',year:'numeric',hour:'2-digit',minute:'2-digit',hourCycle:'h23',timeZone:'Europe/Rome'}).format(d);});
    document.querySelectorAll('[data-decline-submit]').forEach(button=>{const select=button.form?.querySelector('[data-decline-reason]');if(!select)return;const sync=()=>button.disabled=!select.value;select.addEventListener('change',sync);sync();});
    // GET filters only: preserve the manual submit when JavaScript is unavailable.
    document.querySelectorAll('form[data-auto-filter][method="get"]').forEach(form=>{
      const button=form.querySelector('[data-filter-submit]'); if(!button || !form.requestSubmit) return;
      let timer, submitting=false;
      const submit=()=>{clearTimeout(timer);if(!submitting && form.checkValidity()) form.requestSubmit();};
      form.addEventListener('submit',()=>{clearTimeout(timer);submitting=true;});
      window.addEventListener('pageshow',()=>{submitting=false;});
      form.addEventListener('change',e=>{if(e.target.matches('select')) submit(); else if(e.target.matches('input[type="number"]')) {clearTimeout(timer);timer=setTimeout(submit,650);}});
      form.addEventListener('input',e=>{if(e.target.matches('input[type="number"]')){clearTimeout(timer);if(e.target.value.length===4)timer=setTimeout(submit,650);}});
      button.hidden=true;
    });
    const reportFilter=document.getElementById('g3-report-period'), reportCreate=document.getElementById('g3-report-create');
    if(reportFilter && reportCreate){
      const year=reportFilter.elements.namedItem('year'), quarter=reportFilter.elements.namedItem('quarter'), button=reportCreate.querySelector('button[type="submit"]');
      const sync=()=>{reportCreate.elements.namedItem('year').value=year.value;reportCreate.elements.namedItem('quarter').value=quarter.value;button.disabled=!year.value||!quarter.value||!reportFilter.checkValidity()||Number(year.value)<1||Number(year.value)>9999||Number(quarter.value)<1||Number(quarter.value)>4;};
      reportFilter.addEventListener('input',sync);reportFilter.addEventListener('change',sync);sync();
      reportCreate.addEventListener('submit',e=>{sync();if(button.disabled)e.preventDefault();});
    }
    const period=document.getElementById('g3-operator-period'),status=document.getElementById('g3-operator-status'),empty=document.getElementById('g3-operator-empty');
    if(!period||!status||!empty)return;
    const rows=[...document.querySelectorAll('.g3-operator-agenda [data-operator-appointment]')];
    const historical=s=>['PERFORMED','CANCELLED','SUPERSEDED'].includes(s);
    const phases=[['Da confermare',s=>s==='PENDING_CONFIRMATION'],['Appuntamenti programmati',s=>!historical(s)&&s!=='PENDING_CONFIRMATION'],['Storico',historical]];
    const groups=[];
    if(rows.length){
      const parent=rows[0].parentElement;
      phases.forEach(([label,matches])=>{
        const group=document.createElement('section');group.className='g3-operator-phase';
        const title=document.createElement('h3');title.textContent=label;group.append(title);
        const members=rows.filter(row=>matches(row.dataset.operatorAppointment));
        if(!members.length)return;
        parent.append(group);members.forEach(row=>group.append(row));groups.push({group,members});
      });
    }
    const panels=[];
    function close(panel){panel.details.open=false;panel.button.setAttribute('aria-expanded','false');}
    rows.forEach((row,i)=>{
      const details=row.querySelector('details.g3-operator-signal'),actions=row.querySelector('.g3-operator-agenda-actions');
      if(!details||!actions)return;
      const button=document.createElement('button');button.type='button';button.className='secondary-button';button.textContent='Segnala modifica';
      details.id='g3-operator-signal-'+i;button.setAttribute('aria-controls',details.id);button.setAttribute('aria-expanded','false');
      details.classList.add('g3-operator-signal-enhanced');row.append(details);actions.prepend(button);
      const panel={details,button,row};panels.push(panel);
      button.addEventListener('click',()=>{const wasOpen=details.open;panels.forEach(close);if(!wasOpen){details.open=true;button.setAttribute('aria-expanded','true');}});
    });
    function update(){let count=0;rows.forEach(node=>{const s=node.dataset.operatorAppointment;node.hidden=!(status.value==='all'||s===status.value)||!(period.value==='all'||(period.value==='history')===historical(s));if(!node.hidden)count++;});groups.forEach(({group,members})=>group.hidden=members.every(row=>row.hidden));panels.forEach(p=>{if(p.row.hidden)close(p);});empty.hidden=count!==0;}

    period.addEventListener('change',update);status.addEventListener('change',update);update();
  });
})();
