(() => {
  'use strict';
  const labels = {BOZZA:'Bozza',INVIATA:'Inviata',IN_VERIFICA:'In verifica',DA_CORREGGERE:'Da correggere',VERIFICATA:'Verificata',PENDING:'In attesa',ACCEPTED:'Accettata',DECLINED:'Rifiutata',WITHDRAWN:'Ritirata',CLOSED:'Chiusa',PENDING_CONFIRMATION:'Da confermare',CONFIRMED:'Da pubblicare',PUBLISHED:'Pubblicato',PERFORMED:'Prestazione verificata',CANCELLED:'Annullato',SUPERSEDED:'Sostituito da nuova data',PROVIDER_UNAVAILABLE:'Erogatore indisponibile',SCHEDULE_NOT_COMPATIBLE:'Orari incompatibili',CANNOT_TAKE_ASSIGNMENT:'Impossibile assumere l’incarico'};
  document.addEventListener('DOMContentLoaded', () => {
    document.querySelectorAll('.g3-operator-page [data-opt-label], [data-g3-label]').forEach(node => { const key=node.textContent.trim(); if(labels[key]) node.textContent=labels[key]; });
    document.querySelectorAll('time[data-g3-date]').forEach(node=>{const d=new Date(node.dateTime);if(!isNaN(d.getTime()))node.textContent=new Intl.DateTimeFormat('it-IT',{dateStyle:'short',timeStyle:'short',timeZone:'Europe/Rome'}).format(d);});
    document.querySelectorAll('[data-decline-submit]').forEach(button=>{const select=button.form?.querySelector('[data-decline-reason]');if(!select)return;const sync=()=>button.disabled=!select.value;select.addEventListener('change',sync);sync();});
    const period=document.getElementById('g3-operator-period'),status=document.getElementById('g3-operator-status'),empty=document.getElementById('g3-operator-empty');
    if(!period||!status||!empty)return;
    function update(){let count=0;document.querySelectorAll('[data-operator-appointment]').forEach(node=>{const s=node.dataset.operatorAppointment, historical=['PERFORMED','CANCELLED','SUPERSEDED'].includes(s);node.hidden=!(status.value==='all'||s===status.value)||!(period.value==='all'||(period.value==='history')===historical);if(!node.hidden)count++;});empty.hidden=count!==0;}
    period.addEventListener('change',update);status.addEventListener('change',update);update();
  });
})();
