# V14 – collaudo grafico Banco

Base V13.1 (non sostituisce la dashboard).

- Appuntamenti: contatore richieste in elaborazione con proposta attiva accettata e nessun appuntamento attivo; nuovo appuntamento disabilitato se lista vuota; selezione richiesta porta al workflow esistente. La verifica e la creazione restano responsabilità del servizio G2.
- Catalogo: peso medio pulsanti, icona Salva, campi backend invariati.
- Anagrafiche: comune risolto dal catalogo territoriale; carico, elenco completo e confini da integrare solo tramite contratti definitivi.
- Rendicontazione e statistiche Banco: GET automatici con fallback manuale senza JS; nessuna modifica a salvataggi.
- Statistiche: quattro filtri responsive, risultati nella stessa scheda, testi utente semplificati; avvisi operativi conservati.
- Solo due controller MVC modificati; nessun servizio, repository, API o dominio modificato.

Test locali richiesti: clean verify, rendicontazione e statistiche con variazione anno/trimestre, scelta filtri, back browser, appuntamenti senza/con incarico, mobile, catalogo, controllo regressioni V13.1.
