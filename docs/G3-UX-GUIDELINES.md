# PICUS — regole UX riutilizzabili

V35.13 · 13 dicembre 2026 · modalità **Operate**: aiutare il Banco a completare un compito. Queste regole guidano le prossime sezioni; questa revisione modifica soltanto la gestione richiesta e il suo esito di avvio.

## Gerarchia e impaginazione

- Conservare Inter locale, verde PICUS, superfici e SVG Lucide esistenti. Nessuna nuova libreria.
- Titolo pagina 26 px, titolo sezione 19 px, nome erogatore 16 px, testo operativo 14 px, spiegazioni 13 px, etichette 12 px. Usare pesi 400–700 e interlinea 1,4–1,6; il peso distingue il dato dalla sua etichetta.
- Usare intervalli di 4, 8, 12, 16 e 20 px. Allineare i bordi del contenuto e raggruppare informazioni correlate; evitare altezze minime prive di una funzione.
- Desktop: identità, territorio, disponibilità e scelta sulla stessa riga. Sotto 1100 px passare a due colonne; sotto 768 px impilare i dati e allargare la scelta. Consentire nomi lunghi senza troncamenti obbligati.
- Il nome precede la tipologia. **Prima scelta** sta accanto al nome, solo quando esistono alternative, e significa esclusivamente primo nell’ordine restituito dal sistema.

## Azioni e testi

- Una sola azione ad alta enfasi nel gruppo visibile: verde pieno. Alternative e utilità: bordo neutro. Azioni distruttive: rosso, nel menu **Altre azioni**, con motivo e conferma esistenti.
- Le prossime azioni del Banco mantengono testo arancione senza pallini. Il colore non sostituisce la descrizione dell’azione o dello stato.
- Usare verbi concreti: «Avvia elaborazione», «Scegli erogatore», «Invia proposta». Preferire «richiesta» a «pratica» nei testi nuovi. Distinguere «Annulla» come uscita dalla conferma e «Annulla richiesta» come operazione definitiva.
- La scelta apre la conferma; non invia automaticamente. Conservare tutti i controlli, gli identificativi, le versioni, i motivi e i token dei form originali.
- In **Da valutare**, mostrare cosa controllare, che cosa cambia con l’avvio e un solo pulsante di avvio. Lo storico resta consultabile; non mettere in primo piano sezioni future vuote.
- Dopo un successo descrivere soltanto l’operazione effettivamente riuscita e offrire il prossimo passaggio disponibile. «Elaborazione avviata» non significa «Richiesta completata».
- Zero candidati: spiegare il risultato e collegare catalogo/offerte e riavvio ricerca. Uno: nessuna raccomandazione comparativa. Due o tre: ordine invariato, una sola Prima scelta, tutte le alternative selezionabili. Una ricerca parziale conserva avviso e consenso specifico.

## Interazione e accessibilità

- Usare controlli HTML nativi, nomi accessibili, stato espanso e focus visibile. Escape chiude orari/conferme e restituisce il focus al controllo di origine; frecce, Home ed End navigano le tab.
- Obiettivo contrasto testo 4,5:1; non affidarsi al solo colore. Controlli operativi desktop di circa 36–40 px; su schermi stretti almeno 44 px per i controlli modificati. Verificare anche zoom e larghezza 320 px.
- Durante l’avvio mostrare «Avvio in corso…», impedire il doppio invio e ripristinare il controllo tornando alla pagina. Comunicare il successo soltanto dal feedback reale del server.
- Per operazioni frequenti evitare coreografie e ritardi. Conservare il supporto a movimento ridotto; non aggiungere animazioni decorative al lavoro operativo.

## Riferimenti applicati criticamente

- Apple: [principi](https://developer.apple.com/design/human-interface-guidelines/design-principles/), [layout](https://developer.apple.com/design/human-interface-guidelines/layout), [pulsanti](https://developer.apple.com/design/human-interface-guidelines/buttons) — chiarezza, controllo dell’utente, adattamento, enfasi selettiva; nessuna imitazione dell’estetica Apple.
- Carbon: [button](https://www.carbondesignsystem.com/building-blocks/core/components/button/guidelines), [common actions](https://www.carbondesignsystem.com/building-blocks/core/patterns/common-actions/tab-1) — gerarchia e significato delle azioni. Si mantengono allineamento e geometria PICUS.
- Material 3: [typography](https://m3.material.io/styles/typography/overview), [applying type](https://m3.material.io/styles/typography/applying-type) — ruoli tipografici distinti, conservando Inter e la scala operativa PICUS.
- GOV.UK: [patterns](https://design-system.service.gov.uk/patterns/), [confirmation pages](https://design-system.service.gov.uk/patterns/confirmation-pages/) — esito e passo successivo. Qui si conferma l’avvio di una fase, non la conclusione dell’intera richiesta.
- [WCAG 2.2](https://www.w3.org/TR/WCAG22/): 1.4.3, 1.4.10, 2.1.1, 2.4.7, 2.4.11, 2.5.8 e 4.1.3 — contrasto, adattamento, tastiera, focus, bersagli e messaggi di stato. La verifica della revisione non equivale a una certificazione dell’applicazione.

## Contenitori dei dettagli (V35.20b)

- Richiesta: pagina dedicata con URL, schede e storico; non spostare il workflow in una modale.
- Appuntamento: componente condiviso Banco/OPT; split view da 1180 px, drawer modale sotto tale soglia. Selezione, ruolo e filtri nell'URL (`appointment`, `appointmentRole` quando necessario); X, Escape e clic fuori chiudono, con ripristino del focus. Selezionare un'altra riga sostituisce il dettaglio.
- Le operazioni semplici si eseguono dai form autorizzati del server; modifica e riprogrammazione articolate restano nel workflow della richiesta, raggiungibile dal pannello. Non duplicare condizioni, validazioni, token o permessi.
- Altri oggetti: pagina se più sezioni/storico; pannello per pochi dati e azioni; modale per conferme. Annullato/Annullata e Rifiutato/Rifiutata in rosso, senza affidarsi soltanto al colore.
- Calendario: tutte le fasi, ignorando il periodo e le schede della lista; filtri di ricerca/stato/ruolo conservati. Legenda statica; titolo evento leggibile su più righe.
