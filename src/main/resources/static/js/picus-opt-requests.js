/* Filter only the current OPT's server-rendered rows. */
document.addEventListener('DOMContentLoaded',()=>{
 const search=document.getElementById('searchRequests'), status=document.getElementById('statusFilter'), measure=document.getElementById('measureFilter'), reset=document.getElementById('resetFilters'), empty=document.getElementById('emptyState'), count=document.getElementById('resultCount');
 if(!search||!status||!measure||!reset||!empty||!count)return;
 const rows=[...document.querySelectorAll('#requestsBody .request-row')], cards=new Map([...document.querySelectorAll('#mobileCards .request-card')].map(c=>[c.dataset.id,c]));
  const normalizeSearch = value => String(value || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase('it');
  const initialStatus = new URLSearchParams(location.search).get('g3Status');
  if ([...status.options].some(o => o.value === initialStatus)) status.value = initialStatus;
  const shortcuts = document.createElement('div');
  shortcuts.className = 'v355-quick-filters'; shortcuts.setAttribute('role','group');
  shortcuts.setAttribute('aria-label','Filtri rapidi per stato');
  const shortcutButtons = new Map();
  for (const option of status.options) {
    const n = rows.filter(r => option.value === 'all' || r.dataset.status === option.value || (option.value === 'programmazione' && ['DA_VALUTARE','IN_ELABORAZIONE'].includes(r.dataset.status))).length;
    const button = document.createElement('button'); button.type = 'button';
    const label = document.createElement('span'); label.textContent = option.value === 'all' ? 'Tutte' : option.textContent.trim();
    const badge = document.createElement('span'); badge.className = 'v355-filter-count'; badge.textContent = String(n);
    button.append(label,badge); button.setAttribute('aria-pressed','false');
    button.addEventListener('click',()=>{ status.value=option.value; status.dispatchEvent(new Event('change',{bubbles:true})); });
    shortcutButtons.set(option.value,button); shortcuts.append(button);
  }
  const toolbar = search.closest('[role="search"]');
  if (toolbar) toolbar.before(shortcuts);
  const syncShortcuts = () => shortcutButtons.forEach((button,value)=>button.setAttribute('aria-pressed',String(status.value===value)));
 const update=()=>{syncShortcuts();let n=0;const q=normalizeSearch(search.value.trim());for(const r of rows){const show=(!q||normalizeSearch(r.dataset.search).includes(q))&&(status.value==='all'||r.dataset.status===status.value||status.value==='programmazione'&&['DA_VALUTARE','IN_ELABORAZIONE'].includes(r.dataset.status))&&(!measure.value||measure.value===r.dataset.measure);r.hidden=!show;const card=cards.get(r.dataset.id);if(card)card.hidden=!show;if(show)n++;}count.textContent=`${n} di ${rows.length} richieste`;empty.hidden=n!==0;const wrap=document.querySelector('.g3-requests-panel .table-wrap');if(wrap)wrap.hidden=n===0;};
 search.addEventListener('input',update);status.addEventListener('change',update);measure.addEventListener('change',update);reset.addEventListener('click',()=>{search.value='';status.value='all';measure.value='';update();search.focus();});update();
});