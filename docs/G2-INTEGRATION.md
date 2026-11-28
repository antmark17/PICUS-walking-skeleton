# G2 — Contratti e piano di integrazione

Data: 28 novembre 2026. Stato: piano di integrazione con avanzamento per incrementi.
Il catalogo G2 è ora implementato in `it.picus.catalog`; firme effettive,
compatibilità e verifiche sono in [G2-STEP-02-CATALOG.md](G2-STEP-02-CATALOG.md).
Le altre aree rimangono proposte per gli incrementi successivi.

## 1. Decisione di lavoro

G1 è considerato in sviluppo. G2 prosegue sulle parti indipendenti:
catalogo, geografia, disponibilità, ranking puro e dominio dei cicli di vita.
I servizi dipendenti dall'identità operatore saranno verificati con sostituti
soltanto nei test, fino all'integrazione dei contratti G1.

Non copiare `ActorRole`, `AuthenticatedActor`, `OperatorDirectory` o profili
G1 nei package di G2. Non usare reflection, ruoli come stringhe arbitrarie,
credenziali duplicate o implementazioni che autorizzano sempre per simulare
la presenza di G1. Un'operazione non integrata deve risultare indisponibile,
senza scritture parziali o risultati fittizi.

## 2. Confini e collocazione

| Responsabilità | Owner | Collegamento previsto |
|---|---|---|
| Identità, ruolo OPERATORE, account e anagrafiche | G1 | API pubbliche identity/organizations/operators |
| Catalogo, offerte, geografia e disponibilità | G2 | DTO e use case G2; nessuna entity esposta |
| Matching, proposte, incarichi e appuntamenti | G2 | Dominio/servizi G2; identità da G1 |
| Conteggi, schede, import e deduplicazione | G1 | Lookup read-only verso G2 |
| Controller, form, viste, CSS e JS | G3 | Use case G1/G2; nessun accesso a repository |
| Configurazione sicurezza | G1 | Adeguamenti coordinati per le nuove route |

Seguire la struttura esistente `api/application/domain/infrastructure`.
Il catalogo è separato in `it.picus.catalog` perché servirà richieste,
offerte e reporting; non dipende dal dominio Requests. Gli adapter che traducono contratti esterni
rimangono al confine, evitando dipendenze dal reporting nel dominio richieste.

Se un port locale G2 diventa necessario prima della disponibilità delle
API G1, definirlo solo per un bisogno effettivo dell'incremento. Non replicare
una directory pubblica parallela né aggiungere ora interfacce speculative.

## 3. API G1 osservate, ancora da convalidare

Fonte: oggetti Git già scaricati, letti con `git show`; nessun merge.
`origin/feature/operators-identity` è a `0897bdc`.
`origin/feature/opt-statistics` è a `ba74947` e contiene anche reporting.
Le firme seguenti sono reali su quei riferimenti, non presenti tutte in HEAD
e non considerate contratti definitivamente approvati.

| API | Firma osservata | Uso G2 |
|---|---|---|
| `identity.api.CurrentActorProvider` | `AuthenticatedActor currentActor()` | Attore server-side, contratto invariato |
| `identity.api.AuthenticatedActor` | Record con `username`, `role`, `Optional<UUID> organizationId`, `Optional<UUID> operatorId` | Risposta e conferma personali dopo integrazione; costruttore baseline a tre argomenti mantenuto da G1 |
| `organizations.api.OrganizationLookup` | `boolean existsById(UUID)`; `default Optional<OrganizationSummary> lookup(UUID)` | Verifica OPT e nome; il default vuoto non certifica l'esistenza di un profilo dettagliato |
| `operators.api.OperatorDirectory` | `Optional<OperatorSummary> findById(UUID)`; `List<OperatorSummary> listActive()` | Identità, attività e destinatario |

`OperatorSummary` contiene ID, nome/cognome, tipo, recapiti, `active`,
`organizationId`, `personalAccountEligible`.
Tipi osservati: `INTERNO_BANCO`, `ESTERNO_BANCO`, `ESTERNO_OPT`.
Per ESTERNO_OPT il destinatario è la OPT associata; niente account personale.
G2 conserva l'ID e gli attributi di offerta, non una copia dell'anagrafica.

`OrganizationSummary` contiene soltanto ID e nome: **non contiene il comune**.
Serve una collocazione territoriale G2 collegata all'organizationId,
con dati espliciti e regola di gestione concordata. Non dedurre il territorio
dal nome OPT o dagli UUID e non inventare geografia nelle anagrafiche G1.

## 4. API da esporre a G3

Nomi e operazioni delle aree future sono proposte del piano da concretizzare
a ogni incremento. Per il catalogo usare le API effettive dello step 2A.

| Area | Operazioni previste | Garanzie |
|---|---|---|
| Catalogo | Elenco attive, lookup per ID, crea/modifica/disattiva Banco | ID stabile; lookup storico anche per disattivate |
| Offerte | Consulta/salva offerta e disponibilità | OPT soltanto propria; identità verificata tramite G1 |
| Matching | `findCandidates(requestId)` | Banco; fasce, motivi, carico, disponibilità e destinatario |
| Proposte | Proponi, ricevute, accetta, rifiuta, ritira | Una proposta/incarico attivo; destinatario determinato server-side |
| Appuntamenti | Crea, conferma, pubblica, segnala, risolvi, riprogramma, completa | DTO distinti per richiedente ed erogatore |
| Richieste | API baseline più timeline, rifiuto e annullamento | Ownership, stati terminali e motivi codificati |

Le sei firme iniziali di `RequestUseCases` sono state mantenute e si è aggiunto
`submitRequestForMeasure(UUID)`. Il form esistente legge ora il catalogo.
Anche l'entry point testuale verifica che la misura sia attiva.
Non mantenere due fonti autorevoli del catalogo tra servizio e form.

Comandi con versione attesa dove necessaria; conflitti espliciti senza doppie
mutazioni. Nessun parametro client per ruolo, autore, proprietario o
destinatario. Per gli errori concordare con G3 validazione, 404 senza
divulgazione, accesso negato e conflitto equivalente a 409.

## 5. Reporting: adattamenti da predisporre all'integrazione

Su `origin/feature/opt-statistics` sono già presenti:

```java
// it.picus.reporting.api
public interface MeasureLookup {
    Optional<MeasureSummaryDto> findById(UUID measureId);
}

public interface CompletedActivityLookup {
    List<CompletedActivityDto> listForOperator(
            UUID operatorId, LocalDate from, LocalDate to);
}

public interface OptMeasureEligibilityLookup {
    boolean isReportable(
            UUID organizationId, UUID measureId, int year, int quarter);
}
```

G2 prepara prima query/API proprie. Quando il contratto G1 è approvato e
disponibile nel branch integrato, aggiungere un adapter di confine per ogni
contratto richiesto, senza riscrivere il dominio e senza copiare oggi i tipi
reporting in HEAD. Concordare collocazione degli adapter in modo da non
introdurre dipendenze circolari tra i moduli.

| Lookup | Dato e semantica da garantire |
|---|---|
| Misura | UUID, descrizione, active; recuperabilità delle misure storiche disattivate |
| Attività | Solo PERFORMED dell'operatore richiesto; date inclusive; ordine deterministico; nessun dato assistito |
| Offerta rendicontabile | Regola per OPT/misura/trimestre, compresa disattivazione e validità storica; da convalidare |
| Comune | API pubblica G2 per nome canonico e codice; adapter concordato verso G1 |

`CompletedActivityDto` osservato richiede appointmentId, requestId,
measureId, measureDescription, date, startTime, `Optional<LocalTime> endTime`,
ActivityMode, `Optional<String> municipality`, `Optional<UUID> requestingOptId`.
Il metodo `hasRequiredDetails()` richiede fine successiva all'inizio e comune
per IN_PERSON. Il piano G2 rende invece la fine appuntamento facoltativa:
**va chiarito come importare una prestazione senza ora finale**, senza
inventare durata o segnare come incompleta una prestazione legittima.

Il reporting osservato filtra misure attive nel suo servizio: il lookup G2
deve conservare i riferimenti storici; G1 deve convalidare come consentire
import/consultazione di prestazioni su misure disattivate successivamente.

G1 ha `MunicipalityLookup` sotto `reporting.application`, non nella API pubblica.
Non accedere a quel package dal dominio G2; chiedere promozione del contratto
o implementare l'adattamento nel confine di integrazione concordato.

Autorizzazione del lookup attività da definire esplicitamente: per l'import
personale ammettere solo l'operatore autenticato e abilitato; accesso Banco
solo se previsto dal caso d'uso condiviso. L'ID passato non basta ad autorizzare.
G1 mantiene import volontario e deduplicazione; G2 non scrive nelle schede.

I sostituti G1 osservati (`DemoReportingReferenceData`,
`DemoCompletedActivityLookup`, `DemoOptMeasureEligibilityLookup`) usano
`@Profile("demo")`. L'integrazione deve avere un solo bean reale per port:
non mascherare duplicati con `@Primary` e non avviare il rilascio integrato
con tali sostituti. Quello dei comuni va sostituito insieme al catalogo.

## 6. Persistenza e compatibilità

Nella baseline la richiesta salvava solo `misura_richiesta` testuale.
Lo step 2A ha aggiunto `measure_id` nullable e preservato il testo storico.
Strategia di evoluzione e riconciliazione:

1. Aggiungere catalogo con ID stabili e un riferimento misura inizialmente
   compatibile con le righe storiche; mantenere la descrizione storica.
2. Associare automaticamente solo i valori con corrispondenza non ambigua;
   elencare le righe non risolte e concordare il trattamento.
3. Richiedere una misura attiva per ogni nuovo invio, anche dall'API testuale.
4. Confrontare conteggi, UUID, ownership, stato e descrizione prima/dopo su
   una copia del DB; nessuna cancellazione per forzare lo schema.
5. Evolvere mapper, test delle colonne e form insieme ai contratti concordati.

La riconciliazione automatica resta da concordare e non è stata eseguita.
L'upgrade additivo dello step 2A è stato verificato con un DB file baseline
e un riavvio, come documentato nel relativo report. `ddl-auto=update` da solo
non costituisce una strategia completa di migrazione per database differenti.

Prima delle proposte, progettare lock sull'aggregato richiesta e gestione
della versione coerente con il mapper, che oggi ricostruisce una nuova entity
a ogni salvataggio. Un campo `@Version` aggiunto solo alla entity non basta
se la versione attesa si perde nella conversione.

Tutti i comandi che creano/chiudono proposta, incarico o appuntamento devono
acquisire la stessa protezione della richiesta. Verificare con transazioni
concorrenti reali sul DB e non soltanto con mock o pulsanti disabilitati.

## 7. Stati e invarianti da implementare

| Oggetto | Stati previsti |
|---|---|
| Richiesta | DA_VALUTARE, IN_ELABORAZIONE, COMPLETATA, ANNULLATA, RIFIUTATA |
| Proposta/incarico | PENDING, ACCEPTED, DECLINED, WITHDRAWN, CLOSED |
| Appuntamento | PENDING_CONFIRMATION, CONFIRMED, PUBLISHED, PERFORMED, CANCELLED, SUPERSEDED |
| Segnalazione | OPEN, RESOLVED, DISMISSED |

Le fasi intermedie non diventano stati arbitrari della richiesta.
Accettazione mantiene l'incarico attivo fino a chiusura/revoca.
Rifiuto proposta e annullamento singolo appuntamento non chiudono la richiesta.
Solo Banco verifica la prestazione: PERFORMED, COMPLETATA, chiusura incarico
e audit devono essere atomici, dopo data/ora e senza segnalazioni bloccanti.

Conferma erogatore precede pubblicazione Banco. La frase ambigua del PDF
p.12 sugli appuntamenti «non pubblicati» richiede chiarimento: non va usata
per impedire la conferma PENDING_CONFIRMATION → CONFIRMED prevista a p.4/11.

## 8. Sequenza e verifiche di integrazione

| Incremento | Indipendente da G1 nuovo | Da verificare alla consegna |
|---|---|---|
| Catalogo | Sì, con identità BANCO/OPT baseline | Misure attive e storiche; compatibilità invio e lookup |
| Territorio/offerte/disponibilità | Parte OPT; identità operatore resta dipendente | Intervalli, ownership, ID condivisi e anagrafica reale |
| Ranking | Sì, policy pura con input espliciti | Cinque fasce provider, filtri, carico, confinanza non transitiva |
| Matching/proposte | Parte dominio con test isolati | Directory reale, ruolo/destinatario, concorrenza, audit |
| Appuntamenti ed esito | Parte dominio con test isolati | Attore reale, conferma/pubblicazione, rollback e visibilità |
| Reporting e MVC | No, collegamento effettivo con G1/G3 | Un solo bean per port; niente dati demo fittizi; flussi browser |

Prima dell'integrazione finale: fetch riuscito, verifica SHA G1 approvati,
test delle sei API baseline anche dopo l'estensione dell'attore, disabilitazione
stub, suite congiunta, controllo ID seed, restart, concorrenza e collaudo UI.
Le fixture G2 restano in `src/test`; nessuno stub production per sbloccare G1.

## 9. Decisioni da raccogliere quando necessarie

| Quando | Decisione |
|---|---|
| Catalogo | Misure demo o ufficiali; nomi/descrizioni; quali ammettono remoto; trattamento stringhe storiche |
| Offerte | Attivazione diretta OPT o approvazione Banco; chi gestisce sede/territorio OPT |
| Ranking | Conferma priorità del piano e finestra carico futuri/in corso |
| Proposte | Definizione ciclo di ricerca, indisponibilità e motivi codificati |
| Appuntamenti | Fuso di riferimento, validazione disponibilità, gestione warning sovrapposizioni |
| Variazioni | Regole di risoluzione segnalazioni, sostituzione e annullamento |
| Reporting | Ora finale facoltativa, misura inattiva storica, validità trimestrale offerta, collocazione port comuni |
| Integrazione Git | Branch target condiviso, SHA G1 pronti e CI sulle PR verso integration |

Le decisioni del committente restano aperte dove indicate dal piano.
Non si richiedono tutte insieme: ogni step raccoglie solo quelle che ne
condizionano l'implementazione.
