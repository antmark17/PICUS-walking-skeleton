# PICUS V36.9 — Scenari dimostrativi

Per il collaudo manuale e per il video. Offerte, richieste, appuntamenti, comunicazioni, contatti e indirizzi email sono **simulati**; le organizzazioni e i confini comunali sono reali (elenco ufficiale OPT e ISTAT).

## Preparazione

```powershell
$env:PICUS_DEMO_PASSWORD = '<almeno 12 caratteri>'
.\tools\start-picus.ps1 -DataDirectory ./.local-data/video     # http://localhost:8136/login
```

Con `-DataDirectory` si lavora su un database nuovo senza toccare quello abituale. Per ripartire da zero: `-Reset` (il database precedente viene spostato, non cancellato). Tutti gli account usano la password di `PICUS_DEMO_PASSWORD`. Le date degli appuntamenti si calcolano dal giorno del primo avvio.

Per passare da un ruolo all'altro conviene tenere tre finestre separate (normale, anonima, secondo browser).

## Account

| Account | Organizzazione o persona | Comune | Ruolo nella demo |
|---|---|---|---|
| `banco` | Banco Alimentare | — | coordina |
| `opt_demo_01` | ASSOCIAZIONE CROCE BIANCA SALERNO | Salerno | richiedente |
| `opt_demo_02` | ASSOCIAZIONE +SUD | Salerno | richiedente |
| `opt_demo_03` | PARROCCHIA S.MARIA AD MARTYRES | Salerno | erogatrice (2 appuntamenti) |
| `opt_demo_04` | ASSOCIAZIONE FILOTEA | Salerno | erogatrice (nessun appuntamento); censisce un operatore proprio |
| `opt_demo_05` | COMUNE DI PONTECAGNANO FAIANO | Pontecagnano Faiano | erogatrice confinante |
| `opt_demo_07` | OPT di Napoli | Napoli | offre ma non è confinante: esclusa |
| `opt_demo_11` | PARROCCHIA S.ALFONSO | Cava de' Tirreni | **account disattivato** |
| `opt_demo_12` | PARROCCHIA SANTA MARIA DELLE GRAZIE | Castellabate | richiedente da remoto |
| `operator_internal` | Operatore Interno Banco | Salerno | operatore del programma |
| `operator_external` | Operatore Esterno Banco | Cava de' Tirreni | operatore confinante |

---

## 1. Ordine dei candidati (REQ-05, MIS-04)

- **Account:** `banco`. **Misura:** Tutela legale. **Richiedente:** ASSOCIAZIONE CROCE BIANCA SALERNO.
- **Percorso:** Richieste → la riga «Tutela legale · Croce Bianca» con «Scegli erogatore».
- **Azioni:** guardare la scheda «Prima scelta consigliata», la mappa numerata e «Tutti i candidati, in ordine».
- **Atteso:** 1) Operatore Interno Banco (stesso comune, operatore del programma); 2) ASSOCIAZIONE FILOTEA (0 appuntamenti); 3) PARROCCHIA S.MARIA AD MARTYRES (2 appuntamenti); 4) Operatore Esterno Banco (confinante); 5) COMUNE DI PONTECAGNANO FAIANO. Napoli non compare; l'account disattivato è indicato come non proposto.

## 2. Richiesta, rifiuto, candidato successivo, appuntamento (REQ-01, 03, 06, 07; INT-01, 02, 03)

1. `opt_demo_02` → Le mie richieste → Nuova richiesta → **Tutela legale** → Invia richiesta. *Atteso:* dettaglio «Da valutare».
2. `banco` → Richieste → apre la richiesta → Avvia elaborazione → Continua gestione. Scegli erogatore → spunta la verifica → Invia proposta. *Atteso:* «Attesa operatore: proposta».
3. `operator_internal` → Proposte ricevute → Rifiuta proposta → motivo → Conferma rifiuto.
4. `banco` → stessa richiesta. *Atteso:* prima scelta ASSOCIAZIONE FILOTEA, con il motivo («meno appuntamenti attivi»). Invia la proposta.
5. `opt_demo_04` → Proposte ricevute → **Accetta proposta**. *Atteso:* «In attesa di programmazione».
6. `banco` → Programma appuntamento. L'indirizzo è già quello della sede (Via Ligea), con la posizione. Si può cercare un altro indirizzo oppure toccare la mappa. Indicare data, orari, referente, telefono → Crea appuntamento. *Atteso:* «Attesa conferma OPT».
7. `opt_demo_04` → Appuntamenti → apre l'appuntamento → **Conferma dettagli**.
8. `banco` → stessa richiesta → Pubblica.
9. `opt_demo_02` → Le mie richieste → la richiesta. *Atteso:* appuntamento «Pubblicato», mappa, «Apri in Google Maps», **Aggiungi al calendario** (scarica il file `.ics`).

## 3. Rifiuto definitivo (REQ-08)

- `opt_demo_01` → Nuova richiesta → **Prima assistenza medica**.
- `banco` → apre → Avvia elaborazione. *Atteso:* «Nessun erogatore disponibile».
- Menu «Altre operazioni» (⋯) → Rifiuta richiesta → «Nessun erogatore idoneo» → conferma.
- `opt_demo_01` → la richiesta. *Atteso:* «Rifiutata», «Il Banco non ha trovato un erogatore idoneo per questa misura» e lo storico in Avanzamento.

## 4. Centro PICUS da remoto

- `banco` → Richieste → «Sostegno psicologico · PARROCCHIA SANTA MARIA DELLE GRAZIE» con «Scegli erogatore». *Atteso:* solo l'alternativa da remoto, perché sul territorio non c'è nessuno.
- `opt_demo_12` → Appuntamenti. *Atteso:* appuntamento da remoto con «Apri videochiamata», senza mappa.

## 5. Comunicazione con allegato (COM-01, 02, 04)

1. `banco` → Comunicazioni → Nuova comunicazione → Categoria «OPT» → Anteprima destinatari → oggetto, testo, un PDF → Anteprima messaggio → Conferma e invia.
2. `opt_demo_01` → Comunicazioni → apre il messaggio → scarica l'allegato.
3. `banco` → **Posta di prova** (entro pochi secondi). *Atteso:* le email di avviso agli account con indirizzo verificato.

## 6. Verifica dell'indirizzo email (COM-04)

1. `opt_demo_03` → Notifiche email → scrive `sede.tre@demo.picus.test` e salva. *Atteso:* «Da verificare».
2. `banco` → Posta di prova → messaggio «conferma il tuo indirizzo email» → Apri il collegamento → Conferma indirizzo.
3. `opt_demo_03` → Notifiche email. *Atteso:* «Verificato». Il collegamento usato una volta non vale più.

In questo ambiente **nessuna email esce dal computer**: ogni messaggio è un file `.eml` nella cartella `mail` dei dati. La consegna reale richiede un server SMTP e non è stata collaudata.

## 7. Reperibilità (DISP-01)

- `operator_internal` → Reperibilità → «+» su un giorno futuro → Dalle/Alle → Aggiungi. Modifica ed Elimina sono in «Intervalli del mese».
- Provare un orario sovrapposto. *Atteso:* messaggio di sovrapposizione.
- `banco` → Anagrafiche e territorio → Reperibilità. *Atteso:* lo stesso intervallo.

## 8. Catalogo (MIS-03, MIS-04)

- `banco` → Catalogo. *Atteso:* 12 misure, 7 attive e 5 disattivate (Altro, Educativa alimentare, Accompagnamento ai servizi, Informazione consulenza e orientamento, Gestione del bilancio familiare).
- `opt_demo_01` → Nuova richiesta. *Atteso:* solo le 7 attive, ognuna con la descrizione.

## 9. Rendicontazione e riepiloghi (REN-01, 02; MIS-05; REP-01, 02, 03)

- `operator_internal` → Le mie schede: 4° trimestre 2026 «Inviata». `operator_external` → la bozza: compilare i campi e Salva bozza.
- `banco` → Rendicontazione → apre la scheda ricevuta → Scarica PDF / CSV.
- `opt_demo_01` → Offerte e rendicontazione → Conteggi trimestrali; `banco` → Statistiche OPT.
- `banco` → Riepiloghi → filtri → **Esporta CSV**. *Atteso:* solo conteggi aggregati.

## 10. Isolamento (SEC-01, SEC-02)

- `opt_demo_03`: incollare l'indirizzo di una richiesta di `opt_demo_01`. *Atteso:* pagina non trovata.
- `opt_demo_01`: aprire `/banco/dashboard`. *Atteso:* accesso negato.
- `opt_demo_11`: il login viene rifiutato.

## Traccia breve per il video (6–8 minuti)

Scenario 1 (ordine dei candidati) → 2 (richiesta fino al calendario) → 5 (comunicazione e posta di prova) → 7 (reperibilità) → 9 (riepiloghi ed esportazione) → 10 (accesso negato).

Cosa non mostrare come fatto: invio di email reali, importazione nel calendario di un telefono se non è stata provata prima, prove di carico.

## Ripresa V36.9.1 su dataset nuovo

Per la registrazione di dicembre 2026 usare una directory dedicata mai aperta prima. Le date cambiano al primo avvio. Cercare le righe per misura, richiedente e azione. Non inquadrare credenziali o token. Usare le tre sessioni indicate in Preparazione.

1. Con `banco`, Salerno, aprire Tutela legale di Croce Bianca con «Scegli erogatore». Mostrare mappa e graduatoria dello scenario 1 prima di modificare gli appuntamenti.
2. In Richieste aprire Sostegno scolastico di +SUD con «Programma appuntamento». Sostituire la sede con «Via Roma 1» a Salerno, scegliere il primo suggerimento esatto e mostrare il punto. Indicare il prossimo martedì libero dalle 11 alle 12, referente «Referente Demo» e numero sintetico 390000000000. Creare e ricaricare. Atteso «Attesa OPT» e stesso indirizzo.
3. Con `opt_demo_01`, Salerno, aprire l’appuntamento pubblicato Accoglienza e ascolto. Scorrere il dettaglio fino alla mappa, mostrare l’avviso di precisione e scaricare il calendario. Con `opt_demo_12`, Castellabate, mostrare Sostegno psicologico da remoto senza mappa.
4. Tornare a `opt_demo_01` e aprire Prima assistenza medica già rifiutata. Leggere il motivo sopra lo storico. In Comunicazioni aprire «Calendario delle consegne di gennaio» e scaricare calendario-consegne.txt. Il testo riporta 12, 21 e 30 gennaio.
5. Con `operator_external`, Cava de’ Tirreni, aprire la bozza in Le mie schede. Indicare Salerno come luogo di nascita simulato. Passare per attività e conteggi, tornare al primo passo e salvare. Riaprire e verificare il valore. Nel riepilogo confermare l’accuratezza e inviare. Questa azione cambia lo stato della bozza.
6. Con `banco`, aprire Rendicontazione e la scheda dell’Operatore Esterno. Verificare Salerno e scaricare PDF e CSV. Chiudere con Statistiche OPT, Sostegno scolastico di Croce Bianca, quindi Riepiloghi. Le categorie trasversali possono sovrapporsi.
