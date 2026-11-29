'use strict';
window.addEventListener('load', () => {
  const svg = (d) => {const e=document.createElementNS('http://www.w3.org/2000/svg','svg');e.setAttribute('viewBox','0 0 24 24');e.setAttribute('aria-hidden','true');const p=document.createElementNS(e.namespaceURI,'path');p.setAttribute('d',d);e.append(p);return e;};
  document.querySelectorAll('[data-open-dialog]').forEach(button => {
    const dialog=document.getElementById(button.dataset.openDialog);
    if (!dialog || typeof dialog.showModal!=='function') return;
    button.setAttribute('aria-haspopup','dialog');
    button.addEventListener('click',()=>{if(!dialog.open)dialog.showModal();});
    dialog.addEventListener('close',()=>button.focus());
  });
  document.querySelectorAll('[data-close-dialog]').forEach(button=>button.addEventListener('click',()=>button.closest('dialog')?.close()));
  document.querySelectorAll('dialog.g3-modal').forEach(dialog=>dialog.addEventListener('click',event=>{if(event.target===dialog){const r=dialog.getBoundingClientRect();if(event.clientX<r.left||event.clientX>r.right||event.clientY<r.top||event.clientY>r.bottom)dialog.close();}}));
  document.querySelectorAll('[data-filter-list]').forEach(input=>{
    const list=document.getElementById(input.dataset.filterList);if(!list)return;
    input.addEventListener('input',()=>{const q=input.value.trim().toLocaleLowerCase('it');let count=0;list.querySelectorAll('[data-filter-row]').forEach(row=>{row.hidden=!row.textContent.toLocaleLowerCase('it').includes(q);if(!row.hidden)count++;});const empty=list.querySelector('[data-filter-empty]');if(empty)empty.hidden=count!==0;});
  });
  // Enhance only Banco request filters and report filters for this verified increment.
  const selects=[...document.querySelectorAll('.g3-requests-panel select,.g3-report-filters select')].filter(s=>!s.multiple && s.size<=1 && !s.querySelector('optgroup'));
  const refreshers=[];let opened=null;
  selects.forEach((select,index)=>{
    const root=document.createElement('span');root.className='g3-select';
    const trigger=document.createElement('button');trigger.type='button';trigger.className='g3-select-trigger';trigger.setAttribute('aria-haspopup','listbox');trigger.setAttribute('aria-expanded','false');
    const labelEl=select.labels?.[0]; const labelText=labelEl ? [...labelEl.childNodes].filter(n=>n.nodeType===3 || (n.nodeType===1 && n.classList.contains('sr-only'))).map(n=>n.textContent).join(' ').trim() : '';
    const label=select.getAttribute('aria-label')||labelText||select.name||'Seleziona';
    const value=document.createElement('span');trigger.append(value,svg('m6 9 6 6 6-6'));
    const list=document.createElement('span');list.className='g3-select-list';list.id='g3-select-list-'+index;list.setAttribute('role','listbox');list.setAttribute('aria-label',label);list.hidden=true;trigger.setAttribute('aria-controls',list.id);
    const error=document.createElement('span');error.className='g3-select-error';error.setAttribute('role','alert');error.hidden=true;
    select.after(root);root.append(trigger,list,error);select.hidden=true;select.setAttribute('aria-hidden','true');select.tabIndex=-1;
    const sync=()=>{value.textContent=select.selectedOptions[0]?.textContent||'Seleziona';trigger.setAttribute('aria-label',`${label}: ${value.textContent}`);trigger.disabled=select.matches(':disabled');if(select.validity.valid)error.hidden=true;};
    const close=(focus=false)=>{list.hidden=true;trigger.setAttribute('aria-expanded','false');if(opened===close)opened=null;if(focus)trigger.focus();};
    const choose=i=>{select.selectedIndex=i;select.dispatchEvent(new Event('input',{bubbles:true}));select.dispatchEvent(new Event('change',{bubbles:true}));sync();close(true);};
    const options=()=>[...list.querySelectorAll('[role=option]:not([aria-disabled=true])')];
    const open=()=>{if(trigger.disabled)return;if(opened)opened();sync();list.replaceChildren();[...select.options].forEach((option,i)=>{if(option.hidden)return;const item=document.createElement('span');item.className='g3-select-option';item.setAttribute('role','option');item.tabIndex=-1;item.dataset.index=i;item.setAttribute('aria-selected',String(i===select.selectedIndex));if(option.disabled)item.setAttribute('aria-disabled','true');item.append(document.createTextNode(option.textContent),svg('m5 12 4 4L19 6'));item.addEventListener('click',()=>{if(!option.disabled)choose(i);});list.append(item);});list.hidden=false;list.classList.toggle('above',innerHeight-trigger.getBoundingClientRect().bottom<Math.min(list.scrollHeight,240)&&trigger.getBoundingClientRect().top>240);trigger.setAttribute('aria-expanded','true');opened=close;(options().find(o=>o.dataset.index===String(select.selectedIndex))||options()[0])?.focus();};
    trigger.addEventListener('click',()=>list.hidden?open():close(true));trigger.addEventListener('keydown',e=>{if(['ArrowDown','ArrowUp'].includes(e.key)){e.preventDefault();open();}});
    list.addEventListener('keydown',e=>{const a=options(),i=a.indexOf(document.activeElement);let next;if(e.key==='Escape'){e.preventDefault();e.stopPropagation();close(true);return;}if(e.key==='Tab'){close(true);return;}if(e.key==='Enter'||e.key===' '){e.preventDefault();if(i>=0)choose(Number(a[i].dataset.index));return;}if(e.key==='ArrowDown')next=Math.min(i+1,a.length-1);else if(e.key==='ArrowUp')next=Math.max(i-1,0);else if(e.key==='Home')next=0;else if(e.key==='End')next=a.length-1;else if(e.key.length===1){const candidate=a.findIndex(o=>o.textContent.trim().toLowerCase().startsWith(e.key.toLowerCase()));if(candidate>=0)next=candidate;}if(next!==undefined){e.preventDefault();a[next]?.focus();}});
    root.addEventListener('focusout',()=>setTimeout(()=>{if(!root.contains(document.activeElement))close();},0));
    document.addEventListener('pointerdown',e=>{if(!root.contains(e.target))close();});
    select.addEventListener('change',sync);select.form?.addEventListener('reset',()=>setTimeout(sync,0));
    select.addEventListener('invalid',e=>{e.preventDefault();error.textContent=select.validationMessage;error.hidden=false;trigger.focus();});
    refreshers.push(sync);sync();
  });
  document.getElementById('bancoResetFilters')?.addEventListener('click',()=>refreshers.forEach(fn=>fn()));
});
