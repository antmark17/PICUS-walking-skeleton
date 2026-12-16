# V35 G1 — Fase 5, rendicontazione trimestrale (REN-01 / REN-02)

## Percorso richiesto dalle issue #26 e #29
- L'operatore pagato dal Banco trasmette il documento compilato autonomamente da `/operator/reports/documents`. Il trimestre e l'identita autenticata sono registrati nel sistema. Non sono richiesti appuntamenti, OPT o misure.
- Il Banco consulta `/banco/reports/documents`, filtra per periodo/operatore e scarica gli stessi byte. La ricevuta include data, identificativo, nome del documento e SHA-256. Non attesta firma, accuratezza o approvazione.
- La UI esplicita che il documento originale e il percorso guidato V34 sono distinti; i contatori legacy non includono i documenti originali. Il percorso guidato e le revisioni esistenti non vengono cancellati. La sostituzione del documento ufficiale con una compilazione guidata necessita di approvazione.
- Nessun invio al portale ministeriale. Nessun dato identificativo degli assistiti deve essere incluso nel file; conferma esplicita del mittente e verifica umana del Banco. Non viene analizzato il contenuto per individuare dati personali o verificare le formule.

## Tracciato del committente: confronto con piano operativo V34 v2.0, pp. 3-4
| Sezione | Documento originale | Percorso guidato V34/V35 |
|---|---|---|
| Nome, cognome, luogo/data nascita, CF | Conservato nel file, se compilato | Non tutti i campi presenti |
| Professione: assistente sociale, psicologo, mediatore socio culturale | Conservata nel file | Non equiparare al tipo di account |
| Contratti e livelli C3, D1, D2, D3, E1, E2 | Conservati nel file | Non strutturati |
| Costo lordo, ore, trimestre | Conservati nel file; periodo associato anche a livello di ricevuta | Ore attivita non equivalgono alle ore contrattuali |
| Nuclei, destinatari, donne/uomini, fasce eta, categorie sovrapponibili | Conservati nel file | Nuovi conteggi demografici nel form, nelle letture e nel PDF/CSV; validatori fase 3 |
| Nuclei accompagnati ai servizi pubblici/privati | Conservati nel file | Non strutturati |
| Firma operatore sociale | Originale conservato | Nessuna firma digitale presunta |

Il file Excel originale non e stato reperito in questa sessione: nessuna pretesa di validazione cella per cella. Restano da confermare fascia esatta dei 65 anni, firme, obbligatorieta, regole di sostituzione e retention. I PDF/CSV del percorso guidato sono riepiloghi applicativi, non il tracciato ministeriale. Non vengono riclassificati i dati storici 65+.

## Decisioni tecniche provvisorie
- PDF/XLSX (massimo 5 MiB, coerente con multipart Fase 4). Controlli strutturali limitati: PDFBox senza rendering, XML principali XLSX con DTD/risorse esterne disabilitate, nome senza percorsi, blocco di componenti XLSX macro/externalLinks/embedding noti e decompressione limitata. Non sono antivirus, validazione completa OOXML o PDF, ne controllo firma; download forzato come allegato, senza rendering server-side. Per uso reale definire scansione malware, limiti, protezione storage e backup.
- Un documento originale per operatore/trimestre, senza sovrascrittura o cancellazione automatica; eventuali correzioni richiedono una decisione sulla revisione. Vincolo univoco database.
- Il servizio riusa la porta di sola lettura Identity `CommunicationRecipientDirectory` introdotta in Fase 4 per verificare account attivi ed eleggibili. Nessuna dipendenza dal dominio Communications. Banco conserva lo storico dopo revoca o cambio tipologia.
- Schema additivo `quarterly_documents`, colonne delle schede storiche invariate. Non eseguire reset del database. I dati amministrativi del documento sono protetti da accesso autenticato e ownership; niente log del contenuto. Cifratura at-rest e retention sono decisioni di deployment, non realizzate da questo script.

## Collaudo
Test strutturali file, test MVC login reale, invio, ricevuta, download identico, filtri, duplicato, CSRF, ruolo, isolamento e revoca. Test del nuovo form demografico, export PDF/CSV e riavvio del DB file. Eseguire `mvnw clean verify`; verificare inoltre manualmente modello reale compilato, firma e flusso browser multipart. Nessuna issue chiusa automaticamente.
