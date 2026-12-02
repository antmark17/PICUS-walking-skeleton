# G3 V13.1 — Correzione regressione dashboard

Ripristinato il template V12 (stessi attributi `row.title`, `row.date`, `row.status`, `row.href`), senza le tre proprietà introdotte dalla V13. Il sottotitolo delle richieste include UUID abbreviato, nome OPT e data dal DTO reale; i link conservano l'UUID completo. Sei accessi rapidi Banco in ordine prototipo. Conservati popup V12, badge, lista fino a cinque richieste, pulsante Tutte le richieste e area Operatore.

La causa ipotizzata del rendering troncato è il disallineamento classe compilata/template V13; verificare con clean verify e log Spring Boot. Aggiunti test del modello e del rendering integrato Banco/OPT; non eseguiti qui per assenza di Maven/dependenze. Nessuna modifica ai servizi, dati o contratti backend.
