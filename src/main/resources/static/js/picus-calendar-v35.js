/* PICUS V35.2: presentation only; existing server-authorized appointment rows. */
(() => {
  'use strict';
  // Shared appointment workspace; legacy renderer retained as fallback.
  function initBancoCalendar(host, scope) {
    const opt = scope.matches('[data-v3520-opt]');
    const operator=scope.hasAttribute('data-operator-agenda'), calendarKey=operator?'picus:operator:calendar:mode':opt?'picus:opt:calendar:mode':'picus:banco:calendar:mode';
    const rows = [...scope.querySelectorAll('tr[data-v352-date]')];
    const fmt = (d, o) => new Intl.DateTimeFormat('it-IT', o).format(d);
    const key = d => `${d.getFullYear()}-${String(d.getMonth()+1).padStart(2,'0')}-${String(d.getDate()).padStart(2,'0')}`;
    const date = k => new Date(k+'T12:00:00');
    const add = (d,n) => new Date(d.getFullYear(),d.getMonth(),d.getDate()+n,12);
    const parts = Object.fromEntries(new Intl.DateTimeFormat('it-IT',{timeZone:'Europe/Rome',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(new Date()).map(p=>[p.type,p.value]));
    const today = `${parts.year}-${parts.month}-${parts.day}`;
    let selected=today, view='month';
    try {const saved=localStorage.getItem(calendarKey);if(['month','week','day'].includes(saved))view=saved;}catch(_){}
    const el=(tag,cls,text)=>{const n=document.createElement(tag);if(cls)n.className=cls;if(text!==undefined)n.textContent=text;return n;};
    const button=(label,fn,cls='secondary-button')=>{const b=el('button',cls,label);b.type='button';b.addEventListener('click',fn);return b;};
    const time=r=>(r.dataset.v352Time||'').slice(0,5);
    const times=r=>r.querySelector('.g3-agenda-date span')?.textContent.trim()||time(r);
    const name=r=>r.querySelector('[data-v3515-detail]')?.textContent.trim()||'Appuntamento';
    const state=r=>r.dataset.appointmentStatus||'';
    const tone=r=>opt?(r.dataset.role==='assigned'&&state(r)==='PENDING_CONFIRMATION'?'OPT_ACTION':state(r)==='CANCELLED'?'CANCELLED':state(r)==='PERFORMED'?'PERFORMED':'OPT_NEUTRAL'):state(r);
    const status=r=>r.querySelector('.v3515-status')?.textContent.trim()||'Stato non disponibile';
    const place=r=>r.cells[2]?.querySelector('small')?.textContent.trim()||r.cells[2]?.textContent.trim()||'';
    const ordered=()=>rows.filter(r=>r.dataset.v3515Filtered==='true'&&/^\d{4}-\d{2}-\d{2}$/.test(r.dataset.v352Date)).sort((a,b)=>(a.dataset.v352Date+'T'+time(a)).localeCompare(b.dataset.v352Date+'T'+time(b)));
    const events=k=>ordered().filter(r=>r.dataset.v352Date===k);
    const link=(r,cls,label)=>{const a=el('a',cls,label);const original=r.querySelector('[data-v3515-detail]');if(original)a.href=original.href;if(opt){a.dataset.openAppointment=r.dataset.appointmentKey;a.setAttribute('aria-haspopup','dialog');}else if(r.dataset.appointmentId){a.dataset.bancoAppointment=r.dataset.appointmentId;a.setAttribute('aria-haspopup','dialog');}a.setAttribute('aria-label',`${fmt(date(r.dataset.v352Date),{dateStyle:'full'})}, ${times(r)}, ${name(r)}, ${status(r)}`);return a;};
    const heading=el('div','v352-head'), title=el('h2','','Calendario');heading.append(title);
    const body=el('div','v352-body'), controls=el('div','v352-controls'), nav=el('div','v352-nav'), modes=el('div','v352-modes');
    const period=el('strong','v352-period');period.setAttribute('aria-live','polite');
    function move(delta){const d=date(selected);if(view==='month'){const m=new Date(d.getFullYear(),d.getMonth()+delta,1,12);m.setDate(Math.min(d.getDate(),new Date(m.getFullYear(),m.getMonth()+1,0).getDate()));selected=key(m);}else selected=key(add(d,delta*(view==='week'?7:1)));render();}
    function arrow(direction,label){const b=button('',()=>move(direction));b.setAttribute('aria-label',label);const svg=document.createElementNS('http://www.w3.org/2000/svg','svg'),path=document.createElementNS(svg.namespaceURI,'path');svg.setAttribute('viewBox','0 0 24 24');svg.setAttribute('aria-hidden','true');path.setAttribute('d',direction<0?'m15 18-6-6 6-6':'m9 18 6-6-6-6');svg.append(path);b.append(svg);return b;}
    nav.append(arrow(-1,'Periodo precedente'),period,arrow(1,'Periodo successivo'),button('Oggi',()=>{selected=today;render();}));
    const modeButtons=new Map();[['month','Mese'],['week','Settimana'],['day','Giorno']].forEach(([v,l])=>{const b=button(l,()=>{view=v;try{localStorage.setItem(calendarKey,v);}catch(_){}render();});modeButtons.set(v,b);modes.append(b);});modes.setAttribute('role','group');modes.setAttribute('aria-label','Vista calendario');controls.append(nav,modes);
    const workspace=el('div','v352-workspace'), grid=el('div','v352-grid'), detail=el('div','v352-detail');detail.setAttribute('aria-label','Agenda del giorno');
    const legend=el('div','v352-legend');legend.setAttribute('aria-label','Legenda stati');
    (opt?[['OPT_ACTION','Da confermare da parte tua'],['OPT_NEUTRAL','Nessuna azione richiesta'],['PERFORMED','Prestazione verificata'],['CANCELLED','Annullato']]:[['CONFIRMED','Da pubblicare'],['PENDING_CONFIRMATION','Attesa conferma'],['PUBLISHED','Pubblicato'],['PERFORMED','Prestazione verificata'],['CANCELLED','Annullato'],['SUPERSEDED','Riprogrammato']]).forEach(([s,l])=>{const item=el('span','v352-legend-item'),swatch=el('span','v352-state');swatch.dataset.state=s;swatch.setAttribute('aria-hidden','true');item.append(swatch,el('span','',l));legend.append(item);});
    workspace.append(grid,detail);body.append(controls,legend,workspace);host.classList.add('v3516-calendar');host.replaceChildren(body);
    function selectDay(k,focus=false){selected=k;render();if(focus)grid.querySelector(`[data-day="${k}"]`)?.focus({preventScroll:true});}
    function render(){
      const d=date(selected),first=new Date(d.getFullYear(),d.getMonth(),1,12),monday=add(d,-((d.getDay()+6)%7));
      modeButtons.forEach((b,v)=>b.setAttribute('aria-pressed',String(v===view)));
      period.textContent=view==='month'?fmt(d,{month:'long',year:'numeric'}):view==='week'?`${fmt(monday,{day:'numeric',month:'short'})} – ${fmt(add(monday,6),{day:'numeric',month:'short',year:'numeric'})}`:fmt(d,{day:'numeric',month:'long',year:'numeric'});
      grid.replaceChildren();grid.hidden=view==='day';grid.dataset.view=view;workspace.classList.toggle('v352-day-only',view==='day');
      if(view!=='day'){
        ['Lun','Mar','Mer','Gio','Ven','Sab','Dom'].forEach(l=>grid.append(el('span','v352-weekday',l)));
        const offset=(first.getDay()+6)%7,start=view==='month'?add(first,-offset):monday,count=view==='month'?Math.ceil((offset+new Date(d.getFullYear(),d.getMonth()+1,0).getDate())/7)*7:7;
        for(let i=0;i<count;i++){
          const day=add(start,i),k=key(day),outside=view==='month'&&day.getMonth()!==d.getMonth(),items=outside?[]:events(k);
          const cell=el('div','v3516-day');cell.dataset.selected=String(k===selected);cell.dataset.past=String(k<today);if(outside)cell.classList.add('v3516-outside');
          if(outside){cell.append(el('span','v3516-day-number',String(day.getDate())));grid.append(cell);continue;}
          const b=button(String(day.getDate()),()=>selectDay(k,true),'v3516-day-number');b.dataset.day=k;b.setAttribute('aria-pressed',String(k===selected));b.setAttribute('aria-label',`${fmt(day,{dateStyle:'full'})}, ${items.length} ${items.length===1?'appuntamento':'appuntamenti'}`);if(k===today)b.setAttribute('aria-current','date');cell.append(b);
          cell.addEventListener('click',e=>{if(!e.target.closest('button,a'))selectDay(k,true);});
          const limit=3;
          items.slice(0,limit).forEach(r=>{const a=link(r,'v3516-event-link','');a.append(el('span','v352-chip-time',time(r)),el('span','v3516-event-title',name(r)));a.dataset.state=tone(r);a.title=`${times(r)} · ${name(r)} · ${place(r)} · ${status(r)}`;a.append(el('span','v3516-event-place',place(r)),el('span','v3516-event-state',opt?status(r):state(r)==='CONFIRMED'?'Da pubblicare':state(r)==='PENDING_CONFIRMATION'?'Attesa conferma':status(r)));cell.append(a);});
          if(items.length>limit){const more=button(`+${items.length-limit} altri`,()=>{selectDay(k);detail.querySelector('h3')?.focus();},'v3516-more');cell.append(more);}
          if(items.length)cell.append(el('span','v3516-mobile-marker',''));grid.append(cell);
        }
      }
      detail.replaceChildren();const items=events(selected),dh=el('div','v352-detail-head'),h=el('h3','',fmt(d,{dateStyle:'full'}));h.tabIndex=-1;dh.append(h,el('span','v352-total',`${items.length} ${items.length===1?'appuntamento':'appuntamenti'}`));detail.append(dh);
      if(!items.length){detail.append(el('p','v352-empty',selected===today?'Nessun appuntamento oggi con i filtri selezionati.':'Nessun appuntamento in questo giorno con i filtri selezionati.'));const next=ordered().find(r=>r.dataset.v352Date>=today&&!['CANCELLED','SUPERSEDED','PERFORMED'].includes(state(r)));if(next){const n=el('div','v3516-next');n.append(el('span','v352-role','Prossimo appuntamento'),el('strong','',`${fmt(date(next.dataset.v352Date),{day:'numeric',month:'long'})} · ${times(next)}`),link(next,'v3516-agenda-link',name(next)),button('Vai al giorno',()=>{selectDay(next.dataset.v352Date);detail.querySelector('h3')?.focus();}));detail.append(n);}}
      const list=el('div','v352-event-list');
      items.forEach(r=>{const card=el('article','v352-event'),meta=el('div','v352-event-meta'),badge=el('span','v352-state',status(r));badge.dataset.state=tone(r);meta.append(el('strong','',times(r)),badge);card.append(meta,link(r,'v3516-agenda-link',name(r)),el('span','v352-role',opt?[place(r),operator?'Incarico assegnato':r.dataset.role==='assigned'?'Come erogatrice':'Come richiedente'].filter(Boolean).join(' · '):place(r)));list.append(card);});if(items.length)detail.append(list);
    }
    grid.addEventListener('keydown',e=>{const b=e.target.closest('button[data-day]'),delta={ArrowLeft:-1,ArrowRight:1,ArrowUp:-7,ArrowDown:7}[e.key];if(!b||delta===undefined)return;e.preventDefault();selectDay(key(add(date(b.dataset.day),delta)),true);});
    scope.addEventListener('picus:appointments-filtered',render);render();scope.classList.add('v352-enabled');
  }

  const init = () => {
    const host = document.querySelector('[data-v352-calendar]');
    if (!host) return;
    const scope = host.closest('.content');
    if (!scope) return;
    const bancoWorkspace = scope.matches('[data-v3515-appointments]');
    if (bancoWorkspace || scope.matches('[data-v3520-opt][data-ready=true]')) { initBancoCalendar(host, scope); return; }
    if(scope.matches('[data-v3520-opt]')) return;
    const rows = [...scope.querySelectorAll(bancoWorkspace ? 'tr[data-v352-date]' : 'article[data-v352-date]')];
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
    const visible = () => rows.filter(r=>(bancoWorkspace ? r.dataset.v3515Filtered==='true' : !r.closest('[hidden]')) && /^\d{4}-\d{2}-\d{2}$/.test(r.dataset.v352Date));
    const state = r => r.dataset.appointmentStatus||r.dataset.operatorAppointment||r.dataset.optAppointment||'';
    const status = r => state(r)==='CONFIRMED' ? 'Da pubblicare' : (r.querySelector(bancoWorkspace ? '.v3515-status' : '.dashboard-status')?.textContent.trim() || labels[state(r)] || 'Stato non disponibile');
    const name = r => r.querySelector('.g3-appointment-summary h3,.g3-row-copy strong')?.textContent.trim() || 'Appuntamento';
    const time = r => (r.dataset.v352Time||'').slice(0,5);
    const eventRows = k => visible().filter(r=>r.dataset.v352Date===k).sort((a,b)=>time(a).localeCompare(time(b)));
    const heading=element('div','v352-head'), title=element('h2','', 'Calendario');
    const toggle=button('Nascondi calendario',()=>{body.hidden=!body.hidden;toggle.textContent=body.hidden?'Mostra calendario':'Nascondi calendario';toggle.setAttribute('aria-expanded',String(!body.hidden));});
    toggle.setAttribute('aria-expanded','true');toggle.setAttribute('aria-controls','v352-body');heading.append(title);if(!bancoWorkspace)heading.append(toggle);
    const body=element('div','v352-body');body.id='v352-body';
    const controls=element('div','v352-controls'), modes=element('div','v352-modes'), nav=element('div','v352-nav');
    const period=element('strong','v352-period');period.setAttribute('aria-live','polite');
    const modeButtons=new Map();[['month','Mese'],['week','Settimana'],['day','Giorno']].forEach(([v,l])=>{const b=button(l,()=>{view=v;render();});modeButtons.set(v,b);modes.append(b);});
    function move(delta){const d=date(selected);if(view==='month'){const m=new Date(d.getFullYear(),d.getMonth()+delta,1,12);m.setDate(Math.min(d.getDate(),new Date(m.getFullYear(),m.getMonth()+1,0).getDate()));selected=key(m);}else selected=key(add(d,delta*(view==='week'?7:1)));render();}
    const prev=button('‹',()=>move(-1)), next=button('›',()=>move(1));prev.setAttribute('aria-label','Periodo precedente');next.setAttribute('aria-label','Periodo successivo');
    nav.append(prev,period,next,button('Oggi',()=>{selected=today;render();}));controls.append(nav,modes);
    const workspace=element('div','v352-workspace'), calendar=element('div','v352-grid'), detail=element('div','v352-detail');
    const legend=element('div','v352-legend');legend.setAttribute('aria-label','Legenda stati');
    (bancoWorkspace ? [['CONFIRMED','Da pubblicare'],['PENDING_CONFIRMATION','Attesa conferma'],['PUBLISHED','Pubblicato'],['PERFORMED','Prestazione verificata'],['CANCELLED','Annullato'],['SUPERSEDED','Riprogrammato']] : [['PENDING_CONFIRMATION','Da confermare / da pubblicare'],['PUBLISHED','Pubblicato / verificato'],['CANCELLED','Annullato'],['SUPERSEDED','Riprogrammato']]).forEach(([s,l])=>{const item=element('span','v352-legend-item'),dot=element('span','v352-state');dot.dataset.state=s;dot.setAttribute('aria-hidden','true');item.append(dot,element('span','',l));legend.append(item);});
    workspace.append(calendar,detail);body.append(controls,legend,workspace);host.append(heading,body);
    function showRow(r){if(bancoWorkspace){scope.dispatchEvent(new CustomEvent('picus:appointments-show-row',{detail:r}));return;}r.tabIndex=-1;r.focus({preventScroll:true});r.scrollIntoView({block:'center',behavior:matchMedia('(prefers-reduced-motion: reduce)').matches?'auto':'smooth'});}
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
        const original=r.querySelector('a[data-v3515-detail],a[data-workflow-url],a[data-opt-popup="detail"]');
        if(original)actions.append(button('Apri dettaglio',()=>original.click(),'primary-button'));
        actions.append(button('Mostra nell’elenco',()=>showRow(r)));card.append(actions);eventList.append(card);});
      if(events.length)detail.append(eventList);
    }
    calendar.addEventListener('keydown',e=>{const b=e.target.closest('button[data-day]');const delta={ArrowLeft:-1,ArrowRight:1,ArrowUp:-7,ArrowDown:7}[e.key];if(!b||delta===undefined)return;e.preventDefault();selected=key(add(date(b.dataset.day),delta));render();calendar.querySelector(`[data-day="${selected}"]`)?.focus();});
    scope.addEventListener('change',e=>{if(e.target.matches('#g3-appointment-period,#g3-appointment-status,#g3-opt-role,#g3-opt-period,#g3-opt-appointment-status,#g3-operator-period,#g3-operator-status'))requestAnimationFrame(render);});
    if(bancoWorkspace)scope.addEventListener('picus:appointments-filtered',render);
    render();if(!bancoWorkspace)host.hidden=false;scope.classList.add('v352-enabled');
  };
  if(document.readyState==='complete')init();else window.addEventListener('load',init,{once:true});
})();
