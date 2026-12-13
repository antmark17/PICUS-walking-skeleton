# PICUS V35 — G1: audit finale P0 e handoff di integrazione

Data: 13 dicembre 2026. Baseline comune: `259cf8e75508cfafbeb5c05421efc957b277ee62`.
G1 verificato in lettura: `fb4cf3bc1078c4d64e6d9b92d95bf835a4a67860`.
G2 verificato in lettura: `bdb88f21f3f3261d7021a3855d7134395e189b28`.
Repository: `antmark17/PICUS-walking-skeleton`. Backlog: `SAD-2026-UNINA-Projects/GR-12-Repository`.

## Evidenze e limiti

Integrazione G1 + G2 pubblicata: `integration/g1-g2-v35-verified`, commit `0eb32c48710e9bb0c94dfb09166f455ee3483863`, con entrambi i commit G1 e G2 indicati sopra come genitori verificati su GitHub.

Il referente G1 riferisce `clean verify`: 712 test su 712, commit e push effettuati. La presenza dei sorgenti e dei documenti delle fasi precedenti e stata riscontrata sul remoto; questo non equivale a una riesecuzione indipendente dei test. Rispetto alla baseline, G1 cambia 122 file e G2 29 file (conteggio dei blob aggiunti, rimossi o modificati); unico percorso cambiato da entrambi: `src/main/resources/application.properties`. La differenza riguarda la descrizione del seed G2 e le nuove proprieta G1. Nessuna garanzia di compatibilita semantica deriva dal solo confronto dei percorsi.

## Tracciabilita dei requisiti P0

| US / issue | Evidenza implementativa e test | Stato di consegna |
|---|---|---|
| ACC-01 #10 | `OrganizationManagementService`, `OptRegistrationService`, `BancoOptManagementController`, `OptProfileController`; `OptRegistrationIntegrationTest`, `OptManagementMvcIntegrationTest`, `JpaOrganizationLookupTest` | Implementato; confermare campi obbligatori e facolta di modifica del referente. |
| ACC-02 #12 | `OptAccountService`, `OptSessionValidationFilter`; `OptAccountServiceTest`, `OptSessionValidationIntegrationTest`, `OptManagementMvcIntegrationTest`, `OperatorPersistenceRestartTest` | Reset e revoca persistenti, sessioni bloccate alla richiesta successiva; niente riattivazione OPT automatica. |
| ACC-03 #13 | `OperatorManagementService`, profilo con territorio/misure, account atomico per operatori eleggibili; `OperatorManagementIntegrationTest`, `OperatorManagementMvcIntegrationTest` | Implementato; misure dichiarate distinte dalle offerte G2; volontari/personale proprio OPT non hanno account individuale. |
| ACC-04 #16 | Aggiornamento versionato, revoca, reset e ripristino esplicito; `OperatorAccountManagementServiceTest`, `OperatorManagementMvcIntegrationTest`, `OperatorPersistenceRestartTest` | Implementato lato G1; vedere rischio R1 di coordinamento G2. |
| ACC-05 #37 | `SecurityConfig`, `DemoUserDetailsService`, filtri di sessione OPT/operatore; `AuthenticationSecurityTest`, `AuthorizationSecurityTest`, `OperatorAuthenticationTest` | Implementato per i ruoli applicativi; account Banco demo, non provisioning di produzione. |
| MIS-05 #30 | `OptStatisticsService`, `BeneficiaryStatistics`, persistenza e form; `OptStatisticsServiceTest`, `OptHistoricalEligibilityIntegrationTest`, `OptMeasureStatisticsConcurrencyTest`, `OptMeasureStatisticsRestartTest` | Implementazione V35 provvisoria; fascia esatta 65 anni, periodicita, campi obbligatori e confronto XLSX ancora aperti. |
| REQ-06 #34 | `ProposalQueryService`, `ProposalService`, `OperatorWorkflowController`, contatore/lista dashboard; `ProfessionalFlowIntegrationTest`, `ProposalFlowIntegrationTest` | Funzionalita in-app preesistente (issue gia chiusa); regressione integrata superata, resta il rischio R1. |
| COM-01 #15 | `CommunicationService`, `BancoCommunicationController`, anteprima/token e snapshot; `CommunicationMvcIntegrationTest`, `AttachmentPolicyTest` | Implementazione P0 in-app; invio manuale; sicurezza e limiti allegati da confermare. |
| COM-02 #18 | `CommunicationReadController`, autorizzazione ID/ruolo/username e download; `CommunicationMvcIntegrationTest`, `CommunicationRestartTest` | Implementato; comunicazioni distinte dalle proposte G2. |
| COM-03 #23 | Gruppi persistenti per categoria, versione e snapshot; `CommunicationMvcIntegrationTest`, `CommunicationRestartTest` | Implementato; membri revocati non ricevono nuovi invii; recapito senza account da confermare. |
| REN-01 #26 | `QuarterlyDocumentService`, `QuarterlyDocumentController`, `QuarterlyDocumentPolicy`; `QuarterlyDocumentMvcIntegrationTest`, `QuarterlyDocumentPolicyTest` | Upload originale, associazione operatore/trimestre, ricevuta; alternativa guidata non formalmente approvata. |
| REN-02 #29 | Consultazione e download Banco, SHA-256, storico dopo revoca; `QuarterlyDocumentMvcIntegrationTest`, `QuarterlyDocumentRestartTest` | Implementato il percorso documentale, nessun invio ministeriale automatico. |

Nessuna issue o ADR viene chiusa automaticamente. Le prove sopra sono classi presenti nel branch verificato; i risultati aggregati locali sono riportati nella sezione di collaudo, non derivano da una riesecuzione indipendente.

## Rischi e decisioni da risolvere

- **R1 — Recapitabilita proposte a operatori con account revocato (G1/G2).** `ProfessionalOfferService.eligibleOperator` in G2 usa `OperatorDirectory.findById`, `active`, `personalAccountEligible` e tipologia. Non verifica lo stato effettivo delle credenziali. Un profilo attivo con offerta approvata puo restare candidato dopo revoca dell'account, mentre `OperatorSessionValidationFilter` blocca correttamente l'accesso. Concordare come escludere nuove proposte non recapitabili, senza cancellare il profilo, lo storico o cambiare il significato delle offerte. Possibile riuso della porta `identity.api.CommunicationRecipientDirectory` o introduzione di una porta di recapito dedicata. Verificare anche la selezione finale e le OPT senza account; non modificare arbitrariamente il contratto `OperatorDirectory`. Test di accettazione: operatore con account abilitato riceve e risponde, revoca impedisce nuove proposte in-app secondo regola concordata, proposta pendente gestibile dal Banco, nessuna cancellazione dello storico. Non dichiarare R1 chiuso con il solo Maven verde.
- **R2 — Fascia esatta 65 anni e tracciato committente.** Il piano indica >65 mentre il legacy usava >=65. Le nuove colonne sono nullable e non riclassificano dati storici. Ripartizioni e periodicita da confermare; originale Excel non reperito durante il lavoro, confronto cella per cella non attestato.
- **R3 — Schede trimestrali.** Il documento originale e conservato come inviato; la piattaforma non certifica compilazione, firma, assenza di identificativi assistiti o conformita ministeriale. Un documento per operatore/trimestre; politica correzione/sostituzione ancora aperta. Il percorso guidato V34 e distinto, non tutte le informazioni amministrative sono strutturate e i suoi contatori non includono i documenti originali. G3/Banco devono concordare quale percorso mostrare e come rappresentare lo stato di ricezione senza doppio conteggio.
- **R4 — Comunicazioni e allegati.** Limiti provvisori 5 MiB/file, 15 MiB totale, 5 allegati PDF/TXT; documenti trimestrali PDF/XLSX 5 MiB. Il limite multipart globale e 5MB/file, 16MB/richiesta. Validazione minima non equivale a scansione malware. Definire retention, accessi operativi, cifratura/backup e recapito per operatori senza account. ADR-017 #64 e ADR-019 #66 rimangono Proposed finche approvati.
- **R5 — Ambiente e migrazione.** H2 e `ddl-auto=update` sono configurazione di sviluppo; backup prima di migrare dati reali, nessuna cancellazione del DB. Account Banco demo da non considerare produzione. I seed G2 preservano i tre UUID di catalogo V34 e aggiungono misure; il nuovo nome di orientamento puo richiedere verifica dei testi UI e dei test. Verificare che i limiti multipart e il seed OPT rimangano nel merge.

## Contratti e handoff

- G1 mantiene `CurrentActorProvider`, `OrganizationLookup`, `OperatorDirectory` e i contratti di rendicontazione usati da G2. `BeneficiaryStatisticsDto` aggiunge campi con costruttore compatibile V34. G2 aggiunge `approvedVersionRetained` a `OfferEventView`; verificare compilazione e rendering del frammento storico e delle nuove offerte.
- G3: preservare le route e le funzionalita reali; rifinire layout, responsive e accessibilita delle nuove pagine senza duplicare i servizi. Registro OPT `/banco/organizations/registry`, `/opt/profile`; registro operatori (vedere controller e collegamento dalla pagina anagrafiche); `/banco/communications`, `/banco/communications/groups`, `/opt/communications`, `/operator/communications`; `/opt/statistics`, `/banco/opt-statistics`; `/operator/reports/documents`, `/banco/reports/documents`. Percorsi guidati preesistenti restano attivi.
- Fonte funzionale: issue #10, #12, #13, #16, #37, #30, #34, #15, #18, #23, #26, #29. Documenti complementari `docs/G1-V35-SECTION1.md`, `docs/G1-V35-COMMUNICATIONS.md`, `docs/G1-V35-QUARTERLY-DOCUMENTS.md`.
- P1/P2 separati: US-COM-04 #59 (email, preferenze, verifica indirizzi, isolamento da guasti SMTP), US-REP-01 #32 e US-REP-02 #35 e US-REP-03 #36 (EP-07 da approvare). Nessuna dichiarazione di completamento di queste storie. Nessun promemoria automatico delle scadenze.

## Collaudo integrato — esito del 13 dicembre 2026

| Esecuzione | Test | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| Baseline V34 (risultato storico) | 551 | 0 | 0 | 0 |
| G1 autonomo (risultato riferito dal referente) | 712 | 0 | 0 | 0 |
| Prima integrazione G1/G2 | 742 | 4 | 5 | 0 |
| Regressione mirata dopo correzioni | 53 | 1 | 0 | 0 |
| Integrazione finale G1/G2 | 743 | 0 | 0 | 0 |

Il totale finale e stato confermato dal referente tramite aggregazione dei file `target/surefire-reports/TEST-*.xml` dopo `clean verify` nella worktree di integrazione. Il commit remoto, i suoi due genitori e lo stato pulito della worktree sono stati riscontrati rispettivamente tramite GitHub e output Git del referente. Non si attesta una riesecuzione indipendente ne un collaudo della nuova integrazione G3.

### Correzioni di integrazione

- `ProviderOffer` e `ProfessionalOffer`: evitare unboxing di `approvedContentVersion` nullo durante decisioni non di approvazione; distinguere la versione corrente per il lock ottimistico JPA dalla versione del contenuto approvato usata nella selezione. Il rifiuto di una revisione preserva il contenuto approvato e avanza la versione persistente.
- Test offerte e matching: verificare la disponibilita della precedente versione approvata durante una revisione, il ranking per prossimita, e la validita della proposta finche la versione approvata non cambia. Aggiunto un test di regressione; preservati i controlli contro proposte obsolete dopo una nuova approvazione.
- `ShowcaseDatasetIntegrationTest`: il catalogo iniziale G2 passa da 3 a 12 misure; con 7 misure fittizie Showcase il totale passa da 10 a 19. Aggiornata l'asserzione e aggiunto controllo di stabilita degli ID al rieseguire del seed.
- Correzioni pubblicate esclusivamente nel branch di integrazione; i branch G1, G2 originali non sono stati sovrascritti. Coordinare con G2 la revisione delle correzioni e il recepimento, evitando di duplicare i commit. Il risultato 743/743 non risolve R1 ne sostituisce l'accettazione dei requisiti.

## Handoff e controlli prima di main

1. Collaudo combinato G1/G2 completato sul branch dedicato; partire dal commit verificato per l'integrazione successiva, previa approvazione del team. Preservare configurazione catalogo G2, seed OPT e limiti multipart G1.
2. Coordinare R1; verificare flusso reale login Banco/OPT/operatore, nuove anagrafiche, offerte approvate e proposta in-app, revoca e risposta negata, appuntamento e completamento. Il Banco deve poter gestire una proposta pendente verso account indisponibile.
3. Verificare idoneita storica delle statistiche dopo sospensione/revisione di offerta G2, ripartizioni demografiche, permessi, nessuna identificazione assistiti.
4. Demo browser con G3: gruppo e anteprima, invio allegato, ricezione/download e revoca; caricamento scheda originale, ricevuta, filtro e download Banco; nessuna duplicazione dei contatori guidati/documentali.
5. Aggiornare le viste MVC/module/connector/deployment, verificare backup/riavvio, accettazione committente e decisioni aperte. PR e merge reali solo nel branch di integrazione concordato dal team.


## Conclusione

Fasi 1–5 G1 implementate, pubblicate e collaudate. Fase 6: audit e regressione G1/G2 completati; questo documento costituisce il passaggio di consegne. Restano aperti R1–R5, le decisioni del committente, il lavoro G3 e il collaudo della futura integrazione complessiva. Nessun merge su `main` autorizzato da questo documento.
