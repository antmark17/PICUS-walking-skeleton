
# PICUS - Gruppo 1

## Seconda iterazione: Identity, Operators e Reporting

### 1. Obiettivo

Il Gruppo 1 gestisce:

- Autenticazione e autorizzazione.
- Identificazione degli utenti e delle organizzazioni.
- Anagrafica degli operatori.
- Account personali degli operatori abilitati.
- Rendicontazione trimestrale degli operatori.
- Statistiche aggregate delle organizzazioni OPT.
- Revisione delle rendicontazioni da parte del Banco.
- Esportazione delle schede in PDF e CSV.

Il sistema adotta un'architettura a monolite modulare.

I moduli comunicano tramite contratti pubblici,
senza accedere direttamente ai repository o alle
entita JPA degli altri moduli.

---

## 2. Stack tecnologico

- Java 21
- Spring Boot 3.5.16
- Spring Security
- Spring MVC
- Thymeleaf
- Spring Data JPA
- Hibernate
- H2 persistente su file
- Maven Wrapper
- JUnit 5
- MockMvc
- Apache PDFBox

---

## 3. Moduli di competenza

```text
it.picus
├── identity
├── organizations
├── operators
└── reporting
    ├── api
    ├── application
    ├── domain
    └── infrastructure
        ├── persistence
        ├── export
        └── stub
```

I controller MVC devono utilizzare le API pubbliche.

Non devono utilizzare direttamente i repository
o le entita persistenti del modulo Reporting.

---

## 4. Ruoli e autenticazione

Sono disponibili tre ruoli:

| Ruolo | Responsabilita |
|---|---|
| BANCO | Consultazione e verifica |
| OPT | Gestione delle proprie statistiche |
| OPERATORE | Rendicontazione personale |

### Redirect dopo il login

| Ruolo | Destinazione |
|---|---|
| BANCO | /banco/requests |
| OPT | /opt/requests |
| OPERATORE | /operator/dashboard |

### Sicurezza HTTP

- GET /login: pagina pubblica.
- POST /login: autenticazione.
- POST /logout: invalidazione della sessione.
- /banco/**: riservato al BANCO.
- /opt/**: riservato alle OPT.
- /operator/**: riservato agli operatori.
- Protezione CSRF attiva.
- Controlli di autorizzazione anche nei servizi.

Le destinazioni e le viste MVC devono essere
coordinate con il Gruppo 3.

---

## 5. Identificazione dell'utente corrente

Package:

it.picus.identity.api

Contratto:

```java
public interface CurrentActorProvider {

    AuthenticatedActor currentActor();
}
```

AuthenticatedActor contiene:

- username
- role
- organizationId
- operatorId

Invarianti:

- BANCO: nessun organizationId o operatorId.
- OPT: organizationId obbligatorio.
- OPERATORE: operatorId obbligatorio.

Gli identificativi dell'utente autenticato
devono essere ricavati lato server.

Non devono essere accettati dal browser
come identificativi del proprietario.

---

## 6. Anagrafica operatori

Package:

it.picus.operators.api

Tipologie:

- INTERNO_BANCO
- ESTERNO_BANCO
- ESTERNO_OPT

Soltanto gli operatori interni ed esterni
del Banco possono avere un account personale.

Gli operatori esterni OPT sono associati
alla rispettiva organizzazione.

Un operatore disattivato non puo autenticarsi.

Le sessioni degli operatori vengono controllate
anche successivamente al login.

### Contratto pubblico

```java
public interface OperatorDirectory {

    Optional<OperatorSummary> findById(UUID id);

    List<OperatorSummary> listActive();
}
```

Il contratto permette agli altri moduli di
consultare l'anagrafica degli operatori.

Non permette di modificare direttamente
le entita persistenti.

---

## 7. Organizzazioni

Package:

it.picus.organizations.api

Contratto principale:

```java
public interface OrganizationLookup {

    boolean existsById(UUID id);

    default Optional<OrganizationSummary> lookup(UUID id) {
        return Optional.empty();
    }
}
```

L'organizzazione proprietaria delle statistiche
OPT viene ricavata dall'attore autenticato.

---

## 8. Rendicontazione trimestrale operatori

Package:

it.picus.reporting.api

Contratto pubblico:

QuarterlyReportUseCases

### Operazioni riservate agli operatori

```java
ReportSummaryDto createDraft(int year, int quarter);

List<ReportSummaryDto> listMine();

ReportDetailDto getMine(UUID reportId);

ReportDetailDto saveDraft(
    UUID reportId,
    SaveQuarterlyReportCommand command
);

List<CompletedActivityDto> listImportableActivities(
    UUID reportId
);

ImportResultDto importActivities(
    UUID reportId,
    ImportActivitiesCommand command
);

ReportDetailDto submit(
    UUID reportId,
    long expectedVersion,
    boolean accuracyConfirmed
);
```

L'operatore puo accedere esclusivamente
alle proprie schede.

La rendicontazione e univoca per:

- operatore;
- anno;
- trimestre.

### Operazioni riservate al Banco

```java
List<ReportInboxItemDto> listReceived(
    ReportFilter filter
);

ReportDetailDto getReceived(UUID reportId);

ReportSummaryDto startReview(
    UUID reportId,
    long expectedVersion
);

ReportSummaryDto returnForCorrection(
    UUID reportId,
    long expectedVersion,
    CorrectionReason reason
);

ReportSummaryDto verify(
    UUID reportId,
    long expectedVersion
);
```

### Operazioni condivise

```java
List<ReportRevisionDto> listRevisions(
    UUID reportId
);

ExportedReport export(
    UUID reportId,
    ReportExportFormat format
);
```

Le operazioni condivise rispettano comunque
i controlli di ruolo e ownership.

Il Banco non puo consultare il contenuto
delle bozze non ancora inviate.

---

## 9. Ciclo di vita della rendicontazione

Stati disponibili:

- BOZZA
- INVIATA
- IN_VERIFICA
- DA_CORREGGERE
- VERIFICATA

```mermaid
stateDiagram-v2
    [*] --> BOZZA
    BOZZA --> INVIATA: Invio operatore
    INVIATA --> IN_VERIFICA: Presa in carico Banco
    IN_VERIFICA --> DA_CORREGGERE: Richiesta correzione
    DA_CORREGGERE --> INVIATA: Reinvio operatore
    IN_VERIFICA --> VERIFICATA: Verifica definitiva
    VERIFICATA --> [*]
```

Regole:

- BOZZA e DA_CORREGGERE sono modificabili
  dall'operatore proprietario.
- Ogni invio genera una revisione immutabile.
- Il Banco consulta l'ultima revisione inviata.
- Le correzioni non ancora trasmesse
  rimangono riservate all'operatore.
- Una scheda VERIFICATA non e modificabile.
- L'invio richiede conferma di accuratezza.
- Le transizioni non valide vengono respinte.

---

## 10. Attivita rendicontabili

Sono previste due origini:

- DIRECT: attivita inserita manualmente.
- PICUS: attivita importata da appuntamenti.

Modalita:

- IN_PERSON
- REMOTE

Tipologia beneficiari:

- INDIVIDUAL
- FAMILY
- COLLECTIVE

Vincoli principali:

- Data appartenente al trimestre.
- Data non futura.
- Orario finale successivo a quello iniziale.
- Comune obbligatorio per attivita in presenza.
- Conteggi non negativi.
- Nessuna duplicazione dello stesso appuntamento
  nella medesima scheda.

Le informazioni provenienti dagli appuntamenti
PICUS vengono recuperate tramite un contratto
di sola lettura.

L'importazione non modifica gli appuntamenti
o le richieste originali.

---

## 11. Statistiche aggregate dei beneficiari

Conteggi obbligatori:

- totalDistinctBeneficiaries
- withDisability
- thirdCountryNationals
- foreignersAndMinorities
- homeless

Conteggi facoltativi:

- minors
- adults18To64
- seniors65Plus
- familyUnits

Regole:

- I conteggi non possono essere negativi.
- Le categorie non possono superare il totale
  secondo le validazioni attualmente implementate.
- Le categorie possono sovrapporsi.
- La somma delle categorie non rappresenta
  necessariamente il totale dei beneficiari.
- Le partecipazioni alle attivita sono distinte
  dal totale dichiarato dei beneficiari unici.

La semantica definitiva delle categorie opzionali,
in particolare dei nuclei familiari, deve essere
confermata con il committente.

Non devono essere registrati dati identificativi
dei singoli beneficiari.

---

## 12. Statistiche trimestrali OPT

Package:

it.picus.reporting.api

Contratto pubblico:

```java
public interface OptStatisticsUseCases {

    OptMeasureStatisticsDto saveForMeasure(
        UUID measureId,
        int year,
        int quarter,
        SaveOptStatisticsCommand command
    );

    List<OptMeasureStatisticsDto> listMine();

    List<OptMeasureStatisticsDto> listForBanco(
        OptStatisticsFilter filter
    );
}
```

Ogni registrazione e univoca per:

- organizationId
- measureId
- year
- quarter

L'organizationId viene ricavato dall'attore
autenticato e non dal form.

### Comando di salvataggio

```java
public record SaveOptStatisticsCommand(
    Long expectedVersion,
    BeneficiaryStatisticsDto statistics
) {}
```

- expectedVersion null: creazione.
- expectedVersion valorizzata: aggiornamento.

La creazione di una registrazione gia esistente
viene respinta.

L'aggiornamento con una versione obsoleta
viene respinto.

### Filtri Banco

```java
public record OptStatisticsFilter(
    int year,
    int quarter,
    UUID organizationId,
    UUID measureId
) {}
```

Anno e trimestre sono obbligatori.

Organizzazione e misura sono facoltative.

### Autorizzazioni

- OPT: creazione e modifica dei propri conteggi.
- OPT: consultazione esclusiva dei propri conteggi.
- BANCO: consultazione tramite filtri.
- OPERATORE: nessun accesso alle statistiche OPT.

Le statistiche OPT sono separate dalle
rendicontazioni personali degli operatori.

---

## 13. Contratti di integrazione con G2

Il Gruppo 2 deve fornire le implementazioni
reali dei contratti di lettura.

### Catalogo misure

```java
public interface MeasureLookup {

    Optional<MeasureSummaryDto> findById(UUID measureId);
}
```

MeasureSummaryDto contiene:

- id
- description
- active

### Appuntamenti completati

```java
public interface CompletedActivityLookup {

    List<CompletedActivityDto> listForOperator(
        UUID operatorId,
        LocalDate from,
        LocalDate to
    );
}
```

Il risultato deve contenere soltanto
appuntamenti completati, assegnati all'operatore
richiesto e appartenenti al periodo indicato.

Il DTO contiene identificativi di appuntamento,
richiesta e misura, data, orari, modalita
ed eventuale comune e OPT richiedente.

Non deve contenere dati identificativi
dei beneficiari.

### Idoneita delle misure OPT

```java
public interface OptMeasureEligibilityLookup {

    boolean isReportable(
        UUID organizationId,
        UUID measureId,
        int year,
        int quarter
    );
}
```

Il contratto verifica se una OPT puo
rendicontare una misura nel periodo indicato.

Le regole relative ad attivazione, approvazione,
disattivazione e periodi storici devono essere
concordate con G2.

### Stub dimostrativi attuali

- DemoReportingReferenceData
- DemoCompletedActivityLookup
- DemoOptMeasureEligibilityLookup

Gli stub sono attivi esclusivamente
con il profilo demo.

Le implementazioni reali non devono convivere
come bean ambigui con gli stub.

In assenza dei contratti necessari,
le operazioni dipendenti vengono bloccate.

Rimane da collegare anche il servizio interno
MunicipalityLookup per la validazione dei comuni.

---

## 14. Indicazioni per G3 - MVC e Thymeleaf

Le viste devono utilizzare i DTO restituiti
dai casi d'uso pubblici.

Non devono esporre direttamente le entita JPA.

### Viste operatore

- Dashboard personale.
- Elenco rendicontazioni.
- Creazione scheda trimestrale.
- Modifica bozza.
- Inserimento attivita dirette.
- Importazione appuntamenti completati.
- Inserimento statistiche aggregate.
- Conferma di accuratezza.
- Invio e reinvio.
- Consultazione delle revisioni.
- Esportazione PDF e CSV.

### Viste Banco

- Elenco rendicontazioni e filtri.
- Distinzione tra schede mancanti,
  non inviate e ricevute.
- Dettaglio ultima revisione inviata.
- Presa in carico.
- Richiesta di correzione.
- Verifica definitiva.
- Consultazione dello storico.
- Esportazione PDF e CSV.
- Consultazione statistiche OPT.

### Viste OPT

- Selezione della misura rendicontabile.
- Selezione anno e trimestre.
- Inserimento conteggi aggregati.
- Consultazione delle proprie registrazioni.
- Aggiornamento dei conteggi esistenti.

L'elenco delle misure selezionabili deve
essere coordinato con G2.

### Gestione dei form

- Includere il token CSRF.
- Non inviare l'identificativo del proprietario
  come fonte di autorizzazione.
- Trasmettere expectedVersion quando richiesta.
- Gestire errori di validazione.
- Disabilitare le azioni non consentite
  nello stato corrente.

La disabilitazione dei pulsanti nella UI
non sostituisce i controlli lato server.

### Gestione degli errori HTTP da integrare

| Condizione | Risposta prevista |
|---|---|
| AccessDeniedException | 403 |
| ReportNotFoundException | 404 |
| OptimisticLockingFailureException | 409 |
| IllegalArgumentException | 400 |
| Transizione di stato non valida | 409 |

La gestione delle eccezioni nei controller
deve essere coordinata durante l'integrazione.

Non mostrare stack trace o dettagli interni
del database all'utente.

---

## 15. Persistenza e concorrenza

Tabelle principali introdotte:

- operators
- operator_accounts
- quarterly_reports
- report_activities
- report_revisions
- report_revision_activities
- report_reviews
- opt_measure_statistics

Le registrazioni utilizzano identificativi UUID.

La concorrenza viene gestita mediante:

- Optimistic locking con @Version.
- Verifica della versione attesa.
- Vincoli di unicita nel database.
- Transazioni Spring.
- Rollback in caso di conflitto.

Le revisioni gia inviate vengono conservate.

La persistenza e verificata anche mediante
riapertura di database H2 temporanei su file.

---

## 16. Esportazione

Formati disponibili:

- PDF
- CSV

Il risultato viene restituito tramite:

```java
public record ExportedReport(
    String filename,
    String contentType,
    byte[] content
) {}
```

Il controller deve impostare gli header HTTP
appropriati per il download.

L'operatore puo esportare le proprie schede.

Il Banco puo esportare esclusivamente
rendicontazioni gia inviate.

Il layout PDF attuale e tecnico e provvisorio,
in attesa del modello ufficiale.

---

## 17. Collaudo

Comando macOS/Linux:

```bash
./mvnw clean verify
```

Comando Windows PowerShell:

```powershell
.\mvnw.cmd clean verify
```

Evoluzione della suite:

| Fase | Numero test |
|---|---:|
| Walking Skeleton iniziale | 94 |
| Identity e Operators | 146 |
| Quarterly Reporting | 228 |
| Statistiche OPT | 270 |
| Collaudo complessivo | 272 attesi |

Copertura funzionale:

- Autenticazione e autorizzazioni.
- Account operatori e disattivazione.
- Ownership.
- Validazioni di dominio.
- Transizioni di stato.
- Revisioni immutabili.
- Riservatezza delle bozze.
- Importazione senza duplicati.
- Esportazione PDF e CSV.
- Persistenza H2.
- Concorrenza tra transazioni.
- Statistiche aggregate OPT.

La verifica end-to-end delle nuove viste
e dei servizi reali G2 resta da effettuare.

---

## 18. Branch di sviluppo

- feature/operators-identity
- feature/quarterly-reporting
- feature/opt-statistics

I branch sono cumulativi.

feature/opt-statistics comprende anche
le implementazioni dei due branch precedenti.

L'integrazione deve essere coordinata
sul branch integration/sprint-02.

Non effettuare merge autonomi su main.

---

## 19. Attivita residue di integrazione

- Collegamento del catalogo reale delle misure.
- Collegamento degli appuntamenti completati.
- Collegamento delle misure erogate dalle OPT.
- Validazione dei comuni tramite dati reali.
- Collegamento delle viste MVC di G3.
- Gestione HTTP delle eccezioni.
- Verifica del modello ufficiale di rendicontazione.
- Conferma delle regole di business provvisorie.
- Collaudo end-to-end dei tre gruppi.

Il backend G1 non sostituisce il collaudo
dell'applicazione integrata.
