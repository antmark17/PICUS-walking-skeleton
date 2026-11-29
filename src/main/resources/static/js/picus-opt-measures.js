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
