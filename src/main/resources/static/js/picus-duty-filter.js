document.querySelectorAll('.duty-filter select[name="operatorId"]').forEach(select => {
  const form = select.form;
  if (!form.requestSubmit) return;
  select.addEventListener('change', () => form.requestSubmit());
  form.querySelector('button[type="submit"]').hidden = true;
});
