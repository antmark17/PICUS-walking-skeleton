/* V35.19: only the authenticated OPT's rendered requests. */
document.addEventListener('DOMContentLoaded', () => {
 'use strict';
 const search=document.getElementById('searchRequests'), status=document.getElementById('statusFilter'), measure=document.getElementById('measureFilter');
 if(!search||!status||!measure)return;
 const rows=[...document.querySelectorAll('#requestsBody .request-row')], body=document.getElementById('requestsBody'), params=new URLSearchParams(location.search);
 const norm=v=>String(v||'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLocaleLowerCase('it');
 const date=row=>{const m=row.querySelector('[data-opt-date]').textContent.match(/(\d{2})\/(\d{2})\/(\d{4}),?\s*(\d{2}):(\d{2})/);return m?Number(m[3]+m[2]+m[1]+m[4]+m[5]):0;};
 const previous=document.getElementById('optPreviousPage'),next=document.getElementById('optNextPage'),sort=document.getElementById('optSortDate');
 let page=Math.max(1,Number.parseInt(params.get('page'),10)||1), ascending=params.get('sort')==='oldest';
 search.value=params.get('q')||'';
 if([...status.options].some(o=>o.value===params.get('g3Status')))status.value=params.get('g3Status');
 if([...measure.options].some(o=>o.value===params.get('measure')))measure.value=params.get('measure');
 const matchStatus=r=>status.value==='all'||r.dataset.status===status.value||(status.value==='programmazione'&&['DA_VALUTARE','IN_ELABORAZIONE'].includes(r.dataset.status))||(status.value==='closed'&&['ANNULLATA','RIFIUTATA'].includes(r.dataset.status));
 const tabs=document.getElementById('optStatusTabs');
 const definitions=[['all','Tutte'],['programmazione','In corso'],['COMPLETATA','Completate'],['ANNULLATA','Annullate'],['RIFIUTATA','Rifiutate']];
 const buttons=new Map();
 if(tabs){
  // Retain legacy URL filters, even when not part of the five common choices.
  for(const [value,label] of [...definitions,...[...status.options].filter(o=>!definitions.some(d=>d[0]===o.value)).map(o=>[o.value,o.textContent])]){
   const b=document.createElement('button');b.type='button';b.dataset.filter=value;b.textContent=label;b.setAttribute('aria-pressed','false');
   const count=document.createElement('span');count.className='v3519-filter-count';b.append(count);tabs.append(b);buttons.set(value,{b,count,standard:definitions.some(d=>d[0]===value)});
   b.addEventListener('click',()=>{status.value=value;page=1;update();});
  }
  tabs.hidden=false;status.closest('label').hidden=true;
 }
 function update(){
  const q=norm(search.value.trim()),ordered=[...rows].sort((a,b)=>(date(a)-date(b))*(ascending?1:-1)),filtered=ordered.filter(r=>(!q||norm(r.dataset.search).includes(q))&&matchStatus(r)&&(!measure.value||measure.value===r.dataset.measure));
  if(tabs){const matching=ordered.filter(r=>(!q||norm(r.dataset.search).includes(q))&&(!measure.value||measure.value===r.dataset.measure));for(const [value,{b,count,standard}] of buttons){b.hidden=!standard&&status.value!==value;b.setAttribute('aria-pressed',String(status.value===value));count.textContent=matching.filter(r=>value==='all'||r.dataset.status===value||(value==='programmazione'&&['DA_VALUTARE','IN_ELABORAZIONE'].includes(r.dataset.status))||(value==='closed'&&['ANNULLATA','RIFIUTATA'].includes(r.dataset.status))).length;}}
  const pages=Math.max(1,Math.ceil(filtered.length/10));page=Math.min(page,pages);
  rows.forEach(r=>r.hidden=true);ordered.forEach(r=>body.append(r));filtered.slice((page-1)*10,page*10).forEach(r=>r.hidden=false);
  document.getElementById('resultCount').textContent=`${filtered.length} di ${rows.length} richieste`;
  document.getElementById('emptyState').hidden=filtered.length!==0;
  const wrap=document.querySelector('.v3519-scroll');if(wrap)wrap.hidden=filtered.length===0;
  document.getElementById('optRangeCount').textContent=filtered.length?`${(page-1)*10+1}–${Math.min(page*10,filtered.length)} di ${filtered.length} richieste`:'0 richieste';
  document.getElementById('optPageNumber').textContent=`${page} / ${pages}`;previous.disabled=page<=1;next.disabled=page>=pages;
  if(sort){sort.closest('th').setAttribute('aria-sort',ascending?'ascending':'descending');sort.querySelector('span').textContent=ascending?'↑':'↓';}
  const query=new URLSearchParams();if(search.value.trim())query.set('q',search.value.trim());if(status.value!=='all')query.set('g3Status',status.value);if(measure.value)query.set('measure',measure.value);if(ascending)query.set('sort','oldest');if(page>1)query.set('page',page);
  const url=location.pathname+(query.size?'?'+query:'');history.replaceState(null,'',url);try{sessionStorage.setItem('picus.opt.requests',url);}catch{}
 }
 [search,status,measure].forEach(el=>el.addEventListener(el===search?'input':'change',()=>{page=1;update();}));
 document.getElementById('resetFilters').addEventListener('click',()=>{search.value='';status.value='all';measure.value='';page=1;ascending=false;update();search.focus();});
 previous.addEventListener('click',()=>{page--;update();});next.addEventListener('click',()=>{page++;update();});sort?.addEventListener('click',()=>{ascending=!ascending;page=1;update();});
 rows.forEach(row=>row.addEventListener('click',e=>{if(e.button!==0||e.ctrlKey||e.metaKey||e.shiftKey||e.altKey||e.target.closest('a,button,input,select')||window.getSelection()?.toString())return;const link=row.querySelector('a');if(link)location.assign(link.href);}));
 update();
});
