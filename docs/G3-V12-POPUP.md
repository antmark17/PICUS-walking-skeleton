# V12 — Unificazione dettaglio richiesta Banco

Dashboard e lista richieste condividono `fragments/request-dialog.html` e il caricamento GET del workflow già esistente. Titolo, sottotitolo e form Avvia elaborazione sono prodotti dal server, non copiati dalla tabella. Il POST mantiene CSRF e i redirect server originali; il popup ricarica il contenuto dopo la risposta e aggiorna la pagina di origine alla chiusura. La navigazione senza JS conserva la pagina di dettaglio esistente e il collegamento al workflow. Nessuna modifica alle API, ai servizi o al dominio di G1/G2. Area OPT invariata.

Test locale: `./mvnw clean verify`; verificare apertura dalla Dashboard e da Richieste, avvio elaborazione, chiusura e aggiornamento dei contatori, navigazione con JS disattivato. Non riavviare una richiesta già elaborata.
