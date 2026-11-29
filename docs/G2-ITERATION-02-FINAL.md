# PICUS — Gruppo 2 Requests — Iterazione 02

## Stato finale dell'implementazione

Data di chiusura operativa: 29 novembre 2026.

- Repository: `PICUS-walking-skeleton`
- Branch di lavoro: `feature/g2-requests-iteration-2`
- Commit applicativo conclusivo: `8b35a49 feat(requests): integrate professional providers and reporting`
- Integrazione locale G1: `b472b7b merge: integrate G1 identity and reporting contracts`
- Stato remoto al momento della chiusura: branch locale avanti di 7 commit rispetto a `origin/feature/g2-requests-iteration-2`
- Push, Pull Request e merge remoto: non eseguiti

Il perimetro del Gruppo 2 è stato completato sul backend preservando il flusso Requests già funzionante e utilizzando i contratti pubblici di G1. Il lavoro di presentazione e interfaccia di G3 non è stato duplicato.

## Decisioni funzionali applicate

1. Le OPT continuano a pubblicare offerte associate alla propria organizzazione.
2. Gli operatori abilitati gestiscono autonomamente le offerte personali `PROGRAM_OPERATOR`.
3. Il Banco approva, rifiuta o sospende tutte le offerte professionali.
4. Il canale `PICUS_REMOTE` è configurato e amministrato dal Banco, ma usa un operatore reale e attivo come destinatario.
5. Un operatore può avere, per la stessa misura, un'offerta personale e una remota distinte tramite identità tipizzata.
6. `PROGRAM_OPERATOR` e `PICUS_REMOTE` dello stesso operatore condividono calendario e carico: la diversa tipologia non consente sovrapposizioni.
7. Il Centro PICUS remoto ammette esclusivamente modalità `REMOTE` e non possiede un comune di erogazione.
8. Ogni selezione di offerta, destinatario e identità dell'erogatore viene ricontrollata lato server prima di proposta, accettazione e appuntamento.

## Avanzamento degli step operativi

| Step | Risultato | Stato |
|---|---|---|
| 1 — contratti e integrazione | Integrati localmente i contratti G1 per identità operatore, directory e reporting; verificati i punti di contatto con G3 senza importarne responsabilità | Completato |
| 2 — offerte professionali | Creato il ciclo completo delle offerte `PROGRAM_OPERATOR` e `PICUS_REMOTE`, con autorizzazioni, approvazione Banco, versionamento, audit e persistenza | Completato |
| 3 — matching | Collegate le tre sorgenti reali e applicate le cinque fasce di ranking previste | Completato |
| 4 — proposta e inbox | Generalizzata la selezione da OPT-only a erogatore tipizzato; risolto l'operatore autenticato come destinatario reale | Completato |
| 5 — appuntamenti | Generalizzati controllo offerta, lock calendario, conferma e pubblicazione per OPT, operatore e Centro PICUS remoto | Completato |
| 6 — lifecycle | Estesi sostituzione, cancellazione, completamento, segnalazioni e riapertura ricerca agli erogatori professionali | Completato |
| 7 — reporting | Sostituiti gli stub fuori dal profilo demo con adattatori reali verso catalogo, territorio, attività concluse e storico offerte OPT | Completato |
| 8 — revisione e consegna | Eseguiti controllo statico, verifica del diff e consolidamento locale; prodotto questo unico documento finale | Completato, test Maven rinviati |

## Offerte professionali

È stato introdotto un aggregato separato `ProfessionalOffer` per non alterare lo schema e il comportamento stabile delle offerte OPT. L'identità dell'erogatore è composta da `ProviderKind` e UUID dell'operatore, evitando collisioni tra offerte personali, remote e organizzazioni.

Funzionalità implementate:

- invio e aggiornamento dell'offerta personale da parte dell'operatore autenticato;
- registrazione e aggiornamento del canale remoto da parte del Banco;
- approvazione, rifiuto motivato e sospensione;
- riapprovazione obbligatoria dopo una modifica;
- unicità per tipo erogatore, operatore e misura;
- optimistic locking e traduzione dei conflitti concorrenti;
- audit append-only con versione, stato, attore, ruolo, istante e motivazione;
- validazione di misura attiva, compatibilità remota, comune e sede;
- controllo dell'idoneità dell'operatore attraverso `OperatorDirectory`;
- persistenza JPA delle offerte, disponibilità settimanali, indisponibilità ed eventi.

Gli operatori personali validi sono solo quelli attivi, dichiarati idonei all'account personale e appartenenti a una tipologia G1 che ammette tale account. Gli operatori esterni di una OPT non vengono trasformati impropriamente in erogatori personali.

## Matching a cinque fasce

Le sorgenti concrete sono ora:

- `OPT` tramite le offerte organizzative già esistenti;
- `PROGRAM_OPERATOR` tramite le offerte professionali personali;
- `PICUS_REMOTE` tramite le offerte remote amministrate dal Banco.

L'ordinamento applicato è:

1. OPT locale;
2. operatore di programma locale;
3. altra OPT;
4. altro operatore di programma;
5. Centro PICUS remoto.

Il fallback remoto resta separato dalla lista territoriale. Il carico viene confrontato solo quando è disponibile per tutti i candidati della ricerca; in caso contrario l'output dichiara esplicitamente l'incompletezza del criterio, senza inventare valori zero.

Le identità del destinatario sono validate come segue:

- `OPT` → `OPT_ORGANIZATION` con lo stesso UUID;
- `PROGRAM_OPERATOR` → `PROGRAM_OPERATOR` con lo stesso UUID operatore;
- `PICUS_REMOTE` → `PROGRAM_OPERATOR` con lo stesso UUID operatore responsabile.

## Proposte e destinatario autenticato

`ProposalService` non dipende più da un'offerta esclusivamente OPT. Il nuovo contratto `ProviderSelectionLookup` blocca e restituisce un'offerta attraverso l'identità tipizzata attesa.

Prima di creare o accettare una proposta vengono verificati:

- presenza del candidato nella ricerca corrente;
- versione dell'offerta;
- misura richiesta;
- identità tipizzata dell'erogatore;
- destinatario effettivo;
- stato attivo e approvato;
- ordine del ranking o motivazione esplicita della scelta operativa del Banco;
- esclusione degli erogatori già tentati nel ciclo corrente.

`OptProposalRecipientProvider` conserva il comportamento OPT e aggiunge la risoluzione sicura dell'operatore personale autenticato tramite `operatorId` e `OperatorDirectory`.

## Appuntamenti, calendario e lifecycle

Il flusso appuntamenti opera ora su un contratto comune per tutti gli erogatori. Le verifiche includono modalità, disponibilità, indisponibilità, comune, sede o link remoto, versione dell'offerta, incarico accettato e destinatario.

Il lock del calendario è applicato:

- sul territorio/offerta OPT per gli erogatori organizzativi;
- su tutte le offerte professionali dello stesso operatore per `PROGRAM_OPERATOR` e `PICUS_REMOTE`.

In questo modo un appuntamento personale e uno del Centro PICUS remoto non possono utilizzare contemporaneamente lo stesso professionista. Anche il carico attivo e le attività svolte sono aggregati senza doppio conteggio tra le due tipologie professionali.

Il lifecycle coordinato continua a gestire nella stessa transazione richiesta, proposta/incarico, appuntamento ed eventi. Sono coperti completamento verificato, annullamento appuntamento, sostituzione erogatore, annullamento o rifiuto richiesta, risoluzione delle segnalazioni e riapertura della ricerca.

La vista pubblicata dell'appuntamento espone anche la versione, necessaria per segnalazioni e modifiche concorrenti affidabili.

## Reporting reale G1–G2

Fuori dal profilo `demo`, `ReportingIntegrationConfiguration` collega i servizi G1 ai dati reali del Gruppo 2:

- catalogo G2 → descrizione e stato storico della misura;
- territorio G2 → nome canonico del comune, con rifiuto delle corrispondenze ambigue;
- appuntamenti conclusi G2 → attività svolte dell'operatore;
- storico approvazioni offerte OPT G2 → ammissibilità della misura nel trimestre.

L'adattatore delle attività converte correttamente il limite finale inclusivo richiesto da G1 nel limite esclusivo usato da G2. Autorizzazioni ed eccezioni del servizio sorgente non vengono intercettate o attenuate.

L'ammissibilità trimestrale non dipende dal solo stato attuale dell'offerta: ricostruisce gli intervalli di approvazione dagli eventi storici. Una misura sospesa oggi resta quindi rendicontabile nel trimestre in cui era effettivamente approvata.

## Principali file introdotti

### API e applicazione

- `providers/api/ProfessionalOffer*`
- `providers/api/ProviderSelectionLookup.java`
- `providers/api/ProviderCalendarLookup.java`
- `providers/api/OptMeasureReportingLookup.java`
- `providers/application/ProfessionalOfferService.java`
- `providers/application/ProviderIntegrationService.java`
- `integration/ReportingIntegrationConfiguration.java`

### Dominio e persistenza

- `providers/domain/ProfessionalOffer.java`
- `providers/domain/ProfessionalOfferEvent.java`
- `providers/domain/ProfessionalOfferRepository.java`
- `providers/infrastructure/ProfessionalOfferEntity.java`
- `providers/infrastructure/ProfessionalOfferEventEntity.java`
- repository Spring Data e adapter JPA associati.

### Matching

- `matching/infrastructure/ProgramOperatorCandidateSource.java`
- `matching/infrastructure/PicusRemoteCandidateSource.java`

## Verifiche predisposte

Sono stati aggiunti o aggiornati test per:

- autorizzazioni e idoneità delle offerte personali;
- gestione Banco del canale remoto;
- vincoli remoto-only e assenza del comune per PICUS remoto;
- unicità, ownership, versioni e riapprovazione;
- audit e lock condiviso del calendario professionale;
- matching completo con tutte le sorgenti reali;
- flusso end-to-end operatore: offerta, approvazione, matching, proposta, accettazione, appuntamento, conferma e pubblicazione;
- risoluzione del destinatario autenticato;
- adattatori di reporting, confini trimestrali e autorizzazioni;
- ammissibilità trimestrale basata sullo storico delle approvazioni.

La repository contiene 80 classi di test complessive. Su indicazione del committente, l'esecuzione Maven è stata rinviata alla fine degli step. Il tentativo conclusivo di `clean verify` del 29 novembre 2026 non ha avviato la build: dopo avere reindirizzato la cache Maven in un percorso scrivibile, il Wrapper non ha potuto scaricare Maven perché `repo.maven.apache.org` non è risolvibile dalla rete dell'ambiente Work. Inoltre non è stato rilevato un JDK installato nei percorsi disponibili. Pertanto non viene dichiarato alcun esito verde non verificato.

## Comando di collaudo finale

Da PowerShell, con JDK 21 disponibile:

```powershell
cd "C:\Users\Gennaro\Documents\ChatGPT\GRUPPO 2 REQUEST\PICUS-walking-skeleton"
.\mvnw.cmd clean verify
```

In caso di esito positivo, verificare infine:

```powershell
git status
git log -5 --oneline
git rev-list --left-right --count origin/feature/g2-requests-iteration-2...HEAD
```

## Condizioni prima della pubblicazione

Prima di qualsiasi push devono essere soddisfatte entrambe le condizioni:

1. `clean verify` completato con JDK 21;
2. autorizzazione esplicita del proprietario della repository.

Alla data di questo documento non sono stati eseguiti push, Pull Request o merge verso branch remoti.
