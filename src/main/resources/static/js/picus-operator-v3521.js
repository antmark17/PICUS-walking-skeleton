/* Presentation only; no new requests or business rules. */
(() => {
  'use strict';
  function init(){
    document.querySelectorAll('[data-operator-copy][data-copy-value]').forEach(node=>{
      if(!navigator.clipboard?.writeText)return;
      const button=document.createElement('button');button.type='button';button.className='secondary-button v3521-copy';button.textContent='Copia';button.setAttribute('aria-label','Copia codice operatore');
      const feedback=document.createElement('span');feedback.className='g3-muted';feedback.setAttribute('role','status');
      button.addEventListener('click',async()=>{try{await navigator.clipboard.writeText(node.dataset.copyValue);feedback.textContent='Copiato';}catch(_){feedback.textContent='Copia non disponibile';}});node.append(button,feedback);
    });
  }
  if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',init,{once:true});else init();
})();
