/* PICUS V35.15: client-side presentation over server-authorized rows. */
(() => {
  'use strict';
  function init() {
    const root = document.querySelector('[data-v3515-appointments]');
    if (!root || root.dataset.ready === 'true') return;
    root.dataset.ready = 'true';
    const $ = s => root.querySelector(s);
    const body = $('#g3-appointment-list');
    const rows = [...body.querySelectorAll('tr[data-row]')];
    const chips = [...root.querySelectorAll('button[data-status]')];
    const views = [...root.querySelectorAll('button[data-view]')];
    const period = $('[data-period]'), search = $('[data-search]');
    const calendar = $('[data-v352-calendar]'), list = $('[data-list-panel]');
    const size = 10;
    const periodKeys = [...period.options].map(o => o.value);
    const stateKeys = chips.map(b => b.dataset.status);
    const normalize = s => String(s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase('it-IT').trim();
    const dateKey = (d = new Date()) => {
      const p = Object.fromEntries(new Intl.DateTimeFormat('it-IT', {timeZone:'Europe/Rome',year:'numeric',month:'2-digit',day:'2-digit'}).formatToParts(d).map(x => [x.type,x.value]));
      return `${p.year}-${p.month}-${p.day}`;
    };
    const today = dateKey();
    const epoch = k => Date.parse(k + 'T00:00:00Z');
    const offset = (a,b) => Math.round((epoch(a)-epoch(b))/86400000);
    const day = new Date(epoch(today)).getUTCDay();
    const monday = new Date(epoch(today)-((day+6)%7)*86400000).toISOString().slice(0,10);
    const sunday = new Date(epoch(monday)+6*86400000).toISOString().slice(0,10);
    const rowData = new Map(rows.map((r,i) => [r, {index:i, date:r.dataset.appointmentDate || '', time:r.dataset.appointmentTime || '', status:r.dataset.appointmentStatus, text:normalize(r.textContent)}]));
    function relative(d) {const n=offset(d,today);return n===0?'Oggi':n===1?'Domani':n>1?`Tra ${n} giorni`:n===-1?'Ieri':`${-n} giorni fa`;}
    rows.forEach(r => {const target=r.querySelector('[data-relative]');if(target && rowData.get(r).date && !['CANCELLED','SUPERSEDED'].includes(rowData.get(r).status)) target.textContent=relative(rowData.get(r).date);});
    const query = new URLSearchParams(location.search);
    let status = stateKeys.includes(query.get('stato')) ? query.get('stato') : 'all';
    period.value = periodKeys.includes(query.get('periodo')) ? query.get('periodo') : 'all';
    search.value = query.get('cerca') || '';
    let order = ['asc','desc','operativo'].includes(query.get('ordine')) ? query.get('ordine') : 'operativo';
    let page = Math.max(1,Math.floor(Number(query.get('pagina')) || 1));
    let view='list';
    try {if(localStorage.getItem('picus:banco:appointments:view')==='calendar')view='calendar';}catch(_){}
    if(['list','calendar'].includes(query.get('vista')))view=query.get('vista');
    let filtered=[];
    const countText = n => `${n} ${n===1?'risultato':'risultati'}`;
    function periodMatch(d) {
      switch(period.value) {
        case 'undated': return !d;
        case 'upcoming': return !!d && d>=today;
        case 'today': return d===today;
        case 'week': return !!d && d>=monday && d<=sunday;
        case 'month': return !!d && d.slice(0,7)===today.slice(0,7);
        case 'past': return !!d && d<today;
        default: return true;
      }
    }
    function compare(a,b) {
      const x=rowData.get(a),y=rowData.get(b);
      if(!x.date || !y.date)return !x.date&&!y.date?x.index-y.index:!x.date?-1:1;
      const dateCmp=(x.date+'T'+x.time).localeCompare(y.date+'T'+y.time);
      if(order==='asc'||order==='desc')return (order==='asc'?dateCmp:-dateCmp)||x.index-y.index;
      const xPast=x.date<today, yPast=y.date<today;
      if(xPast!==yPast)return xPast?1:-1;
      return (xPast?-dateCmp:dateCmp)||x.index-y.index;
    }
    function persist() {
      const url=new URL(location.href);
      const values={stato:status==='all'?'':status,periodo:period.value==='all'?'':period.value,cerca:search.value.trim(),ordine:order==='operativo'?'':order,pagina:page===1?'':String(page),vista:view};
      Object.entries(values).forEach(([k,v])=>v?url.searchParams.set(k,v):url.searchParams.delete(k));
      try{history.replaceState(history.state,'',url);}catch(_){}
      try{sessionStorage.setItem('picus:banco:appointments:query',url.search);}catch(_){}
    }
    function render() {
      const term=normalize(search.value);
      const base=rows.filter(r=>{const d=rowData.get(r);return (view==='calendar'||periodMatch(d.date))&&(!term||d.text.includes(term));});
      chips.forEach(b=>{const k=b.dataset.status;const n=k==='all'?base.length:base.filter(r=>rowData.get(r).status===k).length;b.querySelector('[data-count]').textContent=n;b.dataset.zero=String(n===0);b.setAttribute('aria-pressed',String(k===status));});
      filtered=base.filter(r=>status==='all'||rowData.get(r).status===status).sort(compare);
      const set=new Set(filtered);
      // Calendar uses all matching dated rows, not just the visible table page.
      rows.forEach(r=>{r.dataset.v3515Filtered=String(set.has(r));r.hidden=true;});
      const pages=Math.max(1,Math.ceil(filtered.length/size));page=Math.min(pages,Math.max(1,page));
      const start=(page-1)*size,end=Math.min(start+size,filtered.length);
      filtered.forEach(r=>body.append(r));filtered.slice(start,end).forEach(r=>r.hidden=false);
      $('#g3-appointment-count').textContent=countText(filtered.length);
      $('[data-range]').textContent=filtered.length?`${start+1}–${end} di ${filtered.length} risultati`:'0 risultati';
      $('[data-page]').textContent=`${page} / ${pages}`;
      $('[data-prev]').disabled=page===1;$('[data-next]').disabled=page===pages;
      $('[data-reset]').hidden=status==='all'&&(view==='calendar'||period.value==='all')&&!search.value.trim();
      period.closest('label').hidden=view==='calendar';$('[data-period-help]').hidden=view==='calendar'||period.value==='all'||period.value==='undated';
      $('#g3-appointment-empty').hidden=filtered.length!==0;
      $('#g3-appointment-empty').textContent=rows.length===0?'Nessun appuntamento o richiesta da programmare.':'Nessun risultato con i filtri selezionati.';
      $('[data-date-head]').setAttribute('aria-sort',order==='asc'?'ascending':order==='desc'?'descending':'other');
      $('[data-sort-icon]').textContent=order==='asc'?'↑':order==='desc'?'↓':'↕';
      $('[data-sort]').title=order==='operativo'?'Ordine operativo: senza data, prossimi, passati':'Ordina per data e ora';
      views.forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.view===view)));
      list.hidden=view!=='list';calendar.hidden=view!=='calendar';
      const undated=filtered.filter(r=>!rowData.get(r).date).length;
      const note=$('[data-calendar-note]');note.hidden=view!=='calendar'||!undated;
      note.textContent=`${undated} ${undated===1?'richiesta da programmare non ha ancora una data':'richieste da programmare non hanno ancora una data'}. Apri la vista Lista per gestirle.`;
      persist();root.dispatchEvent(new CustomEvent('picus:appointments-filtered'));
    }
    const resetPage=()=>{page=1;render();};
    chips.forEach(b=>b.addEventListener('click',()=>{status=b.dataset.status;resetPage();}));
    period.addEventListener('change',resetPage);search.addEventListener('input',resetPage);
    $('[data-reset]').addEventListener('click',()=>{status='all';period.value='all';search.value='';resetPage();search.focus();});
    $('[data-sort]').addEventListener('click',()=>{order=order==='asc'?'desc':'asc';resetPage();});
    $('[data-prev]').addEventListener('click',()=>{page--;render();});$('[data-next]').addEventListener('click',()=>{page++;render();});
    function changeView(next){view=next;try{localStorage.setItem('picus:banco:appointments:view',view);}catch(_){}render();}
    views.forEach(b=>b.addEventListener('click',()=>changeView(b.dataset.view)));
    root.addEventListener('picus:appointments-show-row',e=>{const row=e.detail;const index=filtered.indexOf(row);if(index<0)return;page=Math.floor(index/size)+1;changeView('list');row.querySelector('a')?.focus({preventScroll:true});row.scrollIntoView({block:'nearest'});});
    body.addEventListener('click',e=>{if(e.defaultPrevented||e.button!==0||e.ctrlKey||e.metaKey||e.shiftKey||e.altKey||e.target.closest('a,button,input,select,label')||getSelection()?.toString())return;const r=e.target.closest('tr[data-row]');const link=r?.querySelector('a[data-v3515-detail]');if(link)link.click();});
    $('[data-sort]').hidden=false;$('[data-static-date]').hidden=true;$('.v3515-controls').hidden=false;$('.v3515-pagination').hidden=false;
    render();
  }
  if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',init,{once:true});else init();
})();
