/* PICUS — only light theme. Clear legacy saved preference. */
(() => {
  'use strict';
  document.documentElement.classList.remove('dark');
  try { localStorage.removeItem('picus-theme'); } catch (_) {}
})();
