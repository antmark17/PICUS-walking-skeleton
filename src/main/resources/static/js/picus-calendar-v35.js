/* PICUS V35.2: presentation only; existing server-authorized appointment rows. */
(() => {
  'use strict';
  const init = () => {
    const host = document.querySelector('[data-v352-calendar]');
    if (!host) return;
    const scope = host.closest('.content');
    if (!scope) return;
    const rows = [...scope.querySelectorAll('article[data-v352-date]')];
    const format = (d, opts) => new Intl.DateTimeFormat('it-IT', opts).format(d);
    const key = d => `${d.getFullYear()}-${String(d.getMonth()+1).padStart(2,'0')}-${String(d.getDate()).padStart(2,'0')}`;
    const date = k => new Date(k+'T12:00:00');
    const add = (d,n) => new Date(d.getFullYear(), d.getMonth(), d.getDate()+n,12);
    const parts = Object.fromEntries(new Intl.DateTimeFormat('en-CA',{timeZone:'Europe/Rome',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(new Date()).map(p=>[p.type,p.value]));
    const today = `${parts.year}-${parts.month}-${parts.day}`;
    let selected = today, view = 'month';
    const labels = {PENDING_CONFIRMATION:'Da confermare',CONFIRMED:'Da pubblicare',PUBLISHED:'Pubblicato',PERFORMED:'Prestazione verificata',CANCELLED:'Annullato',SUPERSEDED:'Riprogrammato'};
    const element = (tag, cls, value) => {const e=document.createElement(tag);if(cls)e.className=cls;if(value!==undefined)e.textContent=value;return e;};
    const button = (label,fn,cls='secondary-button') => {const b=element('button',cls,label);b.type='button';b.addEventListener('click',fn);return b;};
    const visible = () => rows.filter(r=>!r.closest('[hidden]') && /^\d{4}-\d{2}-\d{2}$/.test(r.dataset.v352Date));
    const state = r => r.dataset.appointmentStatus||r.dataset.operatorAppointment||r.dataset.optAppointment||'';
    const status = r => state(r)==='CONFIRMED' ? 'Da pubblicare' : (r.querySelector('.dashboard-status')?.textContent.trim() || labels[state(r)] || 'Stato non disponibile');
    const name = r => r.querySelector('.g3-appointment-summary h3,.g3-row-copy strong')?.textContent.trim() || 'Appuntamento';
    const time = r => (r.dataset.v352Time||'').slice(0,5);
    const eventRows = k => visible().filter(r=>r.dataset.v352Date===k).sort((a,b)=>time(a).localeCompare(time(b)));
    const heading=element('div','v352-head'), title=element('h2','', 'Calendario');
    const toggle=button('Nascondi calendario',()=>{body.hidden=!body.hidden;toggle.textContent=body.hidden?'Mostra calendario':'Nascondi calendario';toggle.setAttribute('aria-expanded',String(!body.hidden));});
    toggle.setAttribute('aria-expanded','true');toggle.setAttribute('aria-controls','v352-body');heading.append(title,toggle);
    const body=element('div','v352-body');body.id='v352-body';
    const controls=element('div','v352-controls'), modes=element('div','v352-modes'), nav=element('div','v352-nav');
    const period=element('strong','v352-period');period.setAttribute('aria-live','polite');
    const modeButtons=new Map();[['month','Mese'],['week','Settimana'],['day','Giorno']].forEach(([v,l])=>{const b=button(l,()=>{view=v;render();});modeButtons.set(v,b);modes.append(b);});
    function move(delta){const d=date(selected);if(view==='month'){const m=new Date(d.getFullYear(),d.getMonth()+delta,1,12);m.setDate(Math.min(d.getDate(),new Date(m.getFullYear(),m.getMonth()+1,0).getDate()));selected=key(m);}else selected=key(add(d,delta*(view==='week'?7:1)));render();}
    const prev=button('‹',()=>move(-1)), next=button('›',()=>move(1));prev.setAttribute('aria-label','Periodo precedente');next.setAttribute('aria-label','Periodo successivo');
    nav.append(prev,period,next,button('Oggi',()=>{selected=today;render();}));controls.append(nav,modes);
    const workspace=element('div','v352-workspace'), calendar=element('div','v352-grid'), detail=element('div','v352-detail');
    const legend=element('div','v352-legend');legend.setAttribute('aria-label','Legenda stati');
    [['PENDING_CONFIRMATION','Da confermare / da pubblicare'],['PUBLISHED','Pubblicato / verificato'],['CANCELLED','Annullato'],['SUPERSEDED','Riprogrammato']].forEach(([s,l])=>{const item=element('span','v352-legend-item'),dot=element('span','v352-state');dot.dataset.state=s;dot.setAttribute('aria-hidden','true');item.append(dot,element('span','',l));legend.append(item);});
    workspace.append(calendar,detail);body.append(controls,legend,workspace);host.append(heading,body);
    function showRow(r){r.tabIndex=-1;r.focus({preventScroll:true});r.scrollIntoView({block:'center',behavior:matchMedia('(prefers-reduced-motion: reduce)').matches?'auto':'smooth'});}
    function render(){
      const d=date(selected), first=new Date(d.getFullYear(),d.getMonth(),1,12), monday=add(d,-((d.getDay()+6)%7));
      modeButtons.forEach((b,v)=>b.setAttribute('aria-pressed',String(v===view)));
      period.textContent=view==='month'?format(d,{month:'long',year:'numeric'}):view==='week'?`${format(monday,{day:'numeric',month:'short'})} – ${format(add(monday,6),{day:'numeric',month:'short',year:'numeric'})}`:format(d,{day:'numeric',month:'long',year:'numeric'});
      calendar.replaceChildren();calendar.hidden=view==='day';calendar.dataset.view=view;workspace.classList.toggle('v352-day-only',view==='day');
      if(view!=='day'){
        ['Lun','Mar','Mer','Gio','Ven','Sab','Dom'].forEach(l=>calendar.append(element('span','v352-weekday',l)));
        const offset=(first.getDay()+6)%7, start=view==='month'?add(first,-offset):monday;
        const count=view==='month'?Math.ceil((offset+new Date(d.getFullYear(),d.getMonth()+1,0).getDate())/7)*7:7;
        for(let i=0;i<count;i++){
          const day=add(start,i), k=key(day), events=eventRows(k);
          const b=button('',()=>{selected=k;render();calendar.querySelector(`[data-day="${k}"]`)?.focus();},'v352-cell');b.dataset.day=k;
          b.setAttribute('aria-pressed',String(k===selected));b.setAttribute('aria-label',`${format(day,{dateStyle:'full'})}, ${events.length} appuntamenti`);
          if(k===today)b.setAttribute('aria-current','date');if(view==='month'&&day.getMonth()!==d.getMonth())b.classList.add('v352-outside');
          b.append(element('span','v352-number',String(day.getDate())));
          if(events.length)b.append(element('span','v352-count',String(events.length)));
          const limit=view==='week'?4:2;
          events.slice(0,limit).forEach(r=>{const chip=element('span','v352-chip');chip.dataset.state=state(r);chip.title=`${time(r)} · ${name(r)} · ${status(r)}`;chip.append(element('span','v352-chip-time',time(r)),element('span','v352-chip-name',name(r)));b.append(chip);});
          if(events.length>limit)b.append(element('span','v352-more',`+${events.length-limit} altri`));calendar.append(b);
        }
      }
      detail.replaceChildren();const events=eventRows(selected), dh=element('div','v352-detail-head');dh.append(element('h3','',format(d,{dateStyle:'full'})),element('span','v352-total',`${events.length} ${events.length===1?'appuntamento':'appuntamenti'}`));detail.append(dh);
      if(!events.length)detail.append(element('p','v352-empty','Nessun appuntamento per questo giorno e i filtri selezionati.'));
      const eventList=element('div','v352-event-list');
      events.forEach(r=>{const card=element('article','v352-event'), meta=element('div','v352-event-meta'), badge=element('span','v352-state',status(r));badge.dataset.state=state(r);
        const raw=r.querySelector('.g3-agenda-date span,.g3-appointment-date')?.textContent||'';
        const times=raw.match(/\b\d{2}:\d{2}\b/g)||[];
        meta.append(element('strong','',times.length>1?`${times[0]} – ${times[1]}`:time(r)),badge);card.append(meta,element('strong','v352-event-name',name(r)));
        const role=r.querySelector('.g3-opt-role-label');if(role)card.append(element('span','v352-role',role.textContent));
        const facts=r.querySelector('.g3-appointment-facts');
        if(facts){[...facts.querySelectorAll('p')].slice(0,2).forEach(p=>{if(p.textContent.trim())card.append(element('span','v352-role',p.textContent.trim()));});}
        else {const mode=r.querySelector('.g3-row-copy p');if(mode)card.append(element('span','v352-role',mode.textContent.trim()));}
        const actions=element('div','v352-event-actions');
        const original=r.querySelector('a[data-workflow-url],a[data-opt-popup="detail"]');
        if(original)actions.append(button('Apri dettaglio',()=>original.click(),'primary-button'));
        actions.append(button('Mostra nell’elenco',()=>showRow(r)));card.append(actions);eventList.append(card);});
      if(events.length)detail.append(eventList);
    }
    calendar.addEventListener('keydown',e=>{const b=e.target.closest('button[data-day]');const delta={ArrowLeft:-1,ArrowRight:1,ArrowUp:-7,ArrowDown:7}[e.key];if(!b||delta===undefined)return;e.preventDefault();selected=key(add(date(b.dataset.day),delta));render();calendar.querySelector(`[data-day="${selected}"]`)?.focus();});
    scope.addEventListener('change',e=>{if(e.target.matches('#g3-appointment-period,#g3-appointment-status,#g3-opt-role,#g3-opt-period,#g3-opt-appointment-status,#g3-operator-period,#g3-operator-status'))requestAnimationFrame(render);});
    render();host.hidden=false;scope.classList.add('v352-enabled');
  };
  if(document.readyState==='complete')init();else window.addEventListener('load',init,{once:true});
})();
