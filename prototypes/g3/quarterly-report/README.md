# G3 P0 — Prototipo scheda trimestrale (US-REN-01/02)

Aprire `index.html` nella cartella locale. Caricare solo dati fittizi. Nessun invio, persistenza, richiesta HTTP, upload, export, firma o autenticazione simulata. I campi sono identificativi del prototipo, NON nomi DTO concordati.

Fonte: Piano operativo PICUS V34 v2.0, pp. 3–4, 10, 12. Professione distinta da ruolo applicativo. Attività esterne ammesse; non si deducono ore o conteggi dalle richieste. Conteggi interi non negativi e confronto somme genere/fasce di età come controllo visivo; fascia >65 mantenuta letteralmente, il caso 65 da chiarire. Etichette con refusi corrette solo nella UI. Precisione ore/costo, modalità firma, upload vs compilazione strutturata, precompilazione autorizzata, bozza e invio, export e storico sono da concordare con G1. Nessuna storia dichiarata Done. Il flusso V34 (compresi import e salvataggio esistenti) resta intatto.

Test manuale: dati fittizi, modifica donne da 12 a 11 (segnalazione), ripristino a 12, anteprima Banco, svuotamento, viewport mobile. Per integrazione futura richiedere schema DTO, enum, endpoint MVC e modello errori, permessi, revisione e tracciato output. Non riusare i nomi dei campi come contratto automatico.
