# G3 – Step 9.10: area operatore e rendicontazione MVC

Base: backend integrato consegnato in ZIP + step 9.6/9.7, 9.8 e 9.9.
Riferimento funzionale: Rendicontazione_G3(1).pdf, pp. 3–15.

## Percorsi
- Operatore: `/operator/reports`, POST creazione, dettaglio, POST save, import GET/POST, POST submit, revisions ed export.
- Banco: `/banco/reports`, dettaglio, POST start-review/return/verify, revisions ed export; `/banco/opt-statistics` con filtri anno/trimestre/OPT/misura.
- Operatore: `/operator/proposals` e `/operator/appointments` con azioni sui use case esistenti, quando il destinatario personale sarà integrato.

Nessuna nuova dipendenza, nessuna modifica alle classi di dominio o alle regole di sicurezza. L'identità proviene dalla sessione e i servizi verificano proprietà, stato e versione. Le versioni vengono lette dai DTO. Gli export provengono dal backend, non dalla stampa browser. I form POST usano th:action (integrazione CSRF Spring Security). Il salvataggio e l'invio sono espliciti e separati. Le righe di attività manuale vengono inviate come liste parallele, validate per cardinalità, e convertite nel comando pubblico; i campi opzionali aggregati vuoti restano null. La pagina Banco usa getReceived, non getMine, e non espone il dettaglio di bozze o modifiche private. I campi originali delle attività importate non sono editabili.

## Dipendenze ancora da coordinare (step 9.11)
- `OptProposalRecipientProvider` riconosce solo OPT: proposte e appuntamenti personali mostrano indisponibilità (nessuna simulazione). Il backend deve abilitare l'identità operatore autorizzata; dashboard operatore da aggiornare dopo integrazione.
- `CatalogUseCases.listActiveMeasures()` ammette Banco/OPT, non OPERATORE. Occorre un accesso di lettura autorizzato per la select delle nuove attività dirette e adapter G2 verso `reporting.api.MeasureLookup` e `MunicipalityLookup`. Finché non disponibili, il form non offre aggiunta di attività dirette. L'OPT opzionale è inseribile mediante UUID noto e validato dal servizio; una directory elencabile è da concordare.
- `reporting.api.CompletedActivityLookup` non è ancora collegato al corrispondente port G2: import disabilitato/indisponibile quando manca il servizio. Non usare il profilo demo come sostituto dell'integrazione reale.
- `OptMeasureEligibilityLookup` e misura/comune reali: indispensabili per salvare Sezione 1; Banco consulta registrazioni reali già salvate.
- Restano i collegamenti matching professionisti/fallback remoto, segnalazioni OPT richiedente con versione, allineamento motivazioni e collaudo.
- Feedback di validazione/conflitto: salvataggio preserva i valori, usa 400/409; import non disponibile 503. Le azioni con redirect usano messaggi flash; uniformare ulteriormente i messaggi e i codici di risposta nel collaudo finale. I campi HTML guidano l'utente, le invarianti restano nei servizi.

## Verifiche
- Java 21: compilazione preliminare dei sorgenti Java nuovi/modificati con API effettive e stub minimali Spring/Servlet; non equivale a build Spring Boot.
- 5 prove isolate del binding del form superate; sintassi JS controllata; struttura HTML controllata, non rendering Thymeleaf.
- Inclusi cinque test JUnit di form e un test MockMvc/Spring Boot con account reali di test, creazione, CSRF, proprietà, salvataggio, invio, correzione, verifica, storico e download. Eseguire `./mvnw clean verify` (Windows: `.\mvnw.cmd clean verify`). La suite integrata non è stata eseguita nell'ambiente di preparazione.
