# PICUS V35 — Sezione 1 OPT (US-MIS-05)

## Tracciato e compatibilità
- Chiave logica invariata: OPT autenticata, misura, anno, trimestre; versione ottimistica e idoneità storica conservate.
- Dati aggregati: destinatari distinti per misura, disabilità, cittadini di Paesi terzi, stranieri/minoranze, senza dimora; donne/uomini; età <18, 18–29, 30–64, >65. Nessun identificativo individuale, nessun account o scheda individuale per il personale OPT.
- Le categorie trasversali sono sovrapponibili. Ciascun conteggio è non negativo e non superiore al totale. Se la ripartizione per genere viene dichiarata, entrambe le categorie devono essere presenti e sommare al totale. Se si dichiara la nuova ripartizione per età, tutte e quattro le fasce devono essere presenti e la loro somma non può superare il totale.
- La fascia >65 riprende la dicitura del piano operativo e non implica che chi ha 65 anni debba essere classificato in questa fascia. In attesa della decisione del Banco, il residuo non viene imputato automaticamente: la somma per età può essere inferiore al totale. Non è una classificazione ufficiale approvata. Non riclassificare automaticamente il valore storico >=65 né suddividere 18–64 senza evidenza.
- **Aggiornamento V36.9:** nell'interfaccia e nelle esportazioni l'ultima fascia si chiama «65 anni e oltre» (i 65enni vi rientrano). È una convenzione provvisoria del team, da confermare con il committente; sostituisce il punto sopra. I dati già salvati non vengono riclassificati.
- Le nuove colonne sono nullable. Costruttori V34 conservati; dati mancanti = null, non zero. Il database H2 di sviluppo è aggiornato da Hibernate (`ddl-auto=update`); fare backup prima di migrare un database reale. Le schede personali utilizzano lo stesso tipo di conteggi: mapping persistente compatibile, adeguamento del loro workflow e tracciato nella fase REN.
- Manteniamo il numero dei nuclei familiari facoltativo già presente in V34. Non aggiungiamo campi rete pubblica/privata alla Sezione 1 fino alla conferma; non li confondiamo con la scheda personale.
- Nessuna imposizione di collegare ogni conteggio a una richiesta/appuntamento PICUS: il referente dichiara attività realmente svolte anche fuori dal flusso richieste, con verifica dell'idoneità storica della misura tramite il contratto G2 preesistente. L'idoneità non prova che una singola persona abbia ricevuto la prestazione. Non sommare le persone uniche di misure diverse come se fossero individui distinti.

## Verifiche e decisioni aperte
- Eseguire `./mvnw clean verify` (Windows: `./mvnw.cmd clean verify`).
- Test nuovi: quadrature, valori negativi, overflow, dati legacy, persistenza, rendering e round trip MVC, isolamento OPT e consultazione Banco; i test storici G1/G2 restano invariati.
- Confermare fascia dei 65 anni, periodicità, obbligatorietà delle ripartizioni e campi nuclei/rete con il committente. L'originale XLSX deve essere confrontato prima della chiusura formale; il presente intervento si basa sul Piano operativo V34 v2.0 e issue #30.
- Non chiudere formalmente US-MIS-05 prima della verifica con il committente e dell'integrazione dei branch.
