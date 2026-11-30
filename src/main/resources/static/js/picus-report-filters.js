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
    function update(){let count=0;document.querySelectorAll('[data-operator-appointment]').forEach(node=>{const s=node.dataset.operatorAppointment, historical=['PERFORMED','CANCELLED','SUPERSEDED'].includes(s);node.hidden=!(status.value==='all'||s===status.value)||!(period.value==='all'||(period.value==='history')===historical);if(!node.hidden)count++;});empty.hidden=count!==0;}
    period.addEventListener('change',update);status.addEventListener('change',update);update();
  });
})();
