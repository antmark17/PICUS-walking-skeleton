/* V35.17 — read-only projection of the two authorized Banco lists.
 * No API, mutation, persistence or independent classification of workflow states. */
(() => {
  'use strict';
  const actionOrder=['Avvia elaborazione','Scegli erogatore','Programma appuntamento','Pubblica appuntamento','Verifica prestazione','Gestisci segnalazione'];
  const clean=s=>String(s??'').trim().replace(/\s+/g,' ');
  const actionDisplay={ 'Attesa operatore: conferma':'Attesa conferma appuntamento · operatore', 'Attesa OPT: conferma':'Attesa conferma appuntamento · OPT', 'Attesa operatore: proposta':'Attesa risposta alla proposta · operatore', 'Attesa OPT: proposta':'Attesa risposta alla proposta · OPT' };
  const el=(tag,cls,text)=>{const n=document.createElement(tag);if(cls)n.className=cls;if(text!=null)n.textContent=text;return n;};
  const fmt=new Intl.DateTimeFormat('it-IT',{timeZone:'UTC',month:'short'});
  function dateKey(){const parts=new Intl.DateTimeFormat('en-CA',{timeZone:'Europe/Rome',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(new Date());return ['year','month','day'].map(k=>parts.find(p=>p.type===k).value).join('-');}
  const dateMs=k=>Date.parse(k+'T00:00:00Z');
  function daysBetween(a,b){return Math.round((dateMs(a)-dateMs(b))/86400000);}
  function relative(k,today){const n=daysBetween(k,today);return n===0?'Oggi':n===1?'Domani':n===-1?'Ieri':n>0?`Tra ${n} giorni`:`${-n} giorni fa`;}
  function requestDate(value){const m=/^(\d{2})\/(\d{2})\/(\d{4}),?\s+(\d{2}):(\d{2})$/.exec(value);return m?`${m[3]}-${m[2]}-${m[1]}T${m[4]}:${m[5]}`:'';}
  function linkTo(base,params){const url=new URL(base);url.search='';Object.entries(params).forEach(([k,v])=>url.searchParams.set(k,v));return url.href;}
  function safeLink(raw,base){if(!raw)throw new Error('Collegamento mancante');const url=new URL(raw,base);if(url.origin!==new URL(base).origin||!['http:','https:'].includes(url.protocol))throw new Error('Collegamento non valido');return url.href;}
  function chevron(){const ns='http://www.w3.org/2000/svg';const svg=document.createElementNS(ns,'svg');svg.setAttribute('class','v3517-chevron');svg.setAttribute('viewBox','0 0 24 24');svg.setAttribute('fill','none');svg.setAttribute('stroke','currentColor');svg.setAttribute('stroke-width','1.8');svg.setAttribute('stroke-linecap','round');svg.setAttribute('stroke-linejoin','round');svg.setAttribute('aria-hidden','true');svg.setAttribute('focusable','false');const p=document.createElementNS(ns,'path');p.setAttribute('d','m9 18 6-6-6-6');svg.append(p);return svg;}
  function message(text,error=false){const p=el('p','v3517-message',text);p.setAttribute('role','status');if(error)p.dataset.error='';return p;}
  function list(rows,build){const ul=el('ul','v3517-rows');for(const r of rows){const li=el('li');li.append(build(r));ul.append(li);}return ul;}
  function row(href){const a=el('a','v3517-row');a.href=href;return a;}
  function copy(title,meta){const c=el('span','v3517-copy');c.append(el('strong','',title));if(meta)c.append(el('small','',meta));return c;}
  function state(text,tone='neutral'){const s=el('span','v3517-state',text);s.dataset.tone=tone;return s;}
  function setMetric(root,key,value){const n=root.querySelector(`[data-metric="${key}"]`);if(n){n.textContent=value;n.dataset.zero=String(value===0);}}
  function finish(panel,...content){panel.replaceChildren(...content);panel.setAttribute('aria-busy','false');}
  async function load(base,selector){
    const url=new URL(base);url.search='';url.hash='';
    const controller=new AbortController();const timeout=setTimeout(()=>controller.abort(),15000);
    let response,html;
    try{response=await fetch(url.href,{method:'GET',credentials:'same-origin',cache:'no-store',signal:controller.signal,headers:{Accept:'text/html'}});html=await response.text();}finally{clearTimeout(timeout);}
    if(!response.ok||new URL(response.url||url.href).origin!==url.origin||new URL(response.url||url.href).pathname!==url.pathname)throw new Error('Pagina non disponibile');
    // Template contents are inert: scripts/forms are not run or inserted into the page.
    const template=document.createElement('template');template.innerHTML=html;
    const body=template.content.querySelector(selector);if(!body)throw new Error('Formato elenco non compatibile');return {body,base:url.href};
  }
  function parseRequests(body,base){return [...body.querySelectorAll('tr.request-row')].map(r=>{
    const a=r.querySelector('a.v3510-request-link'),date=clean(r.querySelector('[data-v3510-date]')?.textContent),task=clean(r.querySelector('.v3510-task')?.textContent),label=clean(r.querySelector('.v3510-state')?.textContent);
    if(!a||!r.dataset.actor||!r.dataset.status||!label)throw new Error('Dati richieste incompleti');
    return {href:safeLink(a.getAttribute('href'),base),title:clean(a.textContent),place:clean((r.querySelector('.v3518-place-cell')||r.cells[1])?.textContent),date,sort:requestDate(date),actor:r.dataset.actor,status:r.dataset.status,task,label};
  });}
  function parseAppointments(body,base){return [...body.querySelectorAll('tr[data-row]')].map(r=>{
    const a=r.querySelector('a[data-v3515-detail]'),status=r.dataset.appointmentStatus,date=r.dataset.appointmentDate||'',time=r.dataset.appointmentTime||'';
    if(!a||!status||(status!=='READY'&&(!date||!time)))throw new Error('Dati appuntamenti incompleti');
    return {href:r.dataset.appointmentId?linkTo(base,{appointment:r.dataset.appointmentId,vista:'list'}):safeLink(a.getAttribute('href'),base),title:clean(a.textContent),status,date,time,hours:clean(r.cells[0]?.querySelector('span')?.textContent)||time,place:[...r.cells[2]?.children||[]].map(n=>clean(n.textContent)).filter(Boolean).join(' · ')||clean(r.cells[2]?.textContent),provider:clean(r.cells[3]?.textContent),label:clean(r.querySelector('.v3515-status')?.textContent)};
  });}
  function renderRequests(root,rows,base,today){
    const tasks=root.querySelector('[data-task-content]'),recent=root.querySelector('[data-recent-content]');
    const counts=new Map();let unknown=0;
    for(const r of rows){if(r.actor==='UNKNOWN'||(r.actor==='BANCO'&&(!r.task||r.task==='Non disponibile'))){unknown++;continue;}if(r.actor==='BANCO')counts.set(r.task,(counts.get(r.task)||0)+1);}
    const order=[...actionOrder,...[...counts.keys()].filter(k=>!actionOrder.includes(k)).sort((a,b)=>a.localeCompare(b,'it'))];
    const nonzero=order.filter(k=>counts.has(k));const contents=[];
    if(nonzero.length)contents.push(list(nonzero,k=>{const a=row(linkTo(base,{g3Action:k,g3Actor:'BANCO'}));const label=el('span','v3517-copy');label.append(el('strong','v3517-action-label',k));a.append(label,el('strong','v3517-task-number',String(counts.get(k))),chevron());return a;}));
    else contents.push(message(unknown?'Non è possibile determinare tutte le attività.':'Niente da fare al momento.'));
    if(unknown)contents.push(message(`${unknown} ${unknown===1?'richiesta con prossima azione non disponibile':'richieste con prossima azione non disponibile'}. Consulta l’elenco.`,true));
    finish(tasks,...contents);
    const latest=rows.slice().sort((a,b)=>b.sort.localeCompare(a.sort)).slice(0,5);
    finish(recent,latest.length?list(latest,r=>{const a=row(r.href);const age=r.sort?relative(r.sort.slice(0,10),today):r.date;const text=['ANNULLATA','RIFIUTATA','COMPLETATA'].includes(r.status)?r.label:r.task?(actionDisplay[r.task]||r.task):r.label; a.append(copy(r.title,[r.place,age].filter(Boolean).join(' · ')),state(text,r.actor==='BANCO'&&r.task&&r.task!=='Non disponibile'?'action':['ANNULLATA','RIFIUTATA'].includes(r.status)?'negative':'neutral'),chevron());return a;}):message('Nessuna richiesta ricevuta.'));
    setMetric(root,'requests',rows.filter(r=>r.status==='IN_ELABORAZIONE').length);
  }
  function renderAppointments(root,rows,today){
    const target=root.querySelector('[data-upcoming-content]');
    const active=new Set(['PENDING_CONFIRMATION','CONFIRMED','PUBLISHED']);
    const upcoming=rows.filter(r=>active.has(r.status)&&r.date>=today).sort((a,b)=>(a.date+'T'+a.time).localeCompare(b.date+'T'+b.time)).slice(0,4);
    finish(target,upcoming.length?list(upcoming,r=>{const a=row(r.href),d=el('span','v3517-date');d.setAttribute('aria-hidden','true');d.append(el('strong','',String(Number(r.date.slice(8,10)))),el('small','',fmt.format(new Date(dateMs(r.date))).replace('.','')));const c=copy(r.title,[relative(r.date,today),r.hours].filter(Boolean).join(' · '));const meta=[r.place,r.provider].filter(x=>x&&x!=='—').join(' · ');if(meta)c.append(el('small','',meta));a.append(d,c,state(r.label,r.status==='CONFIRMED'?'action':'neutral'),chevron());return a;}):message('Nessun appuntamento in programma da oggi.'));
    setMetric(root,'confirm',rows.filter(r=>r.status==='PENDING_CONFIRMATION').length);
  }
  async function init(){const root=document.querySelector('[data-v3517-home]');if(!root)return;const req=root.querySelector('[data-requests-source]').href,app=root.querySelector('[data-appointments-source]').href,today=dateKey();
    root.querySelectorAll('[data-task-content],[data-recent-content],[data-upcoming-content]').forEach(p=>p.setAttribute('aria-busy','true'));
    await Promise.all([
      load(req,'#bancoRequestsBody').then(({body,base})=>renderRequests(root,parseRequests(body,base),base,today)).catch(()=>{finish(root.querySelector('[data-task-content]'),message('Attività non disponibili. Apri Richieste per consultarle.',true));finish(root.querySelector('[data-recent-content]'),message('Richieste non disponibili. Riprova ricaricando la pagina.',true));}),
      load(app,'#g3-appointment-list').then(({body,base})=>renderAppointments(root,parseAppointments(body,base),today)).catch(()=>finish(root.querySelector('[data-upcoming-content]'),message('Agenda non disponibile. Apri Appuntamenti per consultarla.',true)))
    ]);
  }
  if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',init,{once:true});else init();
  window.addEventListener('pageshow',e=>{if(e.persisted)init();});
})();
