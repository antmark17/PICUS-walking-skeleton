# G1 V35 - Communications (US-COM-01/02/03)

## Perimetro

Implementazione P0 delle issue #15, #18 e #23 del backlog GR-12.
ADR-017 (#64) rimane Proposed; questo blocco adotta provvisoriamente il confine
modulare nel monolite, senza dichiarare l'ADR approvato. US-COM-04 (#59), email,
SMTP e outbox rimangono un'attivita P1 separata; nessun invio automatico delle
scadenze, chat, tracking della lettura o notifica delle proposte aggiunto qui.

## Flussi e contratti

- Banco: `/banco/communications` (storico invii e scelta categoria/gruppo),
  `/banco/communications/groups` (creazione e modifica dei gruppi omogenei).
- Anteprima POST con CSRF: lista nominale degli account abilitati, esclusione dei
  membri non disponibili. Token univoco nella sessione, durata 30 minuti.
  L'invio ricontrolla i destinatari, rifiuta anteprime obsolete, pubblica in una
  transazione messaggio, snapshot dei destinatari e allegati. Il token e anche
  l'ID del messaggio e il vincolo PK impedisce il doppio invio dello stesso token.
- Inbox OPT e operatore: `/opt/communications` e `/operator/communications`.
  Accesso per ruolo + ID + username presenti nello snapshot, verificando anche
  l'abilitazione corrente dell'account. Il destinatario non riceve la lista degli
  altri membri. I gruppi modificati non alterano le comunicazioni gia inviate.
- Gli operatori ESTERNO_OPT senza account non ricevono messaggi individuali;
  il canale organizzativo OPT resta disponibile. Nessun account viene creato.
- `identity.api.CommunicationRecipientDirectory` e una porta interna di lettura:
  restituisce esclusivamente identita/nomi, nessuna credenziale. Communications
  dipende dalla porta, non da entity o repository Identity. I controller usano
  `CommunicationUseCases`; `CommunicationRepository` e la porta di persistenza.
- Tabelle nuove: communication_groups, communication_group_members,
  communication_messages, communication_recipients, communication_attachments.
  H2/Hibernate aggiorna lo schema come nel progetto esistente. Nessuna tabella
  preesistente cancellata o migrata; nessuna modifica alle offerte/proposte G2.

## Decisioni provvisorie da confermare

- Solo account esistenti, abilitati e idonei possono essere aggiunti ai gruppi.
  Membri precedentemente selezionati e poi revocati possono essere mantenuti o
  rimossi; non sono destinatari di nuovi invii finche non autorizzati. Un gruppo
  deve avere almeno un membro; un invio deve avere almeno un destinatario.
- PDF e TXT UTF-8 soltanto, 5 file, 5 MiB ciascuno, 15 MiB complessivi, nomi ASCII
  semplici; limite multipart globale 5MB/file e 16MB/request (da verificare con
  gli altri flussi di upload). Firma PDF e decodifica TXT sono controlli minimi,
  non un antivirus o una garanzia di sicurezza dei documenti. Download come
  attachment/octet-stream, no-store e nosniff; niente percorsi del filesystem
  derivati dai nomi utente. Definire tipi ammessi, limiti, scanner e retention
  prima dell'uso con dati reali. Vietato inserire identificativi degli assistiti
  nel testo o negli allegati; il software non puo garantire tale vincolo nel testo
  libero. Accessi e conservazione da convalidare con Banco e gruppo G3.
- Oggetto 200 caratteri, testo 10000, gruppo 120; nessun vincolo di unicita del
  nome gruppo (identificato da UUID e categoria). Nessuna cancellazione dello
  storico in questa fase. Nessuna autorizzazione di ricezione basata solo sulla
  membership corrente. Il Banco conserva la lista nominale degli invii.
- L'invio verifica l'idoneita al momento della risoluzione. Una revoca concorrente
  puo rendere un destinatario indisponibile subito dopo; accesso e download
  ricontrollano sempre l'account. Una richiesta gia in corso non puo essere
  annullata retroattivamente. Non si introduce locking globale su Identity.

## Test e demo

`./mvnw clean verify` oppure `.\mvnw.cmd clean verify` (Windows). I test del blocco
coprono preview, categorie, snapshot, accesso incrociato, revoche, autorizzazioni,
CSRF, download, validazione file, gruppi obsoleti, token e persistenza dopo restart.
Il collaudo va eseguito localmente prima del commit/push; la veste grafica e le
politiche di esercizio restano da convalidare in integrazione.
