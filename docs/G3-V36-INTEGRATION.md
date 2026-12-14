# PICUS V36 — integrazione G1 + G2 + G3

## Riferimenti e perimetro

- Worktree esclusivo: `PICUS-V36-INTEGRATION`, branch `integration/g1-g2-g3-v36`.
- Base G1/G2: `0eb32c48710e9bb0c94dfb09166f455ee3483863`.
- Frontend G3: tag `V35.21b`, commit `edd9b9e`.
- Antenato comune verificato: `259cf8e75508cfafbeb5c05421efc957b277ee62`.
- Stato iniziale pulito. Nessuna modifica al worktree V35, nessun push o modifica dei remote.

## Analisi preliminare

Consultati i contratti G1/G2, i documenti G1 V35 su anagrafiche, comunicazioni,
statistiche e documenti trimestrali, e le linee guida G3 con le note sulle interfacce
OPT, sul pannello appuntamenti condiviso e sulla revisione Operatore V35.21b.

Le sovrapposizioni rispetto all'antenato comune interessano il layout condiviso,
le statistiche OPT Banco, dettaglio/elenco rendicontazioni Operatore e il test del
dataset. Le modifiche Java G3 riguardano esclusivamente `ShowcaseDataset`.
Dominio, controller, servizi, sicurezza, persistenza e catalogo iniziale restano
quelli G1/G2; layout e interazioni già approvati seguono G3.

Il binario H2 `picus-showcase-v32.mv.db` proviene dal commit storico `c2b6d03`
ed è già presente nell'antenato comune: non presenta differenze fra i due rami.
Non viene aperto, modificato o aggiunto alla consegna. Configurazioni e upgrade SQL
G1/G2 devono restare invariati. I test usano database in memoria o file temporanei;
la demo V36 deve usare un percorso separato sotto `.local-data`.

## Conflitti risolti e decisioni

Merge avviato con `git merge --no-commit --no-ff V35.21b`. Tre conflitti effettivi:

- `fragments/app-layout.html`: struttura, asset, contatori, raggruppamenti e
  breadcrumb G3; reinseriti tutti i link esclusivi G1 (comunicazioni nei tre
  ruoli e profilo organizzativo OPT) e lo stylesheet comunicazioni. Le anagrafiche
  complete sono raggiungibili dalla pagina Anagrafiche e territorio esistente.
- `operator/reports/detail.html`: mantenuti navigazione per sezioni e ancore G3;
  aggiunti donne/uomini e nuove fasce di età G1, conservando i campi legacy, gli
  avvisi sui 65 anni, i nomi dei campi, le versioni e tutti i form originali.
- `banco/reports/opt-statistics.html`: mantenute le nuove ripartizioni G1 insieme
  al chiarimento G3 sulle categorie sovrapponibili e sulle barre statistiche.

Il merge automatico di `operator/reports/index.html` conserva il collegamento
ai documenti trimestrali originali e la veste G3. Il test showcase conserva le
asserzioni G1 sul catalogo da 19 misure (12 iniziali + 7 esclusivamente showcase)
e sulla sua idempotenza, con il selettore grafico aggiornato da G3.
Nessun file di dominio, sicurezza, controller o upgrade SQL G1/G2 è sostituito.
Nessuna nuova dipendenza frontend. Le schermate già approvate sono quelle G3.

## Funzionalità preservate

Anagrafiche complete OPT/operatori; creazione, reset, revoca e riattivazione
account; completamento profilo OPT; catalogo iniziale di 12 misure; matching;
revisioni delle offerte e conservazione della versione approvata; comunicazioni
con anteprima, gruppi, destinatari, allegati e storico; inbox per OPT/Operatore;
documenti trimestrali PDF/XLSX; rendicontazione guidata, revisioni e statistiche
demografiche OPT; richieste, proposte e appuntamenti.

Conservati dashboard Banco/OPT/Operatore, richieste su pagina dedicata con schede
e storico, componente appuntamenti condiviso con split desktop e drawer mobile,
calendario/filtri/ricerca, wizard OPT a passaggio unico, Inter locale, icone Lucide,
palette semantica, focus e modali circoscritte. Le verifiche browser sono indicate
separatamente: la conservazione dei sorgenti non equivale a certificazione WCAG.

## Dataset e isolamento

Il seed accetta soltanto l'URL file V36
`jdbc:h2:file:./.local-data/v36/picus-demo;DB_CLOSE_ON_EXIT=FALSE` e i due URL
in memoria espliciti dei test showcase. L'URL file V35 non è più accettato.
L'arricchimento Operatore resta opzionale e disabilitato per default; usa i
contratti applicativi, non scrive direttamente nelle tabelle e non modifica
rendicontazioni esistenti. Non vengono creati account per gli operatori ESTERNO_OPT.

L'opzione ripristina gli scenari mancanti se riattivata dopo attività manuali:
usarla per la preparazione, poi avviare senza `-OperatorScenarios`. Non costituisce
un meccanismo di migrazione o ripristino dei dati reali.

## Verifiche

- Base G1/G2: `clean verify`, **743 test, 0 fallimenti, 0 errori, 0 saltati**.
  Log locale escluso dal commit: `.integration-evidence/base-verify-isolated.log`.
- Tentativo preliminare con URL H2 in memoria imposto globalmente: 743 test,
  1 fallimento e 22 errori per interferenza fra contesti sullo stesso schema.
  Ripetuto correttamente usando `generate-unique-name=true`, gli URL dedicati
  dei test e i file temporanei delle prove di riavvio, senza modificare i test.
- Sintassi dei 20 file JavaScript applicativi: `node --check`, nessun errore.
- Nomi dei campi dei form G1 nei quattro template condivisi: nessuna perdita.

- Integrazione: `clean verify`, **744 test, 0 fallimenti, 0 errori, 0 saltati**,
  inclusi tutti i 743 test preesistenti e `ShowcaseOperatorScenariosTest`.
  Log locale: `.integration-evidence/merged-verify.log` (14 dicembre 2026).
  I test di presentazione aggiornati da G3 sostituiscono testi/selettori obsoleti
  e verificano stato, ID, URL e dati nelle nuove sorgenti HTML delle dashboard.
  Le prove di dominio, autorizzazione, CSRF, persistenza e validazione non vengono
  indebolite o escluse.
- Rendering reale Thymeleaf nella suite: richieste e workflow di tutti i 25
  scenari base, anagrafiche/account, profilo, comunicazioni (anteprima, dettaglio,
  gruppi e inbox), documenti trimestrali/ricevute, offerte e rendicontazione con
  nuove ripartizioni. La suite comprende login, isolamento dei ruoli e ownership,
  revoche, matching, versione approvata delle offerte, proposte, appuntamenti,
  upload/download e riavvio dei moduli persistenti.
- Browser Chromium/Playwright su applicazione Spring reale: **59 visite, 33 URL
  distinti**, nei tre ruoli; **18 controlli responsive** su dashboard e agende a
  1440/390/320 px, nessun overflow globale nel campione. Pannello appuntamenti nei
  tre ruoli: split desktop, modale mobile, chiusura ed Escape; presenti i form
  server (3 Banco, 1 OPT, 1 Operatore nel campione). Tre accessi incrociati di ruolo
  restituiscono 403. Nessuna eccezione JavaScript, errore console o risposta 500
  osservata in questa esecuzione. Log: `.integration-evidence/browser-smoke-result.txt`.
- Ulteriori **27 controlli browser**: calendario e URL, ritorno alla lista,
  ricerca e azzeramento, filtro annullati Banco, focus restituito dopo Escape,
  wizard OPT con organizzazione derivata server-side e CSRF, selezione tramite
  combobox grafica e invio reale di una richiesta sintetica. Nessuna eccezione JS.
  Log: `.integration-evidence/browser-interactions-result.txt`.
- Ulteriori **12 pagine nuove G1/G2** a 320 px: HTTP 200, nessun overflow globale
  o errore JS (registri, comunicazioni/gruppi/inbox, profilo OPT, documenti,
  statistiche e rendicontazione). Log: `.integration-evidence/new-pages-responsive-result.txt`.
- Primo avvio demo su file nuovo: **34 richieste, 14 appuntamenti, 8 offerte OPT,
  9 offerte professionali/remoto**; 9 scenari opzionali aggiunti. Il wizard browser
  ha poi inserito una richiesta ulteriore. Riavvio sullo stesso file con opt-in:
  **0 nuovi scenari**, database riconosciuto già popolato, nessuna sovrascrittura.
  Log: `.integration-evidence/demo-first-start.log`, `.integration-evidence/demo-restart.log`.
- `git diff --check` e `git diff --cached --check`: superati; nessun conflitto
  residuo. Database, configurazioni datasource, upgrade SQL e POM invariati
  rispetto a G1/G2. Nessun binario H2 nell'elenco delle modifiche del merge.

## Regressioni residue e limiti del collaudo

Nessuna regressione emersa nelle verifiche eseguite. Non è un audit completo WCAG,
né un collaudo Firefox/WebKit o di tutte le combinazioni di stato/segnalazione nel
browser. Upload PDF/XLSX, allegati comunicazioni e operazioni account sono coperti
dalla suite Java/MVC; non sono stati ripetuti tutti manualmente nel browser.
Il file XLSX ufficiale del committente non è disponibile per una verifica cella
per cella. Restano le decisioni di dominio riportate sotto, incluso il problema
già noto degli erogatori con account revocati.

I primi tentativi degli script browser si sono fermati per sincronizzazione del
fetch del pannello e per il selettore nativo nascosto dal combobox: corretti gli
script di collaudo, nessuna modifica applicativa necessaria. I conteggi sopra
si riferiscono alle esecuzioni complete riuscite.

## Decisioni ancora necessarie

- Problema noto separato: selezione di erogatori con account revocati. Non è
  stata introdotta una nuova politica di esclusione, riattivazione o riallocazione:
  occorre una decisione del committente coordinata con G1/G2. I controlli di
  autenticazione e accesso esistenti restano invariati.
- Fascia esatta dei 65 anni, periodicità/obbligatorietà delle ripartizioni,
  semantica nuclei/rete e confronto con XLSX ufficiale, come indicato da G1.
- Firme, correzione/sostituzione dei documenti trimestrali, retention e condizioni
  di esercizio degli allegati; il percorso guidato non sostituisce il documento
  ufficiale senza approvazione.
- Notifiche applicative G3 (campanella, lettura, deduplicazione) e invio email P1:
  nessun endpoint o stato di dominio aggiunto durante questa integrazione.

## Pagine da rifinire in V36.1

Le nuove pagine usano il layout condiviso e conservano i form G1/G2:

- Anagrafiche OPT: `/banco/organizations/registry` e relativo dettaglio/account.
- Anagrafiche Operatori: `/banco/operators/registry` e relativo dettaglio/account.
- Profilo organizzativo: `/opt/profile`.
- Comunicazioni Banco, anteprima, dettaglio, gruppi; inbox/dettaglio OPT e Operatore.
- Documenti trimestrali Banco/Operatore e ricevuta di trasmissione.
- Nuove ripartizioni demografiche OPT e Operatore, incluse le letture Banco.

Il redesign approfondito di queste pagine è rinviato a V36.1; dashboard, richieste,
proposte e appuntamenti G3 già approvati non vengono reinventati.

## Avvio PowerShell della demo V36

Da una nuova sessione PowerShell, scegliere una password locale senza salvarla
nei sorgenti o nella documentazione. Comando completo:

```powershell
Set-Location 'C:\Users\gabry\Desktop\PICUS_NUOVO\picus-ui\PICUS-V36-INTEGRATION'
$demoSecret = Read-Host 'Password della demo V36' -AsSecureString
$env:PICUS_DEMO_PASSWORD = [System.Net.NetworkCredential]::new('', $demoSecret).Password
.\tools\start-v36-demo.ps1 -Port 8136 -OperatorScenarios
```

Richiede Java 21 e il JAR prodotto da `.\mvnw.cmd clean verify`.
Lo script verifica il worktree e usa `integrated-demo,showcase`, schema `update`
e URL `jdbc:h2:file:./.local-data/v36/picus-demo;DB_CLOSE_ON_EXIT=FALSE`.
URL browser: `http://localhost:8136/login`; utenti sintetici `banco`, `opt_a`,
`opt_b`, `operator_internal`, `operator_external`, con la password scelta al
primo avvio (gli account persistenti non vengono resettati dai seed).

Negli avvii successivi omettere `-OperatorScenarios`. Non usare lo script V35
e non puntare questo profilo a database esistenti fuori dal percorso V36.
I file `.local-data`, le evidenze locali e gli artefatti Playwright sono esclusi
dal commit. Non viene distribuito alcun nuovo database o credenziale.

A fine collaudo il processo QA è stato arrestato e il solo database sintetico
creato in questa sessione è stato conservato come
`.local-data/v36/qa-verified.mv.db`, senza sovrascrivere altri file. In questo modo
il comando sopra crea un database demo nuovo con la password scelta dall'utente;
non occorre riutilizzare le credenziali sintetiche del collaudo. Il database V35
originale è sempre rimasto intatto.
