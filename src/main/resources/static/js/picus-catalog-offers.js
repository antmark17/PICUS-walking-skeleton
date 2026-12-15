/* Catalogo e offerte: filtri, dettaglio contestuale e disponibilità settimanali. */
document.addEventListener('DOMContentLoaded', () => {
  const root = document.querySelector('.v363-catalog');
  if (!root) return;

  function enhanceRegister(collection, rows) {
    if (!rows.length || collection.classList.contains('v363-detail') || !rows.every(row => row.querySelector('[data-offer-select]'))) return () => {};
    collection.classList.add('v363b-compact');
    if (!collection.hasAttribute('data-offer-review')) return () => {};
    const list = collection.querySelector('.g3-offers-list');
    if (!list) return () => {};
    const wide = window.matchMedia('(min-width: 1180px)');
    const workspace = document.createElement('div');
    workspace.className = 'v363b-workspace';
    list.before(workspace);
    workspace.append(list);
    const pane = document.createElement('section');
    pane.className = 'v363b-pane';
    pane.setAttribute('aria-label', 'Dettaglio offerta selezionata');
    pane.tabIndex = -1;
    const heading = document.createElement('div');
    heading.className = 'v363b-pane-heading';
    const label = document.createElement('span');
    label.textContent = 'Dettaglio offerta';
    const close = document.createElement('button');
    close.type = 'button'; close.className = 'v363b-icon-button';
    close.setAttribute('aria-label', 'Chiudi dettaglio');
    close.innerHTML = '<svg aria-hidden="true" viewBox="0 0 24 24"><path d="m6 6 12 12M18 6 6 18"/></svg>';
    heading.append(label, close);
    const placeholder = document.createElement('p');
    placeholder.className = 'v363b-placeholder';
    placeholder.textContent = 'Seleziona un’offerta dalla lista per consultare i dati e le azioni disponibili.';
    pane.append(heading, placeholder);
    workspace.append(pane);
    let selected = null;
    let body = null;
    const clear = (focus = false) => {
      const previous = selected;
      if (body && previous) previous.append(body);
      if (previous) previous.querySelector('[data-offer-select]').removeAttribute('aria-current');
      selected = null; body = null;
      placeholder.hidden = false; close.hidden = true;
      if (focus && previous && !previous.hidden) previous.querySelector('[data-offer-select]').focus();
    };
    const select = row => {
      if (selected === row) return;
      clear();
      body = row.querySelector('.v363b-offer-body');
      if (!body) return;
      selected = row;
      row.querySelector('[data-offer-select]').setAttribute('aria-current', 'true');
      pane.append(body);
      placeholder.hidden = true; close.hidden = false;
      // Do not move focus on selection: keyboard users can continue through the list.
    };
    close.addEventListener('click', () => clear(true));
    rows.forEach(row => row.querySelector('[data-offer-select]').addEventListener('click', event => {
      if (!wide.matches || event.ctrlKey || event.metaKey || event.shiftKey || event.altKey || event.button !== 0) return;
      event.preventDefault(); select(row);
      if (event.detail === 0) pane.focus();
    }));
    wide.addEventListener('change', () => { if (!wide.matches) clear(); });
    pane.addEventListener('keydown', event => {
      if (event.key === 'Escape' && !document.querySelector('dialog[open]')) { event.preventDefault(); clear(true); }
    });
    close.hidden = true;
    if (wide.matches) select(rows.find(row => row.dataset.offerStatus === 'PENDING_APPROVAL') || rows[0]);
    return () => { if (selected?.hidden) clear(); };
  }

  root.querySelectorAll('[data-offer-collection]').forEach(collection => {
    const filter = collection.querySelector('[data-offer-filters]');
    if (!filter) return;
    filter.hidden = false;
    const search = filter.querySelector('[data-offer-search]');
    const mode = filter.querySelector('[data-offer-mode]');
    const buttons = [...filter.querySelectorAll('[data-offer-status]')];
    const rows = [...collection.querySelectorAll('[data-offer-row]')];
    // The full server-rendered text remains searchable when a detail is moved to the pane.
    const searchable = new Map(rows.map(row => [row, row.textContent.toLocaleLowerCase('it')]));
    const afterFilter = enhanceRegister(collection, rows);
    const empty = collection.querySelector('[data-offer-empty]');
    let status = '';
    search.placeholder = collection.dataset.offerCollection === 'measures' ? 'Cerca nome o descrizione della misura' : 'Cerca misura, erogatore o comune';
    if (collection.dataset.offerCollection === 'measures') mode.querySelector('[value="IN_PERSON"]').textContent = 'Solo in presenza';
    const update = () => {
      const q = search.value.trim().toLocaleLowerCase('it');
      const candidates = rows.filter(row => searchable.get(row).includes(q) && (!mode.value || (row.dataset.offerModes || '').includes(mode.value)));
      buttons.forEach(button => {
        button.setAttribute('aria-pressed', String(button.dataset.offerStatus === status));
        button.querySelector('[data-count]').textContent = candidates.filter(row => !button.dataset.offerStatus || row.dataset.offerStatus === button.dataset.offerStatus).length;
      });
      let count = 0;
      rows.forEach(row => { row.hidden = !candidates.includes(row) || !!status && row.dataset.offerStatus !== status; if (!row.hidden) count++; });
      filter.querySelector('[data-offer-results]').textContent = `${count} di ${rows.length} ${collection.dataset.offerCollection === 'measures' ? 'misure' : 'offerte'}`;
      if (empty) empty.hidden = count !== 0;
      afterFilter();
    };
    search.addEventListener('input', update); mode.addEventListener('change', update);
    buttons.forEach(button => button.addEventListener('click', () => { status = button.dataset.offerStatus; update(); }));
    filter.querySelector('[data-offer-reset]').addEventListener('click', () => {search.value = ''; mode.value = ''; status = ''; update(); search.focus();});
    update();
  });

  // Group the existing submitted day/start/end controls. No replacement data model,
  // no hidden JSON payload, no invented time values. Invalid/blank server rows stay editable.
  root.querySelectorAll('.g3-weekly-fields[data-rows]').forEach(fieldset => {
    const template = fieldset.querySelector('template');
    const originalAdd = fieldset.querySelector('[data-add]');
    if (!template || !originalAdd) return;
    const example = template.content.querySelector('select[name="day"]');
    if (!example || !template.content.querySelector('[data-remove]')) return;
    const days = [...example.options].filter(option => option.value).map(option => ({ value: option.value, label: option.textContent }));
    if (days.length !== 7) return;
    const originalRows = [...fieldset.querySelectorAll(':scope > [data-row]')];
    const week = document.createElement('div');
    week.className = 'v363b-week';
    const columns = document.createElement('div');
    columns.className = 'v363b-week-columns';
    columns.setAttribute('aria-hidden', 'true');
    columns.innerHTML = '<span>Giorno</span><div><span>Inizio</span><span>Fine</span><span></span></div><span></span>';
    week.append(columns);
    fieldset.insertBefore(week, originalRows[0] || template);
    const groups = new Map();
    const createGroup = (value, title) => {
      const group = document.createElement('div'); group.className = 'v363b-day';
      const header = document.createElement('div'); header.className = 'v363b-day-name'; header.textContent = title;
      const slots = document.createElement('div'); slots.className = 'v363b-day-slots';
      const empty = document.createElement('span'); empty.className = 'v363b-day-empty'; empty.textContent = 'Nessuna fascia'; slots.append(empty);
      const add = document.createElement('button'); add.type = 'button'; add.className = 'v363b-add-slot';
      add.innerHTML = '<svg aria-hidden="true" viewBox="0 0 24 24"><path d="M12 5v14M5 12h14"/></svg><span>Aggiungi</span>';
      add.setAttribute('aria-label', 'Aggiungi fascia: ' + title);
      group.append(header, slots, add); week.append(group);
      const entry = {group, slots, empty, add, title}; groups.set(value, entry);
      add.addEventListener('click', () => {
        const fragment = template.content.cloneNode(true);
        const row = fragment.querySelector('[data-row]');
        if (!row) return;
        row.querySelector('select[name="day"]').value = value;
        place(row);
        row.querySelector(value ? 'input[name="start"]' : 'select[name="day"]')?.focus();
      });
      return entry;
    };
    const refresh = () => groups.forEach((g, value) => {
      const count = g.slots.querySelectorAll('[data-row]').length;
      g.empty.hidden = count > 0;
      g.group.classList.toggle('has-slots', count > 0);
      if (!value) g.group.hidden = count === 0;
    });
    function place(row) {
      const select = row.querySelector('select[name="day"]');
      if (!select) return;
      const entry = groups.get(select.value) || groups.get('');
      row.classList.toggle('v363b-assigned', Boolean(select.value && groups.has(select.value)));
      // Only a valid preselected day can have its selector visually hidden.
      const label = select.closest('label'); if (label) label.hidden = row.classList.contains('v363b-assigned');
      entry.slots.append(row);
      if (!row.dataset.weekBound) {
        select.addEventListener('change', () => { place(row); row.querySelector('input[name="start"]')?.focus(); });
        row.dataset.weekBound = 'true';
      }
      row.querySelectorAll('input[type="time"]').forEach(input => {
        input.setAttribute('aria-label', `${input.name === 'start' ? 'Inizio' : 'Fine'} – ${entry.title}`);
        const label = input.closest('label');
        if (label && !label.querySelector('.v363b-time-caption')) {
          const caption = document.createElement('span'); caption.className = 'v363b-time-caption';
          caption.textContent = input.name === 'start' ? 'Inizio' : 'Fine';
          [...label.childNodes].filter(node => node.nodeType === Node.TEXT_NODE).forEach(node => node.remove());
          label.prepend(caption);
        }
      });
      refresh();
    }
    days.forEach(day => createGroup(day.value, day.label));
    createGroup('', 'Giorno da selezionare');
    originalRows.forEach(row => {
      if ([...row.querySelectorAll('select[name="day"],input[type="time"]')].every(input => !input.value)) row.remove();
      else place(row);
    });
    originalAdd.hidden = true;
    fieldset.classList.add('v363b-week-enhanced');
    fieldset.addEventListener('click', event => {
      const remove = event.target.closest('button[data-remove]');
      if (!remove) return;
      const row = remove.closest('[data-row]'); if (!row) return;
      const entry = groups.get(row.querySelector('select[name="day"]')?.value) || groups.get('');
      event.stopPropagation(); // Existing document-level handler is retained for exception rows.
      row.remove(); refresh();
      if (entry.group.hidden) groups.get(days[0].value).add.focus(); else entry.add.focus();
    });
    refresh();
  });
  root.querySelectorAll('.g3-exception-fields[data-rows]').forEach(fieldset => {
    const add = fieldset.querySelector('[data-add]');
    if (!add) return;
    [...fieldset.querySelectorAll(':scope > [data-row]')].forEach(row => {
      if ([...row.querySelectorAll('input[type="datetime-local"]')].every(input => !input.value)) row.remove();
    });
    const empty = document.createElement('p'); empty.className = 'v363b-no-exceptions';
    empty.textContent = 'Nessun periodo di indisponibilità.';
    add.before(empty);
    const refresh = () => { empty.hidden = Boolean(fieldset.querySelector(':scope > [data-row]')); };
    new MutationObserver(refresh).observe(fieldset, {childList:true});
    refresh();
  });
  root.querySelectorAll('.g3-weekly-fields,.g3-exception-fields').forEach(fieldset => {
    fieldset.querySelectorAll('select').forEach(select => select.setAttribute('data-native-select', ''));
  });
  // V36.3c: progressive enhancement. Keep every original successful form control.
  const weekDays = ['MONDAY','TUESDAY','WEDNESDAY','THURSDAY','FRIDAY','SATURDAY','SUNDAY'];
  const dayLabels = ['Lunedì','Martedì','Mercoledì','Giovedì','Venerdì','Sabato','Domenica'];
  function element(tag, cls, text) {
    const node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text !== undefined) node.textContent = text;
    return node;
  }
  function weekGrid(entries) {
    const grid = element('ul', 'v363c-week-grid');
    weekDays.forEach((day, i) => {
      const times = entries.filter(entry => entry.day === day).map(entry => entry.time);
      const cell = element('li', times.length ? 'has-hours' : 'no-hours');
      cell.append(element('strong', '', dayLabels[i]));
      if (times.length) times.forEach(time => cell.append(element('span', '', time)));
      else cell.append(element('span', 'v363c-muted', 'Non disponibile'));
      grid.append(cell);
    });
    return grid;
  }
  root.querySelectorAll('[data-weekly-display]').forEach(list => {
    const rows = [...list.children];
    if (!rows.length || rows.some(row => !weekDays.includes(row.dataset.weekday) || !row.querySelector('.g3-provider-time'))) return;
    list.replaceWith(weekGrid(rows.map(row => ({day: row.dataset.weekday, time: row.querySelector('.g3-provider-time').textContent.trim()}))));
  });

  function guided(host, sections, labels, options = {}) {
    host.classList.add('v363c-guided');
    const nav = element('ol','v363c-steps');
    nav.setAttribute('aria-label','Passaggi');
    const markers = labels.map((label, index) => {
      const item = element('li');
      item.append(element('span','v363c-step-number',String(index+1)),element('span','',label));
      nav.append(item); return item;
    });
    host.prepend(nav);
    const bar = element('div','v363c-bar');
    const counter = element('span','v363c-counter'); counter.setAttribute('aria-live','polite');
    const actions = element('div','v363c-bar-actions');
    const previous = element('button','secondary-button','Indietro'); previous.type='button';
    const next = element('button','primary-button','Continua'); next.type='button';
    actions.append(previous,next);
    bar.append(counter,actions); host.append(bar);
    if (options.finalActions) actions.append(options.finalActions);
    let index = 0;
    const updateGeometry = () => {
      const r = host.getBoundingClientRect();
      const left = Math.max(8, r.left), right = Math.min(document.documentElement.clientWidth-8,r.right);
      bar.style.setProperty('--v363c-left', `${left}px`);
      bar.style.setProperty('--v363c-width', `${Math.max(0,right-left)}px`);
      root.style.setProperty('--v363c-bar-height', `${bar.offsetHeight+20}px`);
    };
    const show = (value, focus = false) => {
      index = value;
      sections.forEach((section,i) => { section.hidden=i!==index; });
      markers.forEach((marker,i) => {
        marker.classList.toggle('is-complete', i<index);
        if(i===index) marker.setAttribute('aria-current','step'); else marker.removeAttribute('aria-current');
      });
      previous.hidden=index===0; next.hidden=index===sections.length-1;
      if(options.finalActions) options.finalActions.hidden=index!==sections.length-1;
      counter.textContent=`Passaggio ${index+1} di ${sections.length}`;
      if(index===sections.length-1) options.onReview?.();
      updateGeometry();
      if(focus){
        const heading=sections[index].querySelector('h2,h3');
        if(heading){ heading.tabIndex=-1; heading.focus(); heading.scrollIntoView({block:'start'}); }
      }
    };
    const advance = () => {
      if(options.validate && !options.validate(sections[index])) return;
      if(index<sections.length-1) show(index+1,true);
    };
    previous.addEventListener('click',()=>show(index-1,true));
    next.addEventListener('click',advance);
    if (options.form) {
      options.form.addEventListener('invalid', event => {
        const invalidIndex=sections.findIndex(section=>section.contains(event.target));
        if(invalidIndex>=0 && invalidIndex!==index) show(invalidIndex);
      },true);
      options.form.addEventListener('submit', event=>{
        if(index!==sections.length-1){event.preventDefault();advance();}
      });
      options.form.addEventListener('keydown', event=>{
        if(event.key==='Enter' && event.target.matches('input:not([type=button],[type=submit],[type=checkbox],[type=radio])') && index!==sections.length-1){event.preventDefault();advance();}
      });
    }
    window.addEventListener('resize',updateGeometry);
    window.addEventListener('scroll',updateGeometry,{passive:true});
    if(window.ResizeObserver){const observer=new ResizeObserver(updateGeometry);observer.observe(host);observer.observe(bar);}
    root.classList.add('v363c-has-bar');
    show(0);
  }
  function stage(title) {
    const section=element('section','v363c-stage');
    section.append(element('h3','v363c-stage-title',title)); return section;
  }
  function validate(section) {
    const invalid=[...section.querySelectorAll('input,select,textarea')].find(input=>input.willValidate&&!input.validity.valid);
    if(invalid){invalid.reportValidity();return false;} return true;
  }
  function valueOf(form,name) {
    const input=form.querySelector(`[name="${name}"]`);
    if(!input) return '';
    if(input.tagName==='SELECT') return input.value ? input.selectedOptions[0]?.textContent.trim() || '' : '';
    return input.value.trim();
  }
  root.querySelectorAll('.v363b-editor .g3-professional-panel > form.g3-form').forEach(form => {
    const weekly=form.querySelector('.g3-weekly-fields');
    const exceptions=form.querySelector('.g3-exception-fields');
    const save=[...form.querySelectorAll('button.primary-button')].find(b=>b.type==='submit');
    if(!weekly||!exceptions||!save) return;
    const data=stage('Dati dell’offerta'), availability=stage('Disponibilità'), review=stage('Riepilogo');
    data.classList.add('v363c-data-stage');
    const heading=form.querySelector('.v363-editor-heading');
    if(heading) heading.hidden=true;
    const submitWrapper=save.closest('.g3-opt-editor-actions');
    const notice=[...form.children].find(node=>node.matches('p.g3-muted'));
    // Move the existing fieldsets and labels, not clones. Keep CSRF and all hidden fields intact.
    const wrapper=weekly.parentElement;
    if(wrapper!==form && wrapper.tagName!=='FIELDSET') return;
    const dataNodes=[...form.children].filter(node=>node!==heading && node!==notice && node!==save && node!==submitWrapper && node!==wrapper && node!==weekly && node!==exceptions && !node.matches('input[type=hidden]'));
    if(wrapper!==form){
      // The professional form has an outer enabled fieldset; keep it in the form.
      [...wrapper.children].filter(node=>node!==weekly && node!==exceptions).forEach(node=>dataNodes.push(node));
    }
    dataNodes.forEach(node=>data.append(node));
    availability.append(weekly,exceptions);
    if(wrapper!==form) wrapper.remove();
    const recap=element('div','v363c-recap'); review.append(recap);
    if(notice) review.append(notice);
    const final=element('div','v363c-final-actions'); final.append(save);
    if(submitWrapper) submitWrapper.remove();
    form.append(data,availability,review);
    const refresh=()=>{
      recap.replaceChildren();
      const facts=element('dl','v363c-recap-facts');
      const add=(name,value)=>{if(!value)return;const d=element('div');d.append(element('dt','',name),element('dd','',value));facts.append(d);};
      add('Misura',valueOf(form,'measureId') && form.querySelector('select[name="measureId"]') ? valueOf(form,'measureId') : form.closest('.g3-professional-panel').querySelector('.g3-professional-head h2')?.textContent.trim());
      add('Operatore',valueOf(form,'operatorId'));
      add('Comune',valueOf(form,'municipalityCode'));
      const modes=['inPerson','remote'].filter(name=>form.querySelector(`[name="${name}"]`)?.matches(':checked,input[type=hidden][value=true]')).map(name=>name==='remote'?'Da remoto':'In presenza');
      add('Modalità',modes.join(' · ') || 'Non selezionata');
      add('Sede',valueOf(form,'venue'));
      recap.append(facts,element('h3','','Disponibilità settimanale'));
      const entries=[...weekly.querySelectorAll('[data-row]')].map(row=>({day:row.querySelector('[name=day]')?.value,time:`${row.querySelector('[name=start]')?.value || '—'} – ${row.querySelector('[name=end]')?.value || '—'}`}));
      recap.append(weekGrid(entries));
      const unassigned=entries.filter(entry=>!weekDays.includes(entry.day));
      if(unassigned.length) recap.append(element('p','v363c-muted',`${unassigned.length} fasce senza giorno selezionato.`));
      const periods=[...exceptions.querySelectorAll('[data-row]')].map(row=>`${row.querySelector('[name=from]')?.value.replace('T',' ') || '—'} – ${row.querySelector('[name=to]')?.value.replace('T',' ') || '—'}`);
      recap.append(element('h3','','Periodi di indisponibilità'));
      if(periods.length){const list=element('ul','v363c-periods');periods.forEach(period=>list.append(element('li','',period)));recap.append(list);}else recap.append(element('p','v363c-muted','Nessun periodo indicato.'));
    };
    const back=root.querySelector('.g3-professional-back a');
    if(back){const cancel=element('a','secondary-button','Annulla');cancel.href=back.href;final.prepend(cancel);}
    guided(form,[data,availability,review],['Dati','Disponibilità','Riepilogo'],{form,finalActions:final,onReview:refresh,validate});
    // The global select enhancement is intentionally not used inside moved steps.
    form.querySelectorAll('select').forEach(select=>select.setAttribute('data-native-select',''));
  });

  // Dedicated Banco detail only. The split-view remains a quick, single-page review.
  root.querySelectorAll('.v363-detail .v363b-offer-body').forEach(body => {
    const facts=body.querySelector('.g3-provider-facts');
    const hours=body.querySelector('.g3-offer-hours');
    const footer=body.querySelector('.g3-provider-footer');
    if(!facts||!hours||!footer) return;
    const first=stage('Dati dell’offerta'), second=stage('Disponibilità'), last=stage('Decisione');
    first.append(facts); hours.open=true; second.append(hours);
    const status=body.querySelector('.g3-provider-head .dashboard-status');
    const meta=body.querySelector('.v363c-meta');
    if(status) last.append(element('p','v363c-decision-status',status.textContent.trim()));
    if(meta) last.append(meta);
    const final=element('div','v363c-final-actions');
    const back=root.querySelector('.v363b-back');
    if(back){const link=element('a','secondary-button picus-back-link','Torna alle offerte');link.href=back.href;final.append(link);}
    const realActions=footer.querySelector('.g3-provider-actions');
    if(realActions?.children.length) final.append(realActions);
    footer.remove(); body.append(first,second,last);
    guided(body,[first,second,last],['Dati','Disponibilità','Decisione'],{finalActions:final});
  });
  root.querySelectorAll('.v363b-editor .g3-professional-summary').forEach(summary=>{
    const panel=summary.closest('.g3-professional-panel');
    if(!panel||panel.querySelector('form.g3-professional-edit'))return;
    const facts=summary.querySelector('.g3-professional-facts');
    const hours=summary.querySelector('.g3-provider-availability');
    if(!facts||!hours)return;
    const first=stage('Dati dell’offerta'),second=stage('Disponibilità'),last=stage('Decisione');
    first.append(facts);second.append(hours);
    const status=panel.querySelector('.g3-professional-head .dashboard-status');
    const meta=panel.querySelector('.v363c-meta');
    if(status)last.append(element('p','v363c-decision-status',status.textContent.trim()));
    if(meta)last.append(meta);
    const final=element('div','v363c-final-actions');
    const back=root.querySelector('.g3-professional-back a');
    if(back){const link=element('a','secondary-button picus-back-link','Torna alle offerte');link.href=back.href;final.append(link);}
    const footer=panel.querySelector('.v363b-secondary-actions');
    const realActions=footer?.querySelector('.g3-professional-actions');
    if(realActions?.children.length)final.append(realActions);
    footer?.remove();summary.append(first,second,last);
    guided(summary,[first,second,last],['Dati','Disponibilità','Decisione'],{finalActions:final});
  });

});
