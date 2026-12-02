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
    form.addEventListener('submit',()=>submitting=true);
    window.addEventListener('pageshow',()=>submitting=false);
    form.addEventListener('change',e=>{if(e.target.matches('select,input[type=number]')&&!submitting&&form.checkValidity())form.requestSubmit(filter);});
  });
});
