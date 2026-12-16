# PICUS V36.9 — Matrice di tracciabilità

Fonte dei requisiti: snapshot GR-12 (34 User Story, 8 Epic, 19 ADR, 10 quality scenario). Verifica chiusa il 16/12/2026.

## Come leggere l'esito

| Esito | Significato |
|---|---|
| **B** | Provato nel browser (Playwright) in V36.9 **e** coperto da test automatici |
| **T** | Coperto da test automatici; il flusso non è stato ripercorso nel browser in V36.9 |
| **P** | Parziale: manca qualcosa, indicato nelle note |
| **Est.** | Estensione del team su requisito proposto o non approvato dal committente |

«Provato» non significa collaudato dal committente. Nessun test con utenti reali è stato eseguito.

## User Story

| US | Titolo breve | Codice principale | Test principali | Esito | Note |
|---|---|---|---|---|---|
| ACC-01 | Creazione account OPT | `OptAccountManagementService`, `BancoOptManagementController` | `OptRegistrationIntegrationTest`, `OptManagementMvcIntegrationTest` | T | |
| ACC-02 | Ciclo di vita credenziali OPT | `OptAccountManagementService`, `OptSessionValidationFilter` | `OptAccountManagementServiceTest`, `OptSessionValidationIntegrationTest` | T | |
| ACC-03 | Anagrafica operatori | `OperatorManagementService` | `OperatorManagementMvcIntegrationTest` | T | Profili incompleti segnalati; volontari e personale OPT non censiti. L'operatore OPT è censito senza account. |
| ACC-04 | Ciclo di vita account operatori | `OperatorManagementService`, `OperatorSessionValidationFilter` | `OperatorAccountManagementServiceTest` | T | |
| ACC-05 | Accesso (login) | `SecurityConfig` | `AuthenticationSecurityTest`, `PicusLoginPageMvcTest` | B | Password errata e account revocato respinti; anonimi rinviati al login. |
| REQ-01 | Invio richiesta | `OptNewRequestController`, `RequestService` | `OptNewRequestFlowMvcTest`, `RequestServiceIntegrationTest` | B | L'invio ripetuto dello stesso modulo registra una sola richiesta. |
| REQ-02 | Stato delle proprie richieste | `RequestReadService` | `RequestReadIntegrationTest`, `RequestOwnershipIntegrationTest` | B | Richiesta di un'altra OPT: 404. |
| REQ-03 | Accettazione/rifiuto OPT | `ProposalService`, `OptWorkflowController` | `ProposalFlowIntegrationTest` | B | |
| REQ-04 | Richieste ricevute | `BancoRequestController` | `BancoRequestFlowMvcTest` | B | |
| REQ-05 | Individuazione erogatore | `MatchingService`, `ProviderRankingPolicy` | `ProviderRankingPolicyTest`, `MatchingServiceContractTest`, `AcademicScenarioIntegrationTest` | B | Solo stesso comune o confinante diretto (scelta più specifica del testo). |
| REQ-06 | Accettazione/rifiuto operatori | `ProposalService`, `OperatorWorkflowController` | `ProfessionalFlowIntegrationTest` | B | |
| REQ-07 | Appuntamento | `AppointmentService` | `AppointmentFlowIntegrationTest`, `AppointmentConcurrencyTest` | B | Creazione, conferma dell'erogatore, pubblicazione. |
| REQ-08 | Stato e chiusura | `RequestLifecycleService` | `RequestLifecycleFlowTest`, `RequestRejectionIntegrationTest` | B | Rifiuto definitivo provato nel browser; il completamento dopo prestazione solo nei test e nei dati precaricati. L'OPT vede l'esito, non il motivo. |
| MIS-01 | Modifiche misure OPT | `ProviderOfferService` | `ProviderOfferIntegrationTest` | T | |
| MIS-02 | Approvazione modifiche OPT | `ProviderOfferService` | `ProviderOfferIntegrationTest` | T | |
| MIS-03 | Catalogo | `CatalogService`, `DemoCatalogSeed` | `CatalogIntegrationTest` | B | 12 misure; creazione e modifica nei test. |
| MIS-04 | Disattivazione misure | `CatalogService`, `AcademicDatasetLoader` | `MeasureActivationHistoryIntegrationTest`, `AcademicScenarioIntegrationTest` | B | In `academic` 5 disattivate, 7 attive; lo storico resta. |
| MIS-05 | Dati quantitativi OPT | `OptStatisticsService`, `BeneficiaryStatistics` | `Section1DemographicsTest`, `OptStatisticsServiceTest` | B | Consultazione provata nel browser, salvataggio nei test. Fascia «65 anni e oltre»: convenzione da confermare. |
| MIS-06 | Periodi di erogazione OPT | `AvailabilityRules` | `AvailabilityRulesTest` | T | |
| OPS-01 | Proposta misure operatori | `ProfessionalOfferService` | `ProfessionalOfferIntegrationTest` | T | |
| OPS-02 | Approvazione misure operatori | `ProfessionalOfferService` | `ProfessionalOffersMvcIntegrationTest` | T | L'operatore esterno di una OPT è candidato solo tramite l'offerta della sua OPT (scelta del team). |
| DISP-01 | Calendario reperibilità | `DutyRosterService` | `DutyRosterIntegrationTest` | B | Inserimento, modifica, rimozione, sovrapposizione rifiutata, consultazione Banco, operatore esterno 403. |
| COM-01 | Invio comunicazioni | `CommunicationService` | `CommunicationMvcIntegrationTest` | B | Con allegato. |
| COM-02 | Comunicazioni ricevute | `CommunicationReadController` | `CommunicationMvcIntegrationTest` | B | Allegato negato a chi non è destinatario (403). |
| COM-03 | Gruppi di destinatari | `CommunicationService` | `CommunicationMvcIntegrationTest` | T | |
| COM-04 | Notifiche email | `EmailNotificationService`, `EmailOutbox` | `EmailNotificationIntegrationTest`, `EmailTransportConfigurationTest`, `FileEmailTransportTest` | B | Solo trasporto locale su file. **Consegna SMTP reale mai provata.** |
| REN-01 | Scheda trimestrale | `QuarterlyReportService`, `QuarterlyDocumentService` | `QuarterlyReportServiceTest`, `OperatorSheetTest`, `QuarterlyDocumentMvcIntegrationTest` | B | Firma solo sul documento originale caricato. Excel originale non confrontato cella per cella. |
| REN-02 | Schede ricevute | `BancoReportsController` | `ReportingMvcFlowTest`, `ReportingOwnershipIntegrationTest` | B | |
| REP-01 | Riepilogo richieste | `ActivitySummaryService` | `ActivitySummaryServiceTest`, `NewPagesMvcIntegrationTest` | B · Est. | |
| REP-02 | Richieste e prestazioni completate | `ActivitySummaryService` | `ActivitySummaryServiceTest` | B · Est. | |
| REP-03 | Esportazione report | `ActivitySummaryController` | `NewPagesMvcIntegrationTest` | B · Est. | CSV aggregato scaricato. Storia **non approvata**. |
| INT-01 | Luogo su mappa | `fragments/opt-appointment.html`, `picus-appointment-map.js` | `AppointmentPositionTest`, `NewPagesMvcIntegrationTest` | B | Posizioni approssimative dichiarate tali. |
| INT-02 | Selezione su mappa | `picus-appointment-map.js`, `PlaceSearchService` | `PlaceSearchIntegrationTest`, `AppointmentPositionTest` | B | Ricerca, punto cliccato, salvataggio e rilettura. Senza archivio ANNCSU i suggerimenti sono le sole sedi registrate. |
| INT-03 | Aggiunta al calendario | `AppointmentCalendar` | `AppointmentCalendarTest` | B · P | File `.ics` e autorizzazioni verificati; **importazione in Google, Apple e Outlook non provata**. |

Riepilogo: 34 storie, tutte implementate; 24 provate anche nel browser, 10 coperte solo da test automatici (ACC-01, 02, 03, 04, MIS-01, 02, 06, OPS-01, 02, COM-03). REP-01, 02 e 03 sono estensioni.

## Epic

| Epic | Storie | Stato |
|---|---|---|
| EP-01 accessi e profili | ACC-01…05 | implementata |
| EP-02 catalogo e misure | MIS-01…06, OPS-01, OPS-02 | implementata |
| EP-03 richieste | REQ-01, 02, 04, 08 | implementata |
| EP-04 erogatori e appuntamenti | REQ-03, 05, 06, 07, DISP-01 | implementata |
| EP-05 comunicazioni | COM-01…04 | implementata; SMTP reale da collaudare |
| EP-06 monitoraggio e rendicontazione | REN-01, 02 | implementata nella soluzione base |
| EP-07 supervisione e report | REP-01…03 | realizzata come scelta del team (**non approvata**) |
| EP-08 integrazioni | INT-01…03 | implementata; import nei calendari esterni da provare |

## ADR

| ADR | Tema | Riscontro |
|---|---|---|
| 001, 003, 006 | Monolite modulare, struttura dei moduli, contratti | rispettati: moduli con `api/application/domain/infrastructure` |
| 002, 014 | Spring MVC + Thymeleaf, modelli di vista | rispettati |
| 004, 011 | H2 locale, isolamento dei test | rispettati; in più il profilo `academic` apre solo il proprio database |
| 005, 007, 008, 009 | Spring Security, identità OPT, sessioni, autorizzazioni | rispettati; isolamento provato nel browser |
| 010 | Anagrafica OPT in memoria | superata nei fatti dalla persistenza (vedi 019) |
| 012, 013 | Transazioni, dominio separato da JPA | rispettati |
| 015 | Gestione degli errori | rispettata |
| 016 | Verifica automatizzata | 935 test, 0 falliti, 1 saltato (`verify`) |
| 017 (Proposed) | Communications ed email | realizzato come proposto: outbox, trasporto locale, SMTP configurabile. **Da validare** |
| 018 (Proposed) | Mappe e calendario | realizzato: Leaflet, posizione salvata, `.ics`. **Da validare** |
| 019 (Proposed) | Persistenza anagrafica OPT | realizzata (JPA). **Da validare** |

Gli ADR 001–016 non riportano uno stato esplicito nell'issue.

## Quality scenario

| QS | Misura richiesta | Esito | Evidenza e limite |
|---|---|---|---|
| SEC-01 | 30 accessi inter-OPT respinti | **Soddisfatto** | `RequestOwnershipIntegrationTest` (30 tentativi); 404 nel browser. |
| SEC-02 | 20 richieste negative negate | **Soddisfatto** sui casi provati | `AuthorizationSecurityTest`, `MethodSecurityIntegrationTest`; nel browser 403 tra ruoli e senza token CSRF. |
| PRI-01 | Nessun dato dell'assistito | **Soddisfatto** per costruzione | Il modulo di richiesta contiene solo la misura. La campionatura di 30 richieste non è formalizzata. |
| PRI-02 | Documenti trimestrali riservati | **Soddisfatto** | `QuarterlyDocumentMvcIntegrationTest`; scheda altrui: 404. |
| MOD-01 | Misura aggiunta o disattivata senza deploy | **Soddisfatto** | Interfaccia Banco; `MeasureActivationHistoryIntegrationTest`. Tempo di 5 minuti non cronometrato con un utente. |
| MOD-02 | Nuovo spareggio localizzato | **Predisposto, non dimostrato** | La regola sta in `ProviderRankingPolicy`; nessuna modifica di prova eseguita. |
| AVA-01 | Nessuna perdita né duplicati | **Parziale** | 30 ritentativi → 1 richiesta; test di riavvio. Le 3 prove di ripristino entro 15 minuti non sono state condotte. |
| PER-01 | Elenco ≤ 2 s p95 con 2.000 richieste | **Non verificato** | Solo misura indicativa: 20 aperture contemporanee ≤ 0,13 s con 15 richieste. |
| PER-02 | Candidati ≤ 3 s p95 con 200 OPT e 100 operatori | **Parziale** | 10 ricerche contemporanee ≤ 0,15 s con 344 OPT ma pochi operatori. Ordine corretto nei test delle regole. |
| USA-01 | 8 utenti su 10 entro 3 minuti | **Non verificato** | Nessun test con utenti. Lo scenario cita «persona o nucleo»: il modulo non ha questa scelta (decisione aperta). |

## Decisioni aperte con il committente

1. Fascia dei 65 anni (il modello scrive «> 65»; PICUS usa «65 anni e oltre»).
2. «Persona o nucleo» nella richiesta (QS-USA-01, QS-PRI-01).
3. EP-07 / US-REP-03 non approvate.
4. Solo comuni confinanti diretti nell'individuazione.
5. Operatore esterno di una OPT candidabile solo tramite l'OPT.
6. Pari priorità tra operatori interni ed esterni del Banco.
7. Firma della scheda solo sul documento originale.
8. Email: consegna «almeno una volta», massimo 5 tentativi.
9. Approvazione di ADR-017, 018, 019.

## Aggiornamento puntuale V36.9.1

- US-MIS-03/04. Seed di dodici conservato, viste accademiche filtrate per cinque UUID iniziali. Verifiche AcademicScenarioIntegrationTest e CatalogIntegrationTest. Nessuna modifica alla graduatoria.
- US-REQ-08. RequestRejectionIntegrationTest verifica evento, motivo e isolamento OPT. Playwright conferma il testo del caso Prima assistenza medica.
- US-INT-01/02/03. Via Roma 1 a Salerno selezionata e riletta dopo la creazione. Mappa in presenza, collegamento Google e calendario scaricato. Remoto senza mappa.
- US-DISP-01 e US-COM-04. Cambio operatore automatico e allegato confrontato byte per byte.
- US-REQ-01/07. Persona e nucleo compaiono nei vincoli di privacy e contatto. Lo scenario di usabilità nell’elaborato parla di selezione. Resta da confermare col committente l’obbligo di un campo nella richiesta.
- SEC-01/02. Accesso OPT a Banco negato con 403 e login revocato respinto. Per limiti ed evidenze vedere V36.9.1-FINAL-POLISH.md.
