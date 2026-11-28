# G2 — Step 1: audit della seconda iterazione

Data: 28 novembre 2026. Rilevazione riferita al codice, non alle scadenze del piano.

## 1. Perimetro e fonti

Fonti: `PICUS_Piano_operativo_seconda_iterazione.pdf`, v1.0 del 26 novembre
2026, e `PICUS_Gruppo2_Piano_Implementazione(1).md`.

Indicazione operativa: trattare G1 come ancora in sviluppo. I branch G1
scaricati servono a individuare punti di integrazione, non a certificarne
completezza o approvazione. In questo step non vengono integrati né modificati.

Questo incremento produce inventario, matrice dei requisiti e piano di
integrazione. Non implementa ancora catalogo, matching o nuovi stati.

## 2. Stato Git rilevato

| Elemento | Valore |
|---|---|
| Repository | `https://github.com/antmark17/PICUS-walking-skeleton.git` |
| Branch attivo | `feature/g2-requests-iteration-2` |
| SHA di partenza | `5107ce829b48d483119182c09794a101d0da2812` |
| Ultimo commit | `Merge pull request #2 from antmark17/chore/ci-and-docs` |
| Working tree iniziale | Pulito |
| `main` e `origin/main` locali | Entrambi a `5107ce8` |
| Aggiornamento remoto | `git fetch --all --prune` fallito: `Could not resolve host: github.com` |
| PR e CI remote attuali | Non verificate; i merge nella storia Git non provano lo stato attuale delle PR |

Riferimenti remoti **già scaricati**, senza garanzia di aggiornamento:

| Branch | SHA breve |
|---|---|
| `origin/chore/ci-and-docs` | `194a98d` |
| `origin/feature/identity-organizations` | `72d8509` |
| `origin/feature/mvp-web-e2e` | `64042b0` |
| `origin/feature/operators-identity` | `0897bdc` |
| `origin/feature/opt-statistics` | `ba74947` |
| `origin/feature/quarterly-reporting` | `9066eb8` |
| `origin/feature/requests-core` | `2a260ad` |
| `origin/integration/g3-g1-g2` | `be55c5c` |

Non risultano nei riferimenti locali `integration/sprint-02`,
`feature/provider-matching` o `feature/appointments-lifecycle`.
Non si può dedurne l'assenza su GitHub. Nessun push, merge, cambio di `main`
o apertura di PR eseguito nello step.

## 3. Inventario della baseline

I percorsi seguenti sono relativi alla root Git.

| Area | File effettivi | Evidenza |
|---|---|---|
| Build | `pom.xml`, `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties` | Java 21; Spring Boot 3.5.16; Maven Wrapper 3.10.1 |
| API richieste | `src/main/java/it/picus/requests/api/RequestUseCases.java`, `RequestView.java` | Sei operazioni; DTO record senza entity JPA o HTTP |
| Applicazione | `src/main/java/it/picus/requests/application/RequestService.java` | Transazioni; ruolo e ownership verificati nel servizio |
| Dominio | `src/main/java/it/picus/requests/domain/ServiceRequest.java`, `RequestStatus.java`, `ServiceRequestRepository.java` | UUID; misura stringa; due stati; porta di persistenza |
| Persistenza | `src/main/java/it/picus/requests/infrastructure/ServiceRequestEntity.java`, `ServiceRequestMapper.java`, `JpaServiceRequestRepositoryAdapter.java`, `SpringDataServiceRequestRepository.java` | Tabella `service_requests`; enum come stringa; nessun campo versione o lock esplicito |
| Attore | `src/main/java/it/picus/identity/api/CurrentActorProvider.java`, `AuthenticatedActor.java`, `ActorRole.java` | Username, ruolo, organizationId; soltanto BANCO/OPT |
| Organizzazioni | `src/main/java/it/picus/organizations/api/OrganizationLookup.java`, `infrastructure/InMemoryOrganizationLookup.java` | Solo `existsById(UUID)`; due OPT dimostrative in memoria |
| Sicurezza | `src/main/java/it/picus/identity/infrastructure/SecurityConfig.java` | Sessione, CSRF, protezione `/opt/**` e `/banco/**`; altri percorsi autenticati, senza policy operatore specifica |
| Presentazione G3 | `src/main/java/it/picus/requests/web/`, `src/main/resources/templates/` | MVC/Thymeleaf; form con Misura A/B/C fissate nel controller |
| DB sviluppo | `src/main/resources/application.properties` | H2 file `./picus-dev`; `ddl-auto=update` |
| DB test | `src/test/resources/application.properties` | H2 memoria; `ddl-auto=create-drop` |
| CI | `.github/workflows/maven.yml` | Push su main e integration/**; PR soltanto verso main |

Contratto attuale da mantenere compatibile per G3:

```java
UUID submitRequest(String misuraRichiesta);
List<RequestView> listMine();
RequestView getMine(UUID id);
List<RequestView> listForBanco();
RequestView getForBanco(UUID id);
void startProcessing(UUID id);
```

`RequestView` espone `id`, `organizationId`, `misuraRichiesta`, `status`,
`createdAt`. L'identità è risolta da `CurrentActorProvider`, mai dal form.
`OrganizationLookup` è usato per validare la OPT alla creazione.

## 4. Matrice requisito / file / stato

Presente indica codice individuato; la certificazione dei test è separata.
Parziale indica una base da estendere. Assente riguarda il branch G2 corrente.
Bloccato riguarda un'integrazione che richiede una dipendenza non approvata.

| Requisito | Evidenza attuale | Stato | Incremento necessario |
|---|---|---|---|
| Creazione, liste, dettagli, ownership, presa in carico | `RequestUseCases`, `RequestService`, test application/web | Presente | Preservare comportamento e contratti |
| Catalogo, attivazione e lookup storico | Stringa in `ServiceRequest`; lista fissa in `OptNewRequestController` | Parziale | Catalogo persistente UUID; nuove richieste su misure attive |
| Offerte OPT/operatori | Nessun modello offerta | Assente | Offerte e disponibilità G2, identità G1 |
| Comuni e confinanza | Nessun catalogo geografico | Assente | Codici stabili; vicinanza simmetrica diretta |
| Disponibilità settimanale ed eccezioni | Nessun modello | Assente | Intervalli validi, obbligo per offerta OPT attiva |
| G2-A1 ranking | Nessuna policy | Assente | Policy pura e ordine deterministico |
| G2-A2 matching e carico | Nessun servizio/query appuntamenti | Assente | Filtri, motivazioni, tentativi, fallback remoto |
| G2-A3 creazione proposta | Nessuna proposta | Assente | Banco, idoneità, destinatario server-side, storico |
| G2-A4 accettazione/rifiuto | Nessun servizio | Assente | Ownership destinatario, stato pendente, risposta persistente |
| G2-A5 ritiro | Nessun servizio | Assente | Ritiro motivato Banco; blocco risposta tardiva |
| G2-A6 incarico | Nessun incarico/proposta accettata | Assente | Una sola assegnazione attiva; chiusura/revoca |
| G2-A7 inbox | Nessuna query proposte | Assente | Proposte ricevute e indicatori reali per G3 |
| G2-B1/B2 appuntamenti | Nessuna entità/servizio | Assente | Persistenza, validazioni presenza/remoto, vincolo appuntamento attivo |
| G2-B3 conferma/pubblicazione | Nessuna operazione | Assente | Due operazioni distinte, riconferma dopo modifica |
| G2-B4 visibilità per attore | Ownership richiesta in `RequestService` | Parziale | Separare richiedente/erogatore; nascondere dettagli non pubblicati |
| G2-B5 completamento atomico | Due soli stati in `RequestStatus` | Assente | Prestazione, COMPLETATA e chiusura incarico nella stessa transazione |
| G2-B6 rifiuto definitivo | Nessuna operazione | Assente | Alternative esaurite, motivo, stato distinto da annullamento |
| G2-B7 query/timeline/reporting | `RequestView` e query baseline | Parziale | Timeline filtrata, carico e attività verificate |
| Segnalazioni e variazioni | Nessun modello | Assente | ChangeRequest, riprogrammazione, sostituzione, annullamento |
| Audit append-only | Solo timestamp richiesta | Assente | Eventi persistenti nella transazione del comando |
| Concorrenza aggregato | `@Transactional` ma nessun lock/versione | Parziale | Serializzazione comandi correlati; prove concorrenti su DB |
| Errori applicativi/MVC | NotFound e InvalidState; handler solo NotFound | Parziale | Validazione, conflitto/versione, mapping concordato con G3 |
| Integrazione operatore autenticato | API G1 presente solo su riferimenti separati | Bloccato | Attendere G1; preparare adattamento e test isolati |
| Lookup reporting e Sezione 1 | API G1 presente solo su riferimenti separati | Bloccato | Adapter al momento dell'integrazione; regole storiche condivise |
| Migrazione dati storici | Misura testuale, `ddl-auto=update`, nessuna migrazione versionata | Parziale | Evoluzione additiva e verifica su DB copiato |
| Demo e seed seconda iterazione | Solo identità demo baseline | Parziale | Dati G2 sintetici con ID condivisi e dipendenze G1 reali |
| Collaudo seconda iterazione | Solo suite walking skeleton | Assente | Scenari E2E-01…07, sicurezza, concorrenza, restart e misure performance |

## 5. Test già presenti e limiti

| Area | Classi principali | Cosa verificano nel sorgente |
|---|---|---|
| Dominio | `ServiceRequestTest` | Creazione e transizione baseline |
| Applicazione | `RequestServiceTest`, `RequestServiceIntegrationTest` | Ruoli, ownership, salvataggio, persistenza transizione e retry invalido |
| Ownership su DB | `RequestOwnershipIntegrationTest` | Esclusione di 30 richieste di altra OPT |
| JPA | `JpaServiceRequestRepositoryAdapterTest` | Mapper, enum, timestamp, query; insieme esatto delle sei colonne baseline |
| MVC | `BancoRequestFlowMvcTest`, `OptNewRequestFlowMvcTest`, `OptRequestControllerTest`, `OptRequestsThymeleafRenderingTest` | Flussi e rendering iniziali |
| E2E baseline | `PicusWalkingSkeletonEndToEndTest` | Login, invio, presa in carico, isolamento OPT e CSRF |
| Identità/organizzazioni | Test sotto `identity/infrastructure` e `organizations/infrastructure` | Autenticazione e contratti baseline |

`RequestsExternalDependenciesTestConfiguration` è una `@TestConfiguration`
già disponibile sotto `src/test`: sostituisce soltanto le dipendenze esterne
nei test che la importano. Non deve diventare configurazione di produzione.

Due punti da aggiornare negli step successivi:

- Il test JPA che impone esattamente sei colonne va evoluto insieme alla
  migrazione, mantenendo la prova di assenza di dati identificativi assistiti.
- Il form e l'E2E attuali dipendono da Misura A/B/C. Il catalogo richiederà un
  collegamento G3 coordinato; non basta cambiare soltanto `submitRequest`.

Non risultano prove della seconda iterazione, test concorrenti né una prova
di riavvio su file DB nel branch attuale. I 30 campioni non costituiscono
una misura di performance o un test di concorrenza.

## 6. Verifica eseguibile

JDK verificato con eseguibile diretto: Java 21.0.12. `JAVA_HOME` e `PATH`
sono impostati solo nel processo di verifica, senza modifiche di sistema.

Il primo `.\mvnw.cmd clean verify` si è interrotto prima dei test per
impossibilità di creare i lock in `%USERPROFILE%\.m2\repository\.locks`.
Un tentativo di predisporre la cache sotto `C:\workspace` è stato negato;
non ha avviato Maven e non conta come verifica della build.

La cache delle dipendenze è stata quindi copiata nella directory ignorata
`.local-data/g2-audit-20261128/repository`, senza modificare la cache utente.
La prima esecuzione offline ha compilato i sorgenti ma si è bloccata
sull'attach dinamico Mockito: il dump Surefire segnala accesso negato alla
pipe `javatool` durante il caricamento dell'agente. È stata interrotta;
non costituisce una suite completata.

La verifica riuscita precarica Mockito come agente della JVM di test.
Il JAR già disponibile è copiato in TEMP, in un percorso senza spazi per
compatibilità con il quoting del wrapper Windows. Un primo tentativo con
virgolette annidate nel percorso agente non aveva avviato Maven
(`2 non atteso.`). Nessun cambiamento a `pom.xml` o alle dipendenze.

Comando della verifica riuscita, con cache temporanea già predisposta:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21.0.12'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$auditCache = Join-Path (Get-Location).Path '.local-data\g2-audit-20261128\repository'
$agentSource = Join-Path $auditCache 'org\mockito\mockito-core\5.17.0\mockito-core-5.17.0.jar'
$mockitoAgent = Join-Path $env:TEMP 'picus-g2-mockito-5.17.0.jar'
Copy-Item -LiteralPath $agentSource -Destination $mockitoAgent -Force
.\mvnw.cmd -B -o "-Dmaven.repo.local=$auditCache" "-DargLine=-javaagent:$mockitoAgent" clean verify
```

| Risultato effettivo | Valore |
|---|---|
| Branch / SHA | `feature/g2-requests-iteration-2` / `5107ce8` |
| Maven | 3.10.1, offline, cache copiata |
| Build | **BUILD SUCCESS**, exit code 0; JAR creato e repackaged |
| Suite Surefire | 21 |
| Test eseguiti | **94** |
| Fallimenti / errori / saltati | **0 / 0 / 0** |
| Durata Maven | 18.894 secondi |
| Fine esecuzione | 28 novembre 2026, 09:18:02, UTC+01:00 |
| Log riuscito | `.local-data/g2-audit-20261128/baseline-agent-maven.log` |

I conteggi sono stati confrontati anche con i 21 file `TEST-*.xml` in
`target/surefire-reports`. I 94 test sono il risultato attuale, non una
deduzione dalla documentazione della prima iterazione. Non sono stati
aggiunti test per i soli documenti di questo step.

La modalità offline verifica il codice con gli artifact disponibili; non
verifica aggiornamenti remoti. Il DB di sviluppo non viene aperto né cancellato.

## 7. Uscita dello step e lavoro successivo

- Inventario e matrice completati sullo SHA indicato.
- Strategia G1/G3 e decisioni da convalidare in [G2-INTEGRATION.md](G2-INTEGRATION.md).
- Aggiornamento remoto e verifica PR/CI restano da ripetere quando GitHub è accessibile.
- Verifica baseline completata: 94 test verdi, con gli adattamenti locali indicati sopra.
- `git diff --check` e controllo dei collegamenti tra i documenti riusciti.
- File modificati: `README.md`; aggiunti `docs/G2-STEP-01-AUDIT.md` e `docs/G2-INTEGRATION.md`.
- Sorgenti, configurazioni condivise e contratti eseguibili invariati; nessun commit creato nello step.
- Nessuna funzionalità della seconda iterazione è dichiarata implementata.

Step 2 proposto: catalogo persistente, lookup e strategia compatibile per
le richieste storiche; poi offerte, disponibilità e territorio in incrementi
distinti. Le decisioni funzionali richieste sono elencate nel documento
di integrazione e saranno raccolte prima dell'incremento interessato.

Avanzamento successivo: il catalogo è stato implementato nello
[step 2A](G2-STEP-02-CATALOG.md). Le tabelle di questo audit restano la
fotografia iniziale dello SHA indicato, non lo stato delle modifiche successive.
