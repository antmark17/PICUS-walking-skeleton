/* Visual enhancement only. Server-rendered numeric counts remain authoritative. */
(() => {
  'use strict';
  const categories = new Set([
    'Persone con disabilità', 'Cittadini di Paesi terzi',
    'Stranieri e minoranze', 'Persone senza dimora',
    'Minori', 'Adulti 18–64', 'Persone di 65 anni o più'
  ]);
  function integer(text) {
    const value = text.trim();
    if (!/^\d+$/.test(value)) return null;
    const number = Number(value);
    return Number.isSafeInteger(number) ? number : null;
  }
  function enhance() {
    document.querySelectorAll('.v35-statistics .g3-stat-record .report-statistics').forEach(record => {
      const entries = Array.from(record.children).map(div => ({
        label: div.querySelector('dt')?.textContent.trim(),
        value: div.querySelector('dd')
      }));
      const totalEntry = entries.find(entry => entry.label === 'Totale beneficiari unici');
      const total = totalEntry?.value ? integer(totalEntry.value.textContent) : null;
      if (total === null || total <= 0) return;
      entries.forEach(({label, value}) => {
        if (!value || !categories.has(label) || value.querySelector('meter')) return;
        const count = integer(value.textContent);
        if (count === null || count > total) return;
        const meter = document.createElement('meter');
        meter.className = 'v35-stat-meter';
        meter.min = 0;
        meter.max = total;
        meter.value = count;
        meter.setAttribute('aria-hidden', 'true');
        meter.title = `${count} su ${total} beneficiari della registrazione`;
        value.append(meter);
      });
    });
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', enhance, {once:true});
  else enhance();
})();
