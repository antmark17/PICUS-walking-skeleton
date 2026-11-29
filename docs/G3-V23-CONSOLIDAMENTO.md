# G3 — Consolidamento frontend V23

## Obiettivo
Ridurre le risorse versionate dalla V1 alla V22 senza cambiare la resa grafica o i flussi. Il refactoring non modifica servizi, controller, form, autorizzazioni, font locali, icone Lucide o condizioni di caricamento per ruolo. Non richiede npm durante l'esecuzione di PICUS.

## Esecuzione
Dal branch `feature/g3-frontend-finalization`, con Spring Boot fermo:

```powershell
node .\tools\g3-consolidate-frontend.cjs --check
node .\tools\g3-consolidate-frontend.cjs --apply
.\mvnw.cmd clean verify
```

Eseguire `--apply` solo dopo `CHECK OK`. Il controllo verifica i sorgenti V22 e l'ordine degli asset prima di qualsiasi modifica, ignorando le differenze CRLF/LF. In caso di incompatibilità inviare l'output, senza forzare l'applicazione. Prima di scrivere lo script salva i file interessati in una cartella temporanea esterna alla repository, indicata nell'output; il manifest distingue file originali e nuovi. In caso di errore di scrittura tenta il ripristino automatico. Non effettua commit o push.

## Struttura risultante

| CSS | Responsabilità |
|---|---|
| `picus.css` | Base, token, tema e componenti |
| `picus-buttons.css` | Pulsanti condivisi |
| `picus-motion.css` | Animazioni e responsive sidebar |
| `picus-pages.css` | Layout e componenti delle schermate |
| `picus-banco.css` | Workflow Banco |
| `picus-opt.css` | Stili specifici OPT |
| `picus-login.css` | Login |

Il font Inter conserva la propria directory e posizione di caricamento. Gli script rimangono divisi per responsabilità: tema, layout, Banco, OPT, filtri richieste, offerte/statistiche, filtri rendicontazione, compilazione schede e login. Vengono accorpati solo script con identiche condizioni di caricamento. I file storici non più caricati sono rimossi, senza eliminare regole CSS attive per somiglianza. La documentazione storica V1–V22 resta invariata.

## Verifiche sulla copia ricostruita
- 14 → 7 CSS di applicazione (esclusa directory del font); 15 → 9 JS.
- 854 regole CSS Banco, 900 OPT, 800 Operatore e 181 login: sequenza di regole CSSOM identica prima/dopo (font locale non incluso nel confronto).
- Corpo dei template invariato; aggiornate soltanto le risorse nell'head di layout e login.
- Sintassi Node e riferimenti ai file rimossi controllati.
- Test browser isolati dei popup Banco/OPT desktop e mobile e della sidebar chiara/scura superati con HTML di prova.
- Aggiornati i riferimenti agli asset nei test MVC di login e generazione anteprima OPT. Maven e collaudo con Thymeleaf reale da eseguire sul PC del gruppo.

La V23 non pretende di aver eliminato tutte le sovrapposizioni di dichiarazioni: preserva deliberatamente la cascata validata durante il collaudo grafico. Non minifica e non introduce un nuovo sistema di build.
