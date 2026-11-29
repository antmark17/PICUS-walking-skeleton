(() => { 'use strict';
 const root=document.documentElement;
 try {root.classList.toggle('dark',localStorage.getItem('picus-theme')==='dark');} catch (_) {}
 document.addEventListener('DOMContentLoaded',()=>{
  const buttons=document.querySelectorAll('[data-theme-toggle]');
  const sync=()=>buttons.forEach(b=>b.setAttribute('aria-label',root.classList.contains('dark')?'Attiva tema chiaro':'Attiva tema scuro'));
  sync(); buttons.forEach(b=>b.addEventListener('click',()=>{const dark=root.classList.toggle('dark');try{localStorage.setItem('picus-theme',dark?'dark':'light');}catch(_){}sync();}));
 });
})();

/* PICUS — solo controllo visivo della password. L'autenticazione e' gestita dal server. */
'use strict';
document.addEventListener('DOMContentLoaded', () => {
  const password = document.getElementById('password');
  const toggle = document.getElementById('togglePassword');
  if (!password || !toggle) return;
  toggle.addEventListener('click', () => {
    const visible = password.type === 'password';
    password.type = visible ? 'text' : 'password';
    toggle.setAttribute('aria-pressed', String(visible));
    toggle.setAttribute('aria-label', visible ? 'Nascondi password' : 'Mostra password');
    password.focus();
  });
});
