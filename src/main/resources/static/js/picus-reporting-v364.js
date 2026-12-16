(() => {
  'use strict';
  const root = document.querySelector('.v364-report');
  if (!root) return;

  // Progressive enhancement: never disable hidden fields or alter the original form payload.
  const make = (tag, cls, text) => {
    const node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text) node.textContent = text;
    return node;
  };
  const button = (label, cls = 'secondary-button') => {
    const node = make('button', cls, label); node.type = 'button'; return node;
  };
  const group = (parent, nodes, title) => {
    const panel = make('section', 'v364b-stage');
    const heading = make('h2', 'v364b-stage-title', title); heading.tabIndex = -1;
    panel.append(heading); parent.insertBefore(panel, nodes[0]);
    nodes.forEach(node => panel.append(node)); return panel;
  };
  const entries = (container) => [...container.querySelectorAll('label')].flatMap(label => {
    const control = label.querySelector('input:not([type=hidden]),select');
    if (!control) return [];
    const copy = label.cloneNode(true); copy.querySelectorAll('input,select,small').forEach(n => n.remove());
    return [{label:copy.textContent.trim(), value:control.tagName === 'SELECT' ? (control.selectedOptions[0]?.textContent.trim() || 'Non dichiarato') : (control.value === '' ? 'Non dichiarato' : control.value)}];
  });
  const recap = (target, sections) => {
    target.replaceChildren();
    const columns=[make('div','v364c-recap-column'),make('div','v364c-recap-column')];
    target.append(...columns);
    sections.forEach(([title, source],index) => {
      const data = entries(source); if (!data.length) return;
      const block = make('section', 'v364b-recap-group'); block.append(make('h3', '', title));
      const dl = make('dl', 'v364b-recap-list');
      data.forEach(item => {const row=make('div');row.append(make('dt','',item.label),make('dd',item.value === 'Non dichiarato'?'g3-muted':'',item.value));dl.append(row);});
      block.append(dl); columns[index===2?1:0].append(block);
    });
  };
  function wizard({nav, form, stages, bar, primary, cancel, onShow, isReadOnly=false, start=0, validateOnSubmitOnly=false}) {
    if (!nav || !form || !bar || stages.some(s => !s.node)) return;
    let index=0, invalidating=false;
    nav.replaceChildren(); nav.classList.add('v364b-steps');
    const items = stages.map((s,i) => {
      const b=button('', 'v364b-step');
      b.append(make('span','v364b-step-number',String(i+1)),make('span','v364b-step-name',s.title));
      b.addEventListener('click',()=>go(i)); nav.append(b);return b;
    });
    const progress=make('span','v364b-progress'); progress.setAttribute('aria-live','polite');
    const back=button('Indietro'), next=button('Continua','primary-button');
    back.addEventListener('click',()=>go(index-1)); next.addEventListener('click',()=>go(index+1));
    bar.replaceChildren(progress); if(cancel) bar.append(cancel);bar.append(back,next);if(primary)bar.append(primary);
    root.classList.add('v364b-wizard');
    function show(i, focus=true) {
      index=Math.max(0,Math.min(i,stages.length-1));
      stages.forEach((s,j)=>{s.node.hidden=j!==index;items[j].classList.toggle('is-done',j<index);if(j===index)items[j].setAttribute('aria-current','step');else items[j].removeAttribute('aria-current');});
      progress.textContent=`Passaggio ${index+1} di ${stages.length} · ${stages[index].title}`;
      back.hidden=index===0;next.hidden=index===stages.length-1;
      if(primary)primary.hidden=index!==stages.length-1||isReadOnly;
      onShow?.(index, {next,back,primary,bar});
      if(focus){const h=stages[index].node.querySelector('h2,h3')||stages[index].node;h.tabIndex=-1;h.focus({preventScroll:true});root.scrollIntoView({block:'start',behavior:'instant'});}
    }
    function firstInvalid(i) {
      return [...stages[i].node.querySelectorAll('input,select,textarea')].find(el=>el.form===form&&el.willValidate&&!el.validity.valid);
    }
    function go(i){
      if(i<0||i>=stages.length)return;
      if(!isReadOnly&&!validateOnSubmitOnly&&i>index){for(let j=0;j<i;j++){const bad=firstInvalid(j);if(bad){show(j);bad.reportValidity();bad.focus();return;}}}
      show(i);
    }
    // Native invalid events also cover hidden controls, dynamic rows and keyboard submission.
    form.addEventListener('invalid',e=>{
      if(invalidating)return;
      const i=stages.findIndex(s=>s.node.contains(e.target));
      if(i<0)return;
      invalidating=true;show(i,false);
      requestAnimationFrame(()=>{e.target.focus();invalidating=false;});
    },true);
    if(!validateOnSubmitOnly)form.addEventListener('submit',e=>{if(index!==stages.length-1){e.preventDefault();go(index+1);}});
    show(start,false);
    return {show,go};
  }
  const optForm=root.querySelector('#opt-counts-form');
  if(optForm){
    const fields=optForm.querySelector('.v364-editor-fields'), nav=root.querySelector('.v364-step-nav'), bar=optForm.querySelector('.v364-bottom-actions');
    const groups=[0,1,2,3,4,5].map(i=>fields?.querySelector(`#opt-count-${i}`));
    const context=fields?.querySelector('.v364b-context'), rules=fields?.querySelector('#count-rules');
    if(fields&&nav&&bar&&context&&rules&&groups.every(Boolean)){
      const primary=bar.querySelector('button'),cancel=bar.querySelector('a');
      const readOnly=fields.disabled;
      // Optional historical section is omitted only if the server provided no historical fields.
      if(!groups[4].querySelector('input'))groups[4].hidden=true;
      const stage0=group(fields,[context,groups[0]],'Periodo e totale');
      const stage1=group(fields,[groups[1],groups[5]],'Categorie e nuclei');
      const stage2=group(fields,[groups[2],groups[3],groups[4]],'Genere ed età');
      const stage3=group(fields,[rules],'Controlla i conteggi');
      const summary=make('div','v364b-recap');stage3.insertBefore(summary,rules);
      const editor=root.querySelector('#opt-stat-editor'); editor.classList.add('v364b-editor');
      root.classList.add('v364b-opt-editor');
      const measure=context.querySelector('div>p:nth-child(2)')?.textContent.trim();
      const year=context.querySelector('[name=year]')?.value, quarter=context.querySelector('[name=quarter]')?.value;
      if(measure&&year&&quarter)editor.querySelector('.g3-section-heading').append(make('p','v364b-editor-context',`${measure} · T${quarter} ${year}`));
      wizard({nav,form:optForm,bar,primary,cancel,isReadOnly:readOnly,stages:[{node:stage0,title:'Totale'},{node:stage1,title:'Categorie'},{node:stage2,title:'Genere ed età'},{node:stage3,title:'Riepilogo'}],onShow:i=>{if(i===3)recap(summary,[['Periodo e totale',stage0],['Categorie e nuclei',stage1],['Genere ed età',stage2]]);}});
      if(readOnly){bar.classList.add('v364b-readonly');cancel.textContent='Torna ai conteggi';}
    }
  }
  const saveForm=root.querySelector('#report-save-form');
  if(saveForm){
    const nav=root.querySelector('.v3521-report-nav'),bar=root.querySelector('.v364-bottom-actions');
    const activities=saveForm.querySelector('#report-activities'), counts=saveForm.querySelector('#report-counts'), summary=root.querySelector('#report-summary'), history=root.querySelector('#report-history');
    const groups=[0,1,2,3,4,5].map(i=>counts?.querySelector(`#report-count-${i}`));
    if(nav&&bar&&activities&&counts&&summary&&history&&groups.every(Boolean)){
      const save=bar.querySelector('button[form="report-save-form"]');
      const submit=root.querySelector('#report-submit'), confirmForm=root.querySelector('#report-submit-form');
      const historyTools=history.nextElementSibling;
      const countHeader=counts.querySelector('.g3-section-heading');
      const professional=make('section','dashboard-panel v364b-stage');
      professional.append(make('h2','v364b-stage-title','Dati professionali'),saveForm.querySelector('#report-sheet'));
      activities.before(professional);
      if(countHeader)countHeader.querySelector('h2').textContent='Beneficiari e conteggi';
      activities.querySelector('h2').textContent='Attività svolte';
      summary.querySelector('h2').textContent='Riepilogo e invio';
      activities.querySelectorAll('.v364-next').forEach(n=>n.hidden=true);
      counts.querySelectorAll('.v364-next').forEach(n=>n.hidden=true);
      // History and export remain accessible below the saved summary, not in the editing steps.
      const stage4=make('div','v364b-saved-stage');summary.before(stage4);stage4.append(summary,history);if(historyTools?.classList.contains('g3-actions'))stage4.append(historyTools);
      const submitHolder=confirmForm; if(submit&&submitHolder){submit.setAttribute('form',submitHolder.id);}
      const dirtyMsg=root.querySelector('#report-unsaved');
      // Only show actual saved values here. Existing picus-reports.js owns dirty/incomplete/accuracy guards.
      const syncActions=(i,ctrl)=>{
        const last=i===3;
        if(save){save.hidden=last&&dirtyMsg?.hidden!==false;save.classList.toggle('primary-button',last&&dirtyMsg?.hidden===false);save.classList.toggle('secondary-button',!last||dirtyMsg?.hidden!==false);}
        if(submit){submit.hidden=!last||dirtyMsg?.hidden===false;}
        ctrl.next.classList.add('primary-button');ctrl.next.classList.remove('secondary-button');
        if(last&&dirtyMsg?.hidden===false&&save)save.textContent='Salva bozza';
      };
      // Continue is navigation only. A draft can be saved on any editing step with original server validations.
      const start=root.querySelector('.g3-notice-success')?.textContent.includes('Bozza salvata')?3:0;
      wizard({nav,form:saveForm,bar,primary:submit,stages:[{node:professional,title:'Dati professionali'},{node:activities,title:'Attività svolte'},{node:counts,title:'Beneficiari e conteggi'},{node:stage4,title:'Riepilogo e invio'}],validateOnSubmitOnly:true,start,onShow:(i,ctrl)=>{
        if(save&&!bar.contains(save))bar.insertBefore(save,ctrl.next);
        syncActions(i,ctrl);
      }});
      if(dirtyMsg){new MutationObserver(()=>{const last=nav.querySelector('[aria-current=step]')===nav.lastElementChild;if(last){if(save){save.hidden=dirtyMsg.hidden;save.classList.toggle('primary-button',!dirtyMsg.hidden);save.classList.toggle('secondary-button',dirtyMsg.hidden);}if(submit)submit.hidden=!dirtyMsg.hidden;}}).observe(dirtyMsg,{attributes:true,attributeFilter:['hidden']});}
      root.classList.add('v364b-operator-editor');
    }
  }

  root.querySelectorAll('.table-wrap').forEach(wrap => {
    wrap.tabIndex = 0;
    wrap.setAttribute('role', 'region');
    wrap.setAttribute('aria-label', wrap.querySelector('caption')?.textContent || 'Tabella di dettaglio, scorrimento orizzontale');
  });

  // Keep the exact numerical table, but avoid duplicating it alongside every chart.
  root.querySelectorAll('.g3-stat-record').forEach((record,index) => {
    const table = record.querySelector('.v364-stat-table');
    const heading = record.querySelector('.g3-stat-record-head');
    if (!table || !heading) return;
    const data = [...table.querySelectorAll('tbody tr')].map(row => {
      const text = row.querySelector('td').textContent.trim();
      return {label: row.querySelector('th').textContent.trim(), value: /^\d+$/.test(text) ? Number(text) : null};
    });
    const total = data[0]?.value;
    const detail = make('details','v364b-stat-detail'); detail.open=index===0;
    const trigger = make('summary','v364b-stat-trigger');
    const label=make('span','v364b-stat-label');
    label.append(make('strong','',heading.querySelector('h3').textContent),make('small','g3-muted',heading.querySelector('p').textContent));
    const totalLabel=make('span','v364b-stat-total');
    totalLabel.append(make('strong','',total===null?'Non dichiarato':String(total)),make('small','','Beneficiari unici'));
    trigger.append(label,totalLabel);detail.append(trigger);
    const body=make('div','v364b-stat-body');detail.append(body);
    const figure = make('figure','v364-chart');
    figure.append(make('figcaption','','Beneficiari per categoria'));
    const available=data.slice(1).filter(entry=>entry.label!=='Nuclei familiari'&&entry.value!==null);
    if(total>0&&available.length){
      const sections = new Map();
      available.forEach(({label,value})=>{
        const title = ['Donne','Uomini'].includes(label) ? 'Genere'
          : label.includes('precedente') ? 'Fasce di età precedenti'
          : label === 'Minori' || label.startsWith('Età ') ? 'Fasce di età' : 'Categorie trasversali';
        if (!sections.has(title)) {
          const section = make('section','stat-distribution');
          section.append(make('h3','',title));
          sections.set(title, section);
          figure.append(section);
        }
        const row=make('div','v364-bar-row');row.append(make('span','',label),make('strong','',String(value)));
        if(value<=total){const track=make('div','v364-bar-track');track.setAttribute('aria-hidden','true');const fill=make('div','v364-bar-fill');fill.style.width=`${100*value/total}%`;track.append(fill);row.append(track);}
        sections.get(title).append(row);
      });
      figure.append(make('p','',`Le categorie trasversali possono sovrapporsi.`));
    }else figure.append(make('p','','Grafico non disponibile. Consulta i conteggi.'));
    const numerical=make('details','v364b-stat-numbers');numerical.append(make('summary','','Tutti i conteggi'));numerical.append(table);
    body.append(figure,numerical);record.replaceChildren(detail);
  });

  const upload = root.querySelector('input[type=file][name=document]');
  if (upload) {
    const message = document.createElement('p');
    message.className = 'g3-muted'; message.id = 'v364-document-feedback'; message.setAttribute('role', 'status');
    upload.setAttribute('aria-describedby', message.id);
    upload.closest('label').after(message);
    const validate = () => {
      const file = upload.files[0];
      let error = '';
      if (file) {
        if (!/\.(pdf|xlsx)$/i.test(file.name)) error = 'Scegli un documento PDF o XLSX.';
        else if (!file.size || file.size > 5 * 1024 * 1024) error = 'Il documento deve contenere dati e non superare 5 MB.';
        else if (file.name.length > 150 || file.name.includes('..') || !/^[\p{L}\p{N}][\p{L}\p{N} ._-]*$/u.test(file.name)) error = 'Rinomina il file: usa lettere, numeri, spazi, punti, trattini o underscore, fino a 150 caratteri. Non usare parentesi, apostrofi o due punti consecutivi.';
      }
      upload.setCustomValidity(error);
      message.textContent = error || (file ? `${file.name} · ${(file.size / 1024).toLocaleString('it-IT', {maximumFractionDigits:1})} KiB. Il contenuto sarà verificato dal server.` : 'PDF o XLSX, fino a 5 MB. Il documento originale viene conservato.');
    };
    upload.addEventListener('change', validate);
    validate();
  }
})();
