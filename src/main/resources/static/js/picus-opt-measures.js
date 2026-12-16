document.addEventListener('click', event => {
  const button = event.target.closest('button[data-add], button[data-remove]');
  if (!button) return;
  const fieldset = button.closest('[data-rows]');
  if (!fieldset) return;
  if (button.hasAttribute('data-add')) {
    const template = fieldset.querySelector('template');
    if (!template) return;
    const fragment = template.content.cloneNode(true);
    const first = fragment.querySelector('select, input');
    button.before(fragment);
    first?.focus();
  } else {
    button.closest('[data-row]')?.remove();
    fieldset.querySelector('[data-add]')?.focus();
  }
});

// Read-only filters and preselection. Native GET forms remain usable without JavaScript.
document.addEventListener('DOMContentLoaded',()=>{
  document.querySelectorAll('form[data-opt-offer-picker]').forEach(form=>{
    const select=form.querySelector('select[name=measureId]'),button=form.querySelector('button[type=submit]');
    const blocked=button.disabled;const sync=()=>button.disabled=blocked||!select.value;
    select.addEventListener('change',sync);sync();
  });
  document.querySelectorAll('form[data-opt-stat-filter]').forEach(form=>{
    const filter=form.querySelector('[data-opt-filter-submit]');if(!form.requestSubmit||!filter)return;
    filter.hidden=true;let submitting=false;
    const compile=form.querySelector('[data-opt-compile]');
    const measure=form.querySelector('select[name=measureId]');
    // The period-specific eligibility is supplied by the existing MVC model.
    // With no selection, let users choose an eligible measure before opening the editor.
    if(compile&&measure&&typeof HTMLDialogElement!=='undefined'&&typeof HTMLDialogElement.prototype.showModal==='function'){
      const eligible=[...measure.options].filter(option=>option.value&&option.dataset.reportable==='true');
      if(eligible.length){
        compile.disabled=false;
        compile.addEventListener('click',event=>{
          if(measure.selectedOptions[0]?.dataset.reportable==='true')return;
          event.preventDefault();
          if(submitting)return;
          const dialog=document.createElement('dialog');dialog.className='picus-count-picker';
          dialog.setAttribute('aria-labelledby','picus-count-picker-title');
          const panel=document.createElement('div');panel.className='picus-count-picker-content';
          const title=document.createElement('h2');title.id='picus-count-picker-title';title.textContent='Compila conteggi';
          const label=document.createElement('label');label.textContent='Misura';
          const picker=document.createElement('select');picker.setAttribute('data-native-select','');
          const placeholder=new Option('Seleziona misura','');placeholder.disabled=true;placeholder.selected=true;picker.add(placeholder);
          eligible.forEach(option=>picker.add(new Option(option.textContent,option.value)));
          label.append(picker);
          const actions=document.createElement('div');actions.className='picus-count-picker-actions';
          const cancel=document.createElement('button');cancel.type='button';cancel.className='secondary-button';cancel.textContent='Annulla';
          const next=document.createElement('button');next.type='button';next.className='primary-button';next.textContent='Continua';next.disabled=true;
          picker.addEventListener('change',()=>next.disabled=!eligible.some(option=>option.value===picker.value));
          cancel.addEventListener('click',()=>dialog.close());
          next.addEventListener('click',()=>{
            if(!eligible.some(option=>option.value===picker.value)||!form.reportValidity())return;
            measure.value=picker.value;dialog.close();form.requestSubmit(compile);
          });
          dialog.addEventListener('close',()=>{dialog.remove();if(!submitting)compile.focus();},{once:true});
          actions.append(cancel,next);panel.append(title,label,actions);dialog.append(panel);form.closest('.v364-report').append(dialog);dialog.showModal();picker.focus();
        });
      }
    }
    form.addEventListener('submit',()=>submitting=true);
    window.addEventListener('pageshow',()=>submitting=false);
    form.addEventListener('change',e=>{if(e.target.matches('select,input[type=number]')&&!submitting&&form.checkValidity())form.requestSubmit(filter);});
  });
});
