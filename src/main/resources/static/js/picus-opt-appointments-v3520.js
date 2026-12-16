/* V35.20 — presentation over server-authorized OPT appointments. No new endpoints. */
(() => {
  'use strict';
  const root = document.querySelector('[data-v3520-opt]');
  if (!root) return;
  const operator=root.hasAttribute('data-operator-agenda'), storageKey=operator?'picus:operator:appointments:view':'picus:opt:appointments:view';
  // Leave native form controls in the drawer, before the shared select enhancement runs.
  root.querySelectorAll('select').forEach(s=>s.setAttribute('data-native-select',''));
  function init() {
    const $=s=>root.querySelector(s), $$=s=>[...root.querySelectorAll(s)];
    const groups=$$('[data-opt-appointment-group]'), drawer=$('[data-appointment-drawer]');
    if(!drawer?.showModal || !groups.length || !window.PicusAppointmentPanel) return;
    const el=(tag,cls,text)=>{const n=document.createElement(tag);if(cls)n.className=cls;if(text!==undefined)n.textContent=text;return n;};
    const today=new Intl.DateTimeFormat('sv-SE',{timeZone:'Europe/Rome'}).format(new Date());
    const offset=(d,b=today)=>(Date.parse(d+'T00:00:00Z')-Date.parse(b+'T00:00:00Z'))/86400000;
    const dateFormat=d=>/^\d{4}-\d{2}-\d{2}$/.test(d)?d.split('-').reverse().join('/'):'Data non disponibile';
    const relative=d=>{const n=offset(d);return !Number.isFinite(n)?'':n===0?'Oggi':n===1?'Domani':n===-1?'Ieri':n>1?`Tra ${n} giorni`:`${-n} giorni fa`;};
    const norm=s=>String(s||'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase().trim();
    const terminal=new Set(['PERFORMED','CANCELLED','SUPERSEDED']);
    const stateLabel=(s,role)=>({PENDING_CONFIRMATION:role==='assigned'?'Conferma dettagli':'In attesa di conferma',CONFIRMED:'In attesa di pubblicazione',PUBLISHED:'Pubblicato',PERFORMED:'Prestazione verificata',CANCELLED:'Annullato',SUPERSEDED:'Riprogrammato'})[s]||'';
    const tone=(s,role)=>s==='PENDING_CONFIRMATION'&&role==='assigned'?'action':s==='CANCELLED'?'negative':s==='PERFORMED'?'positive':'neutral';
    const roleLabel=k=>operator?'Incarico assegnato':k==='assigned'?'Come erogatrice':'Come richiedente';
    const ref=id=>id.length>13?id.slice(0,8)+'…'+id.slice(-4):id;
    const qs=new URLSearchParams(location.search), period=$('[data-period]'), status=$('[data-status]'), search=$('[data-search]');
    const valid=(select,value)=>[...select.options].some(o=>o.value===value);
    let role=!operator&&['all','requested','assigned'].includes(qs.get('role'))?qs.get('role'):'all';
    let phase=qs.get('phase')==='history'||terminal.has(qs.get('status'))?'history':'active';
    period.value=valid(period,qs.get('periodo'))?qs.get('periodo'):'all';status.value=valid(status,qs.get('status'))?qs.get('status'):'all';search.value=qs.get('cerca')||'';
    let view='list',page=Math.max(1,Math.floor(Number(qs.get('pagina'))||1));
    try{if(localStorage.getItem(storageKey)==='calendar')view='calendar';}catch(_){}
    if(['list','calendar'].includes(qs.get('vista')))view=qs.get('vista');if(view==='list'&&status.value!=='all'&&(terminal.has(status.value)!==(phase==='history')))status.value='all';
    const records=[]; const map=new Map();
    for(const group of groups){const kind=group.dataset.optAppointmentGroup;
      for(const article of group.querySelectorAll('article[data-opt-appointment]')){
        const d=article.dataset,id=d.appointmentId,request=d.requestId||'',key=kind+':'+id;
        if(!id||map.has(key))continue;
        const name=article.querySelector('h3')?.textContent.trim()||'Appuntamento',state=d.optAppointment,date=d.v352Date||'',time=(d.v352Time||'').slice(0,5),end=(d.end||'').slice(0,5);
        const label=stateLabel(state,kind)||article.querySelector('[data-opt-label]')?.textContent.trim()||'Stato non disponibile';
        const mode=d.mode==='REMOTE'?'Da remoto':d.mode==='IN_PERSON'?'In presenza':'Modalità non disponibile';
        const town=d.mode==='IN_PERSON'?(d.town||''):'';
        const rec={article,group,kind,id,key,request,name,state,date,time,end,label,mode,town,tone:tone(state,kind),phase:terminal.has(state)?'history':'active'};
        rec.text=norm([name,request,ref(request),ref(request).replace('…','...'),town,mode,date,dateFormat(date),roleLabel(kind),label].join(' '));records.push(rec);map.set(key,rec);
      }
    }
    // Fail open to the original server-rendered cards if required IDs are absent.
    if(records.length!==groups.reduce((n,g)=>n+g.querySelectorAll('article[data-opt-appointment]').length,0)) return;
    const tbody=$('[data-opt-rows]'), list=$('[data-list-panel]'), calendar=$('[data-v352-calendar]');
    let current=null;
    const panel=window.PicusAppointmentPanel(root,drawer,{onClose:restore});
    function restore(){if(current){
        if(current.place)current.origin.append(current.place);
        current.article.classList.remove('v3520-in-drawer');current.article.querySelector('.g3-appointment-summary')?.removeAttribute('hidden');if(current.actions)current.article.insertBefore(current.actions,current.article.querySelector('.g3-opt-change-note'));current.group.append(current.article);}current=null;}
    function urlFor(rec){const url=new URL(location.href);url.searchParams.set('appointment',rec.id);url.searchParams.set('appointmentRole',rec.kind);url.searchParams.delete('appointmentClosed');url.hash=rec.article.id;return url;}
    const times=r=>r.time+(r.end?'–'+r.end:'');
    function rowFor(r){const tr=el('tr');Object.assign(tr.dataset,{row:'',appointmentStatus:r.state,appointmentDate:r.date,appointmentTime:r.time,v352Date:r.date,v352Time:r.time,appointmentKey:r.key,role:r.kind});
      const date=el('td','g3-agenda-date');date.append(el('strong','',dateFormat(r.date)),el('span','',times(r)));if(!['CANCELLED','SUPERSEDED'].includes(r.state))date.append(el('small','v3515-muted',relative(r.date)));
      const measure=el('td','g3-row-copy'),a=el('a','',r.name);a.dataset.v3515Detail='';a.dataset.openAppointment=r.key;a.href=urlFor(r).href;a.setAttribute('aria-haspopup','dialog');measure.append(a,el('small','v3515-muted',(operator?'':roleLabel(r.kind)+' · ')+r.mode));
      const place=el('td');place.append(el('span','',r.mode));if(r.town)place.append(el('small','v3515-muted',r.town));
      const state=el('td'),label=el('span','v3515-status',r.label);label.dataset.state=r.state;label.dataset.tone=r.tone;state.append(label);
      const arrow=el('td','v3515-chevron','›');arrow.setAttribute('aria-hidden','true');tr.append(date,measure,place,state,arrow);r.row=tr;return tr;
    }
    records.forEach(r=>tbody.append(rowFor(r)));
    function periodMatch(d){const n=offset(d),dow=new Date(today+'T12:00:00Z').getUTCDay(),mon=-((dow+6)%7);switch(period.value){case 'upcoming':return n>=0;case 'today':return n===0;case 'past':return n<0;case 'month':return d.slice(0,7)===today.slice(0,7);case 'week':return n>=mon&&n<=mon+6;default:return true;}}
    const baseMatch=r=>(role==='all'||r.kind===role)&&(view==='calendar'||periodMatch(r.date))&&norm(search.value).split(/\s+/).every(t=>r.text.includes(t));
    function compare(a,b){const x=a.date+'T'+a.time,y=b.date+'T'+b.time;if(phase==='history')return y.localeCompare(x);const p=a.date<today,q=b.date<today;if(p!==q)return p?1:-1;return p?y.localeCompare(x):x.localeCompare(y);}
    function syncURL(){const url=new URL(location.href);for(const [k,v] of Object.entries({phase:phase==='active'?'':phase,role:role==='all'?'':role,status:status.value==='all'?'':status.value,periodo:period.value==='all'?'':period.value,cerca:search.value.trim(),vista:view,pagina:page>1?String(page):''})){if(v)url.searchParams.set(k,v);else url.searchParams.delete(k);}history.replaceState(null,'',url);records.forEach(r=>r.row.querySelector('a').href=urlFor(r).href);}
    function render(){const base=records.filter(baseMatch),filtered=base.filter(r=>(view==='calendar'||r.phase===phase)&&(status.value==='all'||r.state===status.value)).sort(compare);const pages=Math.max(1,Math.ceil(filtered.length/10));page=Math.min(page,pages);
      $$('[data-phase]').forEach(b=>{b.setAttribute('aria-pressed',String(b.dataset.phase===phase));b.querySelector('[data-count]').textContent=String(base.filter(r=>r.phase===b.dataset.phase).length);});
      $$('button[data-role]').forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.role===role)));$$('[data-view]').forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.view===view)));
      for(const option of status.options){option.hidden=view==='list'&&option.value!=='all'&&(terminal.has(option.value)!==(phase==='history'));option.disabled=option.hidden;}
      const visible=new Set(filtered.slice((page-1)*10,page*10)),matched=new Set(filtered);
      records.forEach(r=>{r.row.dataset.v3515Filtered=String(matched.has(r));r.row.hidden=!visible.has(r);});filtered.forEach(r=>tbody.append(r.row));
      $('.v3520-tabs').hidden=view==='calendar';period.closest('label').hidden=view==='calendar';$('[data-result-count]').textContent=`${filtered.length} ${filtered.length===1?'risultato':'risultati'}`;
      $('[data-empty]').hidden=!!filtered.length;$('[data-empty]').textContent=search.value||status.value!=='all'||period.value!=='all'||role!=='all'?'Nessun appuntamento per i filtri selezionati.':phase==='active'?(operator?'Nessun appuntamento assegnato in corso.':'Nessun appuntamento in corso. Il Banco gestisce l’elaborazione e la pubblicazione degli appuntamenti.'):'Nessun appuntamento nello storico.';
      $('.v3515-table-wrap').hidden=!filtered.length;$('[data-pagination]').hidden=pages===1;$('[data-range]').textContent=`${(page-1)*10+1}–${Math.min(page*10,filtered.length)} di ${filtered.length}`;$('[data-page]').textContent=`${page} / ${pages}`;$('[data-prev]').disabled=page===1;$('[data-next]').disabled=page===pages;
      $('[data-reset]').hidden=role==='all'&&status.value==='all'&&(view==='calendar'||period.value==='all')&&!search.value;list.hidden=view!=='list';calendar.hidden=view!=='calendar';syncURL();root.dispatchEvent(new Event('picus:appointments-filtered'));
    }
    const resetPage=()=>{page=1;render();};
    $$('[data-phase]').forEach(b=>b.addEventListener('click',()=>{phase=b.dataset.phase;status.value='all';resetPage();}));$$('button[data-role]').forEach(b=>b.addEventListener('click',()=>{role=b.dataset.role;resetPage();}));$$('[data-view]').forEach(b=>b.addEventListener('click',()=>{view=b.dataset.view;if(view==='list'&&status.value!=='all'&&(terminal.has(status.value)!==(phase==='history')))status.value='all';try{localStorage.setItem(storageKey,view);}catch(_){}render();}));
    [period,status].forEach(s=>s.addEventListener('change',resetPage));search.addEventListener('input',resetPage);$('[data-reset]').addEventListener('click',()=>{role='all';status.value='all';period.value='all';search.value='';resetPage();});$('[data-prev]').addEventListener('click',()=>{page--;render();});$('[data-next]').addEventListener('click',()=>{page++;render();});
    function field(dl,label,value){if(!value)return;const wrap=el('div');wrap.append(el('dt','',label),el('dd','',value));dl.append(wrap);return wrap.lastElementChild;}
    function open(r,from){if(!r)return;restore();current=r;const body=$('[data-drawer-body]');body.replaceChildren();$('#v3520-drawer-title').textContent=r.name;
      panel.setStatus(r.label,r.tone,roleLabel(r.kind));
      const dl=el('dl','v3520-facts');field(dl,'Data e ora',[dateFormat(r.date),times(r)].filter(Boolean).join(' · '));field(dl,'Modalità',r.mode);
      if(r.mode==='In presenza'){field(dl,'Luogo',[r.town,r.article.dataset.venue].filter(Boolean).join(' · '));const phone=r.article.dataset.phone,contact=r.article.dataset.contact,dd=field(dl,'Referente',contact||phone);if(phone&&dd){const clean=phone.replace(/[\s().-]/g,'');const a=el('a','',phone);if(/^\+?\d{3,20}$/.test(clean))a.href='tel:'+clean;if(!contact)dd.replaceChildren(a);else dd.append(document.createTextNode(' · '),a);}}
      if(r.mode==='Da remoto'){const original=r.article.querySelector('.g3-appointment-facts a[href]');if(original){try{const u=new URL(original.href,location.href);if(['https:','http:'].includes(u.protocol)){const dd=[...dl.querySelectorAll('dd')].find(x=>x.textContent==='Da remoto');if(!dd)throw Error('Modalità non disponibile');const a=el('a','', 'Apri videochiamata');a.href=u.href;a.target='_blank';a.rel='noopener noreferrer';dd.append(document.createTextNode(' · '),a);}}catch(_){}}}
      if(operator){const kind=r.article.querySelector('.v3521-appointment-kind > span');if(kind)field(dl,'Tipologia',kind.textContent.trim());const progress=r.article.querySelector('.v354-appointment-progress');if(progress)field(dl,'Avanzamento',progress.textContent.trim());}
      const dd=field(dl,'Codice richiesta',r.request?ref(r.request):'');if(dd){dd.title=r.request;panel.copy(dd,r.request);}body.append(dl);
      r.place = r.mode === 'In presenza' ? r.article.querySelector('[data-appt-place]') : null;
      if (r.place) {
        r.origin = r.place.parentElement;
        body.append(r.place);
      }
      // Move the existing authorized DOM, not a clone: form fields, CSRF, versions and actions stay intact.
      body.append(r.article);r.article.classList.add('v3520-in-drawer');r.article.querySelector('.g3-appointment-summary')?.setAttribute('hidden','');
      const signal=r.article.querySelector('details.g3-opt-signal');if(signal)signal.open=false;
      const link=r.article.querySelector('.g3-opt-appointment-actions a[href*="/opt/requests/"]');if(link)link.textContent='Vai alla richiesta';
      r.actions=r.article.querySelector('.g3-opt-appointment-actions');panel.actions.replaceChildren();if(r.actions){panel.actions.append(r.actions);panel.prepareActions();panel.actions.hidden=operator&&!r.actions.children.length;}else panel.actions.hidden=true;history.replaceState(null,'',urlFor(r));panel.open(from,r.row);
    }
    root.addEventListener('click',e=>{const a=e.target.closest('a[data-open-appointment]'),tr=e.target.closest('tr[data-appointment-key]');if(e.button!==0||e.ctrlKey||e.metaKey||e.shiftKey||e.altKey||(!a&&!tr))return;if(!a&&e.target.closest('a,button,input,select'))return;const r=map.get(a?.dataset.openAppointment||tr.dataset.appointmentKey);if(r){e.preventDefault();open(r,a||tr.querySelector('a'));}});
    groups.forEach(g=>g.hidden=true);$('[data-opt-controls]').hidden=false;root.dataset.ready='true';
    const id=qs.get('appointment')||(!qs.has('appointmentClosed')?qs.get('appointmentId'):null);let initial=id?records.find(r=>r.id===id&&(!qs.has('appointmentRole')||r.kind===qs.get('appointmentRole'))):records.find(r=>location.hash==='#'+r.article.id);
    if(initial){phase=initial.phase;if(role!=='all'&&role!==initial.kind)role=initial.kind;if(status.value!=='all'&&status.value!==initial.state)status.value='all';if(!baseMatch(initial)){period.value='all';search.value='';}const matches=records.filter(r=>baseMatch(r)&&(view==='calendar'||r.phase===phase)&&(status.value==='all'||r.state===status.value)).sort(compare);page=Math.floor(matches.indexOf(initial)/10)+1;}
    render();if(initial)open(initial,initial.row.querySelector('a'));
  }
  if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',init,{once:true});else init();
})();
