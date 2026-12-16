# PICUS — Design system (stato effettivo V36.4d, rilevato da CSS e schermate renderizzate)

Documento descrittivo: registra ciò che il frontend **già fa**. Non introduce uno stile nuovo e prevale su qualsiasi
preferenza estetica di skill o librerie (Hallmark, shadcn, ecc.), usate solo come riferimento per audit e comportamento.
Stack: Thymeleaf, HTML, CSS e JavaScript vanilla. Nessun framework UI.

## Principi
- Tema **chiaro**, interfaccia di lavoro quotidiano: densa, sobria, senza decorazioni, gradienti o card superflue.
- **Verde istituzionale** per azioni principali, tab/stati positivi e testo di sezione; **arancione** per attenzione,
  selezione e tab attiva; **rosso** solo per errori e azioni distruttive.
- Un'informazione = un solo posto. Testi brevi, in italiano, verbi all'infinito/imperativo nelle azioni.

## Token (in `picus.css`, `picus-brand.css`, `picus-refinement.css`)
| Token | Valore | Uso |
|---|---|---|
| `--picus-green` / `--picus-green-dark` | `#395E14` / `#2d4b10` | Marchio |
| `--primary`, `--ring` | `#047857` | Pulsante primario, focus |
| `--brand-green-ink` / `--brand-green-soft` | `#065F46` / `#ECFDF5` | Titoli di gruppo, chip selezionati, righe evidenziate |
| `--brand-orange` / `-ink` / `-soft` | `#F68B1F` / `#9A3412` / `#FFF1E2` | Tab attiva (bordo 2 px), attenzione |
| `--g349-attention-bg/ink` | `#ffedd5` / `#9a3412` | Stato "attenzione" (`data-tone=warn`) |
| `--destructive` | `#B91C1C` | Errori, revoche |
| `--foreground`, `--muted-foreground`, `--muted`, `--border`, `--card` | `#0F172A`, `#475569`, `#F1F5F9`, `#DDE3EA`, `#fff` | Testo, secondario, sfondi neutri, bordi |
| `--radius` | `0.25rem` | Campi e pulsanti (le schede usano 6–16 px) |
| `--font` | Plus Jakarta Sans / Inter (self-hosted in `static/css/picus-inter`), poi system-ui | Tutta l'app, corpo 13–14 px |

Esiste anche la variante `.dark`, mantenuta per ogni nuovo componente tramite i soli token.

## Layout
- Sidebar a sinistra (256 px, collassabile), topbar 56 px con area (`BANCO`/`OPT`/`OPERATORE`) e account; contenuto in
  `.main > .content`. Pagine di registro: `.v361-registry` con `.page-heading`, tab `.v361-tabs` e pannelli `.dashboard-panel`.
- Breakpoint usati: 1100 (dettaglio a colonna singola), 1000 (tabelle → schede), 767 (campi a colonna singola, target ≥ 44 px).

## Componenti ricorrenti
- **Pulsanti**: `.primary-button` (verde), `.secondary-button` (contorno), `.g3-destructive-button` (rosso).
- **Form**: `.g3-form` + `.g3-fields` (2 colonne, 1 sotto 768 px) con `label` che avvolge il campo; gruppi `fieldset.v361-group`
  con `legend` verde 14/600; suggerimenti `.v361-hint` 12 px; campo invalido: bordo `--destructive` (`:user-invalid`).
- **Campi**: altezza ~36 px (44 px su mobile), bordo `--input`/`--border`, raggio `--radius`, focus con anello verde 2 px.
- **Stati**: `.dashboard-status[data-tone=ok|warn|off|neutral]` (pillola 12 px) — verde, arancione, rosso, grigio.
- **Dialog**: `dialog.g3-modal` (header con chiusura, `.g3-dialog-body` scorrevole, footer fisso), larghezza `min(384|720px, 100% − 32px)`;
  sfondo sfocato leggero; apertura via `data-open-dialog`, chiusura via `data-close-dialog`.
- **Movimento**: breve e funzionale (`picus-motion.css`); sempre disattivabile con `prefers-reduced-motion`.
- **Accessibilità**: `:focus-visible` verde 2 px, skip-link, `.sr-only`, live region per i feedback.

## Aggiunte V36.5.2 (stesso linguaggio, nessun nuovo colore)
Autocompletamento indirizzo (`picus-address-v365.css/js`): campo combobox con elenco `listbox` (sfondo `--popover`, bordo `--border`,
opzione attiva `--brand-green-soft`), riga di stato discreta sotto il gruppo "Sede": verde = riconosciuto, arancione = posizione
approssimativa / da confermare, grigio = non verificato. Mai rosso: l'indirizzo non verificato non impedisce il salvataggio.

## Regole V36.9 (prevalgono sulle note precedenti)

- **Titoli** neri o antracite ovunque: `h1` 26/32 px peso 650 (22 px su mobile); `h2`–`h4` nel colore del testo. Il verde
  non colora più i titoli: resta per azioni, selezioni e stati. Lo strato è in coda a `picus-section-nav.css`.
- **Testi**: italiano semplice. Niente codici interni, enum, formule di validazione o spiegazioni di come funziona il
  sistema. Gli errori compaiono vicino al campo, solo quando servono.
- **Calendario**: un colore per stato, uguale in legenda e nelle voci. Arancione = attesa di qualcuno; verde = pubblicato;
  verde scuro = prestazione verificata; rosso = annullato; grigio = riprogrammato.
- **Catalogo**: elenco a righe compatte, attive prima.
- **Scelta della misura**: elenco a scelta singola con nome e descrizione.
- **Scelta del candidato**: mappa numerata al centro, scheda «Prima scelta consigliata», classifica compatta.

Debito noto (rilevato con Hallmark, non corretto): molti colori sono scritti direttamente nei fogli storici invece che nei
token e diverse spaziature escono dalla scala di 4 px. Un riordino va fatto come lavoro a sé, con confronto visivo.

## V36.9.1 · gerarchia e densità

Queste indicazioni prevalgono sulle precedenti. Inter, titoli antracite, verde per azioni e stati, arancione per selezione e precisione approssimativa. In picus-polish.css il titolo varia da 24 a 30 px, i pannelli usano 18 px e i gruppi 15 px. I conteggi hanno cifre tabulari. Nei riepiloghi la barra superiore indica le registrate e quella inferiore le confermate, con la stessa base. La scheda mantiene un solo form di salvataggio. Lo stepper porta il focus sul passaggio e conserva i controlli durante la navigazione. Le mappe usano PicusMap.tiles e riservano la numerazione al matching.

## V36.9.2 · territorio e appuntamenti

Il riferimento visivo è la coppia Erogatori e Anagrafiche e territorio. PicusMap.create gestisce Leaflet, i due layer Esri, i confini comunali ISTAT 2023, zoom, ricentramento e schermo intero. PicusMap.selectedTown condivide lo stile arancione del comune pertinente. Il codice ISTAT arriva dalla sede selezionata o dall’appuntamento autorizzato. La vista iniziale comprende comune e punto. Il pulsante Dettaglio strada ingrandisce il punto e Ricentra torna alla vista comunale.

Negli appuntamenti la cornice v366-frame include la legenda anche a schermo intero. Il cerchio da 34 px con simbolo del luogo è verde pieno per il punto preciso, bianco con profilo verde tratteggiato per quello approssimativo. In assenza di coordinate si mostra solo il territorio, quando disponibile. Nessun centroide sostituisce un indirizzo. Il popup accessibile da tastiera riporta indirizzo e precisione. La numerazione e la gerarchia di scelta restano riservate al matching. Per gli incontri remoti resta il collegamento alla videochiamata.
