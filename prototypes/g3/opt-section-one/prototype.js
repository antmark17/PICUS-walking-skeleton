(() => {
'use strict';
const form = document.getElementById('section-form');
const el = id => document.getElementById(id);
const field = name => form.elements.namedItem(name);
const keys = ['total','women','men','under18','age18to29','age30to64','over65','disability','thirdCountry','minorities','homeless'];
const demo = {measure:'Sostegno psicologico',year:'2026',quarter:'3',total:'20',women:'12',men:'8',under18:'3',age18to29:'4',age30to64:'10',over65:'3',disability:'2',thirdCountry:'4',minorities:'5',homeless:'1'};
const availability = {'Sostegno psicologico':'Lunedì, 09:00–12:00 · Mercoledì, 14:00–16:00','Educativa alimentare':'Martedì, 10:00–12:00','Sostegno scolastico':'Giovedì, 15:00–17:00'};
function numeric(name) {const f=field(name); return f.value.trim()!=='' && f.validity.valid && Number.isSafeInteger(Number(f.value));}
function sumCheck(id,names,label) {
 const box=el(id);box.className='check';
 if(!['total',...names].every(numeric)){box.textContent='Inserisci conteggi interi non negativi.';return false;}
 const sum=names.reduce((a,n)=>a+Number(field(n).value),0), total=Number(field('total').value), ok=sum===total;
 box.textContent=`${label}: ${sum} / ${total} · ${ok?'Totali coerenti':'Totali non coerenti'}`;box.classList.add(ok?'good':'bad');return ok;
}
function refresh(){const g=sumCheck('gender-check',['women','men'],'Donne + uomini');const a=sumCheck('age-check',['under18','age18to29','age30to64','over65'],'Fasce d’età');el('availability').textContent=availability[field('measure').value]||'Seleziona una misura per consultare la disponibilità dimostrativa.';return g&&a;}
function invalidatePreview(){el('preview').hidden=true;el('form-message').hidden=true;}
form.addEventListener('input',()=>{invalidatePreview();refresh();});
form.addEventListener('change',()=>{invalidatePreview();refresh();});
el('demo').addEventListener('click',()=>{for(const [k,v] of Object.entries(demo))field(k).value=v;invalidatePreview();refresh();});
el('reset').addEventListener('click',()=>{form.reset();invalidatePreview();refresh();});
form.addEventListener('submit',e=>{e.preventDefault();invalidatePreview();const coherent=refresh();const valid=form.reportValidity()&&keys.every(numeric);if(!valid||!coherent){const msg=el('form-message');msg.textContent='Completa i campi e verifica i totali prima di aprire il riepilogo.';msg.className='check bad';msg.hidden=false;return;}
 el('preview-title').textContent=`${field('measure').value} · T${field('quarter').value} ${field('year').value}`;
 for(const k of ['total','women','men'])el('summary-'+k).textContent=field(k).value;
 const list=el('preview-fields');list.replaceChildren();for(const k of keys.slice(3)){const dt=document.createElement('dt'),dd=document.createElement('dd');dt.textContent=field(k).parentElement.textContent.trim();dd.textContent=field(k).value;list.append(dt,dd);}el('preview').hidden=false;el('preview').focus();});
el('edit').addEventListener('click',()=>{el('preview').hidden=true;field('measure').focus();});refresh();
})();
