# Step 9.11B — Segnalazioni OPT e dipendenze aperte

Patch locale proposta da G3, dopo 9.11A. Da revisionare con G2 prima di pubblicare.

## Modifiche
- `PublishedAppointmentView` espone la versione effettiva; `AppointmentViews` la copia dal dominio senza inventarla. Nessuna nuova informazione sul destinatario o sull’assistito.
- Il controller OPT carica anche le segnalazioni proprie degli appuntamenti pubblicati. Il form usa il POST già esistente, con versione, motivo, tipo e protezione CSRF di Spring Security/Thymeleaf. Disponibile soltanto in stato PUBLISHED, nella lista appuntamenti e nel dettaglio richiesta; le versioni storiche restano consultabili.
- Il Banco continua a decidere: il servizio verifica partecipante, versione e stato. Nessuna modifica delle autorizzazioni o della politica di ciclo di vita.
- Aggiunto un test al flusso appuntamenti, per verifica versione, segnalazione del richiedente, visibilità Banco e stato immutato. I test già presenti verificano isolamento e mancata pubblicazione.

## Collaudo
1. `./mvnw.cmd "-Dtest=AppointmentFlowIntegrationTest,PicusWalkingSkeletonEndToEndTest" test`
2. `./mvnw.cmd clean verify`
3. Browser: OPT A richiedente, OPT B erogatrice, Banco conferma pubblicazione dopo conferma erogatrice. Da OPT A inviare una segnalazione, verificare che rimanga PUBLISHED e che Banco veda la segnalazione OPEN. Verificare che non compaia il form prima della pubblicazione o nello storico terminale.

## Dipendenze residue da concordare (non implementate)
| Owner | Necessità | Criterio di completamento |
|---|---|---|
| G2 con G1 | Offerte operatori e Centro PICUS, fonti matching, lookup selezione e disponibilità | Dati reali, ranking completo, flusso incarico fino a prestazione verificata, senza offerte inventate |
| G1/G2 | OptMeasureEligibilityLookup | Definire validità trimestrale e storica delle offerte, sospensioni e misure disattivate. Adapter unico, test su periodi passati e ownership |
| G1/G2 | Import prestazioni con fine facoltativa | Stabilire come acquisire una fine valida senza inventare durata; convalidare anche misure storiche disattivate |
| G3 | Collaudo e design system | Verificare tutti i flussi supportati e documentare quelli bloccati, desktop/mobile, accessibilità, Figma |

Non usare il profilo demo come soluzione. Non marcare il matching completo con fonti mancanti. Non effettuare push o merge remoto senza revisione con G1/G2. La patch non risolve le dipendenze elencate sopra.
