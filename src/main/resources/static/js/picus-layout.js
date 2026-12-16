/* Native form values/CSRF are retained. Radix-like behavior on existing HTML. */
'use strict';
(() => {
  const reduce=()=>matchMedia('(prefers-reduced-motion: reduce)').matches;
  const timers=new WeakMap();
  function closeDialog(dialog){
    if(!dialog?.open || dialog.hasAttribute('data-closing'))return;
    if(reduce()){dialog.close();return;}
    dialog.setAttribute('data-closing','');
    const finish=()=>{clearTimeout(timers.get(dialog));dialog.removeEventListener('animationend',end);dialog.close();dialog.removeAttribute('data-closing');};
    const end=e=>{if(e.target===dialog && ['g3-dialog-exit','g3-request-mobile-exit'].includes(e.animationName) && !e.pseudoElement)finish();};
    dialog.addEventListener('animationend',end);timers.set(dialog,setTimeout(finish,140));
  }
  window.PicusMotion={closeDialog};
  const svg=d=>{const el=document.createElementNS('http://www.w3.org/2000/svg','svg');el.setAttribute('viewBox','0 0 24 24');el.setAttribute('aria-hidden','true');el.setAttribute('fill','none');el.setAttribute('stroke','currentColor');el.setAttribute('stroke-width','2');el.setAttribute('stroke-linecap','round');el.setAttribute('stroke-linejoin','round');const p=document.createElementNS(el.namespaceURI,'path');p.setAttribute('d',d);el.append(p);return el;};
  window.addEventListener('load',()=>{
    document.querySelectorAll('[data-proposal-inbox]').forEach(inbox=>{
      const filters=inbox.querySelector('[data-proposal-filters]');
      const cards=[...inbox.querySelectorAll('[data-proposal-status]')];
      if(!filters||!cards.length)return;
      const opt=!!inbox.closest('.v3519c-proposals');
      const matches=(card,key)=>key==='all'||(key==='history'? !['PENDING','ACCEPTED'].includes(card.dataset.proposalStatus):card.dataset.proposalStatus===key);
      // Stable partition: pending first, original ordering within each group.
      [...cards.filter(c=>matches(c,'PENDING')),...cards.filter(c=>!matches(c,'PENDING'))].forEach(c=>inbox.append(c));
      const empty=inbox.querySelector('[data-proposal-empty]');
      const buttons=[...filters.querySelectorAll('[data-proposal-filter]')];
      buttons.forEach(button=>{
        const key=button.dataset.proposalFilter;
        const count=cards.filter(c=>matches(c,key)).length;
        if(opt){const badge=document.createElement('span');badge.className='v3519-filter-count';badge.textContent=String(count);button.append(badge);button.dataset.zero=String(count===0);}else button.textContent+=` (${count})`;
        button.addEventListener('click',()=>{
          buttons.forEach(b=>b.setAttribute('aria-pressed',String(b===button)));
          let visible=0;cards.forEach(c=>{c.hidden=!matches(c,key);if(!c.hidden)visible++;});
          if(empty)empty.hidden=visible!==0;
          if(opt){const url=new URL(location.href);if(key==='all')url.searchParams.delete('filter');else url.searchParams.set('filter',key);history.replaceState(null,'',url.pathname+url.search+url.hash);}
        });
      });
      filters.hidden=false;
      if(opt){const key=new URLSearchParams(location.search).get('filter');buttons.find(b=>b.dataset.proposalFilter===key)?.click();}
    });
    const dialogs=document.querySelectorAll('dialog.g3-modal,dialog.confirmation-dialog');
    dialogs.forEach(dialog=>{
      dialog.addEventListener('cancel',e=>{e.preventDefault();closeDialog(dialog);});
      dialog.addEventListener('click',e=>{if(e.target!==dialog)return;const r=dialog.getBoundingClientRect();if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)closeDialog(dialog);});
      dialog.addEventListener('close',()=>{dialog.removeAttribute('data-closing');if(opened?.root.closest('dialog')===dialog)opened.close();});
    });
    document.querySelectorAll('[data-open-dialog]').forEach(button=>{
      const dialog=document.getElementById(button.dataset.openDialog);if(!dialog?.showModal)return;
      button.setAttribute('aria-haspopup','dialog');
      button.addEventListener('click',()=>{if(!dialog.open){dialog.showModal();const first=dialog.querySelector('input:not([type=hidden]):not([type=checkbox]):not(:disabled), textarea:not(:disabled), select:not(:disabled)');if(first){(enhanced.get(first)?.trigger||first).focus({preventScroll:true});}}});
      dialog.addEventListener('close',()=>{if(document.contains(button))button.focus({preventScroll:true});});
    });
    document.querySelectorAll('[data-close-dialog]').forEach(button=>button.addEventListener('click',()=>closeDialog(button.closest('dialog'))));
    document.querySelectorAll('[data-filter-list]').forEach(input=>{
      const list=document.getElementById(input.dataset.filterList);if(!list)return;
      input.addEventListener('input',()=>{const q=input.value.trim().toLocaleLowerCase('it');let count=0;list.querySelectorAll('[data-filter-row]').forEach(row=>{row.hidden=!row.textContent.toLocaleLowerCase('it').includes(q);if(!row.hidden)count++;});const empty=list.querySelector('[data-filter-empty]');if(empty)empty.hidden=count!==0;});
    });
    // Native select is the single source of truth. No duplicate names, no synthetic form submission.
    const enhanced=new Map();let opened=null;let seq=0;
    function enhance(select){
      if(select.hasAttribute('data-native-select')||enhanced.has(select)||select.multiple||select.size>1||select.querySelector('optgroup')||select.closest('template')||select.hidden)return;
      const root=document.createElement('span');root.className='g3-select';
      const trigger=document.createElement('button');trigger.type='button';trigger.className='g3-select-trigger';trigger.setAttribute('role','combobox');trigger.setAttribute('aria-haspopup','listbox');trigger.setAttribute('aria-expanded','false');
      const labelEl=select.labels?.[0];const labelText=labelEl?[...labelEl.childNodes].filter(n=>n.nodeType===3||(n.nodeType===1&&n.classList.contains('sr-only'))).map(n=>n.textContent).join(' ').trim():'';
      const label=select.getAttribute('aria-label')||labelText||select.name||'Seleziona';
      const value=document.createElement('span');trigger.append(value,svg('m6 9 6 6 6-6'));
      const list=document.createElement('span');list.className='g3-select-list';list.id='g3-v5-list-'+(++seq);list.setAttribute('role','listbox');list.setAttribute('aria-label',label);list.hidden=true;trigger.setAttribute('aria-controls',list.id);
      // A manual popover avoids overflow clipping in tables and dialogs; fixed fallback for older browsers.
      const topLayer=typeof list.showPopover==='function';if(topLayer)list.setAttribute('popover','manual');
      const error=document.createElement('span');error.className='g3-select-error';error.setAttribute('role','alert');error.hidden=true;
      select.after(root);root.append(trigger,list,error);select.hidden=true;select.setAttribute('aria-hidden','true');select.tabIndex=-1;
      const sync=()=>{value.textContent=select.selectedOptions[0]?.textContent||'Seleziona';trigger.setAttribute('aria-label',`${label}: ${value.textContent}`);trigger.setAttribute('aria-required',String(select.required));trigger.disabled=select.matches(':disabled');if(select.validity.valid){error.hidden=true;trigger.removeAttribute('aria-invalid');}};
      const close=(focus=false)=>{if(list.hidden)return;if(topLayer&&list.matches(':popover-open'))list.hidePopover();list.hidden=true;trigger.setAttribute('aria-expanded','false');if(opened?.root===root)opened=null;if(focus&&trigger.isConnected)trigger.focus({preventScroll:true});};
      const choose=i=>{select.selectedIndex=i;select.dispatchEvent(new Event('input',{bubbles:true}));select.dispatchEvent(new Event('change',{bubbles:true}));sync();close(true);};
      const options=()=>[...list.querySelectorAll('[role=option]:not([aria-disabled=true])')];
      function position(selected){const rect=trigger.getBoundingClientRect();const width=Math.min(Math.max(rect.width,144),innerWidth-16);list.style.width=width+'px';list.style.left=Math.max(8,Math.min(rect.left,innerWidth-width-8))+'px';list.style.maxHeight=Math.max(28,innerHeight-16)+'px';const offset=selected?selected.offsetTop:4;const h=list.getBoundingClientRect().height;const ideal=rect.top+(rect.height-(selected?.offsetHeight||28))/2-offset;list.style.top=Math.max(8,Math.min(ideal,innerHeight-h-8))+'px';if(selected)selected.scrollIntoView({block:'nearest'});}
      const open=()=>{if(trigger.disabled)return;if(opened)opened.close();sync();list.replaceChildren();[...select.options].forEach((option,i)=>{if(option.hidden)return;const item=document.createElement('span');item.className='g3-select-option';item.setAttribute('role','option');item.tabIndex=-1;item.dataset.index=i;item.setAttribute('aria-selected',String(i===select.selectedIndex));if(option.disabled)item.setAttribute('aria-disabled','true');item.append(document.createTextNode(option.textContent),svg('m5 12 4 4L19 6'));item.addEventListener('pointermove',()=>{if(!option.disabled&&document.activeElement!==item)item.focus({preventScroll:true});});item.addEventListener('click',()=>{if(!option.disabled)choose(i);});list.append(item);});list.hidden=false;if(topLayer)list.showPopover();trigger.setAttribute('aria-expanded','true');opened={root,close};const selected=options().find(o=>o.dataset.index===String(select.selectedIndex))||options()[0];position(selected);selected?.focus({preventScroll:true});};
      trigger.addEventListener('click',()=>list.hidden?open():close(true));trigger.addEventListener('keydown',e=>{if(['ArrowDown','ArrowUp'].includes(e.key)){e.preventDefault();open();}});
      list.addEventListener('keydown',e=>{const a=options(),i=a.indexOf(document.activeElement);let next;if(e.key==='Escape'){e.preventDefault();e.stopPropagation();close(true);return;}if(e.key==='Tab'){close(true);return;}if(e.key==='Enter'||e.key===' '){e.preventDefault();if(i>=0)choose(Number(a[i].dataset.index));return;}if(e.key==='ArrowDown')next=Math.min(i+1,a.length-1);else if(e.key==='ArrowUp')next=Math.max(i-1,0);else if(e.key==='Home')next=0;else if(e.key==='End')next=a.length-1;else if(e.key.length===1){const candidate=a.findIndex(o=>o.textContent.trim().toLocaleLowerCase('it').startsWith(e.key.toLocaleLowerCase('it')));if(candidate>=0)next=candidate;}if(next!==undefined){e.preventDefault();a[next]?.focus();}});
      root.addEventListener('focusout',()=>setTimeout(()=>{if(!root.contains(document.activeElement))close();},0));
      select.addEventListener('change',sync);select.form?.addEventListener('reset',()=>setTimeout(sync,0));
      select.addEventListener('invalid',e=>{e.preventDefault();error.textContent=select.validationMessage;error.hidden=false;trigger.setAttribute('aria-invalid','true');trigger.focus({preventScroll:true});trigger.scrollIntoView({block:'nearest'});});
      enhanced.set(select,{root,trigger,sync,close});sync();
    }
    function scan(){for(const [select,instance] of enhanced){if(!select.isConnected){instance.close();enhanced.delete(select);}else instance.sync();}document.querySelectorAll('main select').forEach(enhance);}
    scan();
    // Dynamic weekly availability and manual report rows can create new selects after load.
    let queued=false;const schedule=()=>{if(queued)return;queued=true;queueMicrotask(()=>{queued=false;scan();});};
    new MutationObserver(records=>{if(records.some(r=>r.type==='attributes'&&r.target.matches('select,fieldset,option')||r.type==='childList'&&([...r.addedNodes,...r.removedNodes].some(n=>n.nodeType===1&&(n.matches('select,option')||n.querySelector('select'))))))schedule();}).observe(document.querySelector('main')||document.body,{childList:true,subtree:true,attributes:true,attributeFilter:['disabled','required','selected']});
    document.addEventListener('pointerdown',e=>{if(opened&&!opened.root.contains(e.target))opened.close();},true);
    window.addEventListener('resize',()=>opened?.close());
    ['bancoResetFilters','resetFilters'].forEach(id=>document.getElementById(id)?.addEventListener('click',()=>enhanced.forEach(e=>e.sync())));
  });
})();
;
/* Layout condiviso PICUS: solo navigazione, nessun dato di richiesta nel browser. */
(() => {
  'use strict';
  function init() {
    const menuButton = document.getElementById('openMenu');
    const sidebar = document.getElementById('sidebar');
    const backdrop = document.getElementById('menuBackdrop');
    const collapseButton = document.getElementById('collapseMenu');
    const shell = document.getElementById('appShell');
    if (!menuButton || !sidebar || !backdrop || !collapseButton || !shell) return;

    const mobileMedia = window.matchMedia('(max-width: 767px)');
    const background = [...document.querySelectorAll('.skip-link, .app-inset > :not(.topbar), .topbar > :not(#openMenu)')];
    const previousInert = new Map();
    function toggleMobileMenu(open) {
      if (!mobileMedia.matches) open = false;
      background.forEach(element => {
        if (open && !previousInert.has(element)) previousInert.set(element, element.inert);
        if (open) element.inert = true;
        else if (previousInert.has(element)) element.inert = previousInert.get(element);
      });
      if (!open) previousInert.clear();
      sidebar.classList.toggle('is-open', open);
      sidebar.inert = mobileMedia.matches && !open;
      backdrop.hidden = !open;
      menuButton.setAttribute('aria-expanded', String(open));
      menuButton.setAttribute('aria-label', open ? 'Chiudi menu' : 'Apri menu');
      menuButton.title = open ? 'Chiudi menu' : 'Apri menu';
      menuButton.classList.toggle('is-active', open);
      document.body.style.overflow = open ? 'hidden' : '';
      if (open) sidebar.querySelector('a, button')?.focus();
      else if (mobileMedia.matches) menuButton.focus();
    }
    menuButton.addEventListener('click', () => toggleMobileMenu(!sidebar.classList.contains('is-open')));
    backdrop.addEventListener('click', () => toggleMobileMenu(false));
    document.addEventListener('keydown', e => {
      if (e.key === 'Escape' && sidebar.classList.contains('is-open')) toggleMobileMenu(false);
    });
    sidebar.inert = mobileMedia.matches;
    mobileMedia.addEventListener('change', () => toggleMobileMenu(false));
    collapseButton.addEventListener('click', () => {
      const collapsed = shell.classList.toggle('is-collapsed');
      collapseButton.setAttribute('aria-expanded', String(!collapsed));
      collapseButton.setAttribute('aria-label', collapsed ? 'Espandi menu laterale' : 'Comprimi menu laterale');
    });
  }
  // Reperibilita: scegliere un giorno nel calendario compila il form, senza digitare la data.
  document.addEventListener('click', e => {
    const add = e.target.closest('[data-duty-add]');
    const date = add && document.querySelector('.duty-panel form input[name="date"]');
    if (!date) return;
    date.value = add.dataset.date;
    date.closest('form').scrollIntoView({ block: 'nearest' });
    date.form.querySelector('input[name="start"]').focus();
  });
  document.addEventListener('DOMContentLoaded', init);
})();
