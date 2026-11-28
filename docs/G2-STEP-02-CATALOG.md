# G2 — Step 2A: catalogo dimostrativo persistente

Data: 28 novembre 2026. Branch: `feature/g2-requests-iteration-2`.
Baseline Git: `5107ce8`; modifiche locali non ancora committate.

## 1. Fonte e dati dimostrativi

Nei materiali esaminati non è stato individuato un catalogo completo con
codici, descrizioni e compatibilità definitive. `PICUS_Attività_01.pdf`
(Analisi del contesto e degli stakeholder, p.1, copia GECA) cita come esempi
sostegno psicologico, sostegno scolastico e orientamento ai servizi. A p.2
cita anche le visite online degli psicologi del Centro.

Su autorizzazione dell'utente si utilizzano questi tre nomi come base
dimostrativa. Descrizioni e flag remoto del seed sono dati provvisori, non
una dichiarazione di catalogo ufficiale o di servizi realmente disponibili.

| ID stabile | Nome | Attiva inizialmente | Remoto dimostrativo |
|---|---|---|---|
| `77000000-0000-4000-8000-000000000001` | Sostegno psicologico | Sì | Sì |
| `77000000-0000-4000-8000-000000000002` | Sostegno scolastico | Sì | No |
| `77000000-0000-4000-8000-000000000003` | Orientamento ai servizi | Sì | Sì |

`DemoCatalogSeed` inserisce soltanto gli ID mancanti. Il riavvio non
riattiva una misura disattivata e non sovrascrive modifiche del Banco.
Il primo ID coincide con quello dimostrativo osservato nel riferimento
reporting G1: la corrispondenza definitiva va confermata all'integrazione.

Il seed locale si controlla con `picus.catalog.demo-enabled`.
Per disabilitarlo usare `--picus.catalog.demo-enabled=false` all'avvio,
oppure una configurazione di deployment equivalente. Disabilitarlo non
elimina i dati già persistiti. Un conflitto sui nomi riservati al seed
richiede una riconciliazione esplicita, non una sovrascrittura automatica.

## 2. Implementazione e confini

Nuovo modulo G2 `it.picus.catalog`, con `api`, `application`, `domain` e
`infrastructure`. La separazione è motivata dai consumatori distinti:
richieste, future offerte e adapter reporting. Il dominio catalogo non
dipende da Requests o Reporting e non espone entity JPA.

| Responsabilità | File principali |
|---|---|
| Contratti | `catalog/api/CatalogUseCases.java`, `MeasureLookup.java`, `MeasureView.java`, `MeasureCommand.java` |
| Servizio e sicurezza | `catalog/application/CatalogService.java` |
| Seed persistente | `catalog/application/DemoCatalogSeed.java` |
| Dominio/porta | `catalog/domain/Measure.java`, `MeasureRepository.java` |
| JPA | `catalog/infrastructure/MeasureEntity.java`, `SpringDataMeasureRepository.java`, `JpaMeasureRepositoryAdapter.java` |
| Collegamento richieste | `requests/application/RequestService.java`, dominio, entity e mapper richiesta |
| Collegamento form esistente | `requests/web/OptNewRequestController.java` |

Nome obbligatorio fino a 120 caratteri; descrizione obbligatoria fino a 2000.
Nome normalizzato con strip e chiave in minuscolo `Locale.ROOT`, univoca
anche per misure disattivate. Non è previsto un servizio di eliminazione.

Le modifiche richiedono la versione attesa; la versione attraversa dominio
e mapper. `@Version` e vincolo univoco sono verificati sul DB anche oltre
ai controlli del servizio. I conflitti sono esposti come
`CatalogConflictException`; G3 ne mapperà il feedback amministrativo.

## 3. Contratti pubblici per G3

Package `it.picus.catalog.api`:

```java
List<MeasureView> listActiveMeasures();
List<MeasureView> listForBanco();
MeasureView createMeasure(MeasureCommand command);
MeasureView updateMeasure(UUID id, long expectedVersion, MeasureCommand command);
MeasureView setMeasureActive(UUID id, long expectedVersion, boolean active);
```

`MeasureCommand`: `name`, `description`, `remoteAllowed`.
`MeasureView`: `id`, `name`, `description`, `active`, `remoteAllowed`, `version`.
L'attore deriva sempre da `CurrentActorProvider`.

- BANCO può consultare l'intero catalogo e gestirlo.
- OPT può leggere le misure attive ma non creare, modificare o attivare.
- Nessuna estensione di ruoli, account o sicurezza G1 è stata implementata.

Esempio applicativo con attore Banco già autenticato:

```java
MeasureView created = catalog.createMeasure(
        new MeasureCommand("Nuova misura", "Descrizione concordata", false));
MeasureView updated = catalog.updateMeasure(created.id(), created.version(),
        new MeasureCommand("Nome aggiornato", "Descrizione aggiornata", true));
catalog.setMeasureActive(updated.id(), updated.version(), false);
```

La gestione amministrativa è disponibile tramite servizi; non sono stati
aggiunti controller o schermate CRUD Banco. Sono consegna di G3.
Il solo controller di invio esistente è stato collegato al catalogo reale:
nessuna lista statica e nessuna regex Misura A/B/C. Il servizio applicativo
resta autorevole e rifiuta una misura nel frattempo disattivata.

## 4. Invio richieste e compatibilità

Le sei firme iniziali di `RequestUseCases` restano disponibili.
Si aggiunge `UUID submitRequestForMeasure(UUID measureId)`.
Entrambe le modalità di invio controllano ruolo OPT, organizzazione nota,
esistenza e attivazione della misura prima del salvataggio.

```java
UUID requestId = requests.submitRequestForMeasure(measureId);
// Compatibilità con il form precedente: risoluzione del nome nel catalogo.
UUID compatibleId = requests.submitRequest("Sostegno psicologico");
```

La nuova richiesta conserva UUID misura e nome al momento dell'invio.
Rinominare o disattivare una misura non riscrive quel nome storico.
Il form esistente mantiene il campo `misuraRichiesta`; il futuro form G3
può passare all'invio per UUID, preferibile per selezioni stabili dopo rinomina.
Un vecchio nome non presente nel catalogo attuale non viene accettato per
un nuovo invio solo perché presente in una richiesta storica.

`RequestView` aggiunge `Optional<UUID> measureId`; il costruttore precedente
a cinque argomenti è mantenuto per compatibilità sorgente con i view model.
I consumatori devono essere ricompilati insieme al monolite.

## 5. Integrazione G1

Il port G2 `it.picus.catalog.api.MeasureLookup` espone:

```java
Optional<MeasureView> findById(UUID id);
Optional<MeasureView> findByName(String name);
```

Comprende le misure inattive. È un contratto interno di lettura senza
endpoint HTTP; l'autorizzazione spetta al caso d'uso chiamante. Requests
filtra `active` nell'invio, mentre il reporting potrà leggere gli storici.

Il futuro adapter verso `it.picus.reporting.api.MeasureLookup` mapperà
`id`, `description`, `active`, con semantica del testo descrittivo concordata
con G1. Le omonimie sono in package distinti: non duplicare né sostituire
la loro interfaccia. Nessun codice G1 è stato copiato nel branch G2.

Restano da integrare directory operatori, offerte, lookup attività completate
e regole trimestrali. Il flag remoto indica compatibilità della misura,
non la presenza di un erogatore remoto né un'assegnazione automatica.

## 6. Aggiornamento schema e dati storici

Evoluzione additiva gestita dalla configurazione H2/JPA esistente:

- Nuova tabella `catalog_measures` con UUID, nome/chiave, descrizione,
  attivazione, remoto e versione.
- Colonna nullable `service_requests.measure_id`.
- `misura_richiesta`, UUID, proprietà, stato e timestamp precedenti conservati.

Non viene eseguito un backfill automatico: le richieste precedenti restano
esplicitamente senza UUID misura. La riconciliazione va concordata prima
di estendere a tali richieste il matching della seconda iterazione.

Il riferimento è un UUID scalare, validato dal servizio: in questo incremento
non è presente una foreign key fisica fra le due tabelle, né una dipendenza
JPA fra moduli. Accessi SQL diretti non sono coperti dai controlli del servizio.

`CatalogSchemaUpgradeTest` costruisce un DB file con le sei colonne vecchie,
inserisce una riga storica, applica `ddl-auto=update`, salva catalogo e nuova
richiesta, chiude e riapre il contesto. Verifica conservazione dei valori,
nuovo riferimento, nome storico e stato inattivo/versione al riavvio.
Il DB di sviluppo dell'utente non è stato usato per la prova.

La prova riguarda lo schema baseline noto e H2 2.3.232; non sostituisce
backup e collaudo su una copia di eventuali database reali differenti.

## 7. Verifiche

| Verifica | Esito |
|---|---|
| Test mirati: catalogo, upgrade, richieste, MVC/E2E | 43 superati, zero fallimenti/errori/saltati |
| Suite completa `clean verify` | **113 superati, zero fallimenti/errori/saltati; BUILD SUCCESS** |
| Test dominio | Campi mancanti, lunghezze, normalizzazione e identità/versione |
| Test servizi/H2 | Ruoli, attivazione, rinomina, snapshot, UUID, misura sconosciuta, nomi duplicati, seed ripetuto |
| Versionamento DB | Update detached obsoleto respinto; chiave nome duplicata respinta |
| Upgrade e restart | DB file baseline aggiornato; righe vecchie e nuove conservate |
| Form | Elenco letto dal servizio; errore misura non valida; E2E con catalogo reale e CSRF |

Verifica completa terminata il 28 novembre 2026 alle 09:28:53 UTC+01:00,
durata Maven 21.991 secondi. Log locale ignorato da Git:
`.local-data/g2-audit-20261128/catalog-verify.log`.

È stato usato Java 21 con cache Maven copiata, modalità offline e agente
Mockito precaricato come nello step 1. TEMP è specifica dell'esecuzione:
il JAR agente va ricopiato nella stessa esecuzione che avvia Maven.
Il primo tentativo dei test mirati non aveva trovato tale JAR e aveva
eseguito zero test; dopo la copia il comando è riuscito.

Non sono state implementate offerte, proposte o appuntamenti; i test qui
non certificano i loro requisiti di concorrenza o gli E2E della seconda iterazione.
Nessun push, merge o commit eseguito.

## 8. Prossimo incremento

Offerte OPT, territorio e disponibilità, poi ranking/matching. Prima delle
offerte occorre scegliere se l'OPT attiva direttamente la propria offerta
oppure se l'attivazione richiede approvazione del Banco. La decisione riguarda
le offerte, non la gestione Banco del catalogo già implementata.
