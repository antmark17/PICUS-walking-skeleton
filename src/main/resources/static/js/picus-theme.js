(() => { 'use strict';
 const root=document.documentElement;
 try {root.classList.toggle('dark',localStorage.getItem('picus-theme')==='dark');} catch (_) {}
 document.addEventListener('DOMContentLoaded',()=>{
  const buttons=document.querySelectorAll('[data-theme-toggle]');
  const sync=()=>buttons.forEach(b=>b.setAttribute('aria-label',root.classList.contains('dark')?'Attiva tema chiaro':'Attiva tema scuro'));
  sync(); buttons.forEach(b=>b.addEventListener('click',()=>{const dark=root.classList.toggle('dark');try{localStorage.setItem('picus-theme',dark?'dark':'light');}catch(_){}sync();}));
 });
})();
