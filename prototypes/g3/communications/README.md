# G3 P0.3 – Comunicazioni (US-COM-01 #15, US-COM-02 #18)

Prototipo isolato, aprire index.html. Nessuna chiamata di rete, nessun dato persistente, nessuna email. Usare solo dati/file fittizi. Il cambio vista NON è autenticazione: il filtro JavaScript serve soltanto a dimostrare la UX. Il server G1 dovrà determinare il mittente, autorizzare destinazioni, lettura e download per ogni richiesta, persistere comunicazioni e snapshot destinatari. Formati/limiti/retention allegati e recapito a operatori OPT senza account da concordare. I gruppi sono fixture non modificabili: US-COM-03 #23 è il prossimo prototipo. Le proposte operative sono distinte dalle comunicazioni istituzionali. Niente SMS/chat o email in P0.3.

## Prove
Banco: Nuova comunicazione, Carica esempio, Anteprima invio, Simula invio. OPT A vede il messaggio, OPT B e gli operatori non lo vedono nella simulazione. Scaricare l'allegato fittizio. Provare le quattro categorie di destinatari, ricerca, campi obbligatori, modifica dopo anteprima, mobile. Ricaricando la pagina si riparte dai dati iniziali. Non è un test di sicurezza, né una User Story completata.

## Revisione COM-01.1
Menu unico, lista con filtri e anteprima compatta, dettaglio separato su mobile, composizione in tre sezioni e riepilogo prima dell’invio. Nessuna bozza persistente o gestione gruppi reale.

## COM-02 — US-COM-03 #23
Nuova voce Gruppi destinatari solo nella vista Banco: crea/modifica nome e membri per categoria OPT o operatori con account. I gruppi aggiornati sono disponibili nella composizione. Nessuna persistenza, nessuna email; i destinatari delle comunicazioni già inviate restano invariati. Il filtro dei ruoli è solo una simulazione. Categoria del gruppo non modificabile nel prototipo; nome non vuoto e almeno un membro sono controlli dimostrativi, non nuove regole di dominio. G1 deve concordare contratti, validazioni e autorizzazioni server.

Prova: crea gruppo con OPT A, invia comunicazione al gruppo, modifica membri in OPT B, controlla il vecchio invio nella vista OPT A e il nuovo invio nella vista OPT B. Verifica anche gruppo operatori e vista mobile. Ricaricando si azzera tutto.
