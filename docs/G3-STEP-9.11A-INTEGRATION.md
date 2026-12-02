# Step 9.11A — integrazione dei contratti già disponibili

Patch locale proposta da G3, da revisionare con G1/G2 prima della pubblicazione.
Base: backend integrato + pacchetti MVC 9.6–9.10 + fix 9.10.

## Collegamenti
- `ReportingIntegrationConfiguration` adatta i tre contratti reali di lettura.
  - Misura: UUID, nome visualizzato (stessa semantica di `measureName` negli appuntamenti), stato attivo. Gli ID storici non sono esclusi dal lookup. Le regole di modifica/importazione di G1 restano invariate.
  - Comune: nome canonico da `TerritoryUseCases`, confronto senza distinzione di maiuscole, nessuna scelta arbitraria in caso di omonimia.
  - Prestazioni: intervallo inclusivo G1 tradotto nell'intervallo con estremo finale escluso G2; DTO senza contatti o dati assistiti; l'autorizzazione rimane nel servizio G2. Nessun orario o durata inventati. Un appuntamento senza fine valida resta non importabile secondo G1.
- Gli adapter sono attivi nel profilo default, esclusi nel profilo `demo` per non duplicare i bean stub esistenti. Non usare il profilo `demo` per il collaudo congiunto.
- `CatalogService`: consente al ruolo OPERATORE la sola lista delle misure attive. Creazione, modifica, attivazione e lista amministrativa restano riservate al Banco.
- `OptProposalRecipientProvider`: conserva l'identità delle OPT e risolve anche l'operatore personale attivo e abilitato tramite la directory G1. Nessun ID di destinatario letto dal form. Il Banco non diventa un destinatario. Questo non crea offerte o incarichi.

## Verifiche
- Compilazione preliminare Java 21 dei tre sorgenti principali con i contratti effettivi e stand-in minimali delle API Spring: riuscita. Non equivale a compilazione Maven o a collaudo Spring.
- Aggiunti otto metodi di test (4 adapter, 2 identità, 1 accesso catalogo, 1 flusso MVC attività manuale); non eseguiti nell'ambiente di preparazione, perché il download del Maven Wrapper è fallito.
- Eseguire `./mvnw.cmd "-Dtest=ReportingIntegrationConfigurationTest,IntegratedRecipientTest,CatalogIntegrationTest,ReportingMvcFlowTest" test` e quindi `./mvnw.cmd clean verify` su Windows.

## Dipendenze non risolte
- Offerte dei professionisti e del Centro PICUS remoto, rispettivi sorgenti matching e selezione/disponibilità: responsabilità G2 con directory G1. Non è lecito inventare offerte o disponibilità.
- Regola trimestrale per `OptMeasureEligibilityLookup` (periodi storici, sospensioni, misure inattive): decisione G1/G2. Non viene sostituita da una semplice verifica dello stato corrente.
- Versione della vista appuntamento pubblicato per le segnalazioni dell'OPT richiedente: contratto da estendere con G2.
- Importazione reale di una prestazione personale richiede un incarico effettivo e test E2E; l'adapter è presente ma ciò non prova il flusso intero. I casi senza ora finale richiedono decisione condivisa.
- Confermare la mappatura del nome misura nel DTO reporting e la gestione di comuni omonimi.
- Nessuna modifica alle proprietà di ambiente, schema DB o test preesistenti (sono stati aggiunti due metodi ai test esistenti).
