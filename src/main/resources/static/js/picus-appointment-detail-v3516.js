/* V35.16: enhance only the existing Banco appointment tab. */
(() => {
  'use strict';
  function init() {
    const root=document.querySelector('.v3510-detail #g3-workflow-content');
    if(!root)return;
    const tab=root.querySelector('#v359-tab-appointments');
    if(location.hash==='#v359-panel-appointments'&&tab&&!root.querySelector('[aria-invalid="true"]')&&!root.querySelector('.banco-error')) {
      if(tab.getAttribute('aria-selected')!=='true')tab.click();
      const focusId=new URLSearchParams(location.search).get('focusAppointment');
      const card=[...root.querySelectorAll('[data-panel-appointment-id]')].find(a=>a.dataset.panelAppointmentId===focusId);
      if(card){card.tabIndex=-1;requestAnimationFrame(()=>{card.scrollIntoView({block:'start'});card.focus({preventScroll:true});});}
      const intro=root.querySelector('.g3-workflow-intro');
      if(intro&&!root.querySelector('[data-v3516-back]')){
        const back=document.createElement('a');back.className='v3516-back picus-back-link';back.dataset.v3516Back='';back.textContent='Torna agli appuntamenti';
        const url=new URL('/banco/appointments',location.href);
        try{const saved=sessionStorage.getItem('picus:banco:appointments:query');if(saved?.startsWith('?'))url.search=saved;}catch(_){}
        back.href=url.href;intro.before(back);
      }
    }
    root.querySelectorAll('.g3-appointment-history .g3-banco-appointment-status').forEach(label=>{
      if(label.dataset.badge==='PERFORMED')label.textContent='Prestazione verificata';
    });
    root.querySelectorAll('.g3-appointment-actions > form').forEach(form=>{
      const submit=form.querySelector('button[type=submit]');
      if(submit&&form.getAttribute('action')?.endsWith('/publish')){
        submit.textContent='Pubblica appuntamento';
        const label=form.querySelector('.g3-appointment-action-label');
        if(label){label.textContent='Appuntamento confermato dall’erogatore.';const hint=document.createElement('small');hint.className='v3516-publish-hint';hint.textContent='Pubblica i dettagli per renderli disponibili alla OPT richiedente.';label.append(hint);}
      }
      if(submit&&form.getAttribute('action')?.endsWith('/complete'))submit.textContent='Conferma prestazione';
    });
  }
  // Existing Banco JS builds tabs on DOM ready. Load runs after that enhancement.
  if(document.readyState==='complete')init();else window.addEventListener('load',init,{once:true});
})();
