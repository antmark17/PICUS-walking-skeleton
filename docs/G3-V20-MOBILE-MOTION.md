# G3 V20 — Dettaglio richieste su mobile
- Fino a 767px, carica il dettaglio prima di aprire il dialog. Durante l'attesa, feedback sul link e aria-busy; timeout 10s con collegamento alla pagina alternativa.
- Animazione di entrata 220ms (opacity/translateY), uscita 120ms, sfondo attenuato senza blur. Desktop e popup Nuova richiesta invariati.
- Rispetta prefers-reduced-motion. Mantiene form, CSRF, focus e chiusura esistenti.
- Verifica: sintassi Node; Chromium con HTML di prova, fetch simulata e guardie di origine adattate solo nel test (navigazione di rete bloccata), Banco e OPT 390/1280px, apertura, chiusura ESC, token di avvio Banco conservato. Non è un benchmark su telefono né un collaudo Spring.
