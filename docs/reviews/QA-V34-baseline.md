# Quality Assurance – PICUS

Gruppo 12 – GECA

## Baseline V34 – 13 dicembre 2026

Commit applicativo di riferimento: 259cf8e.
Ambiente: Java 21, Spring Boot, Maven, H2.
Strumento di copertura: JaCoCo 0.8.16.

## Risultati della verifica locale

| Tipologia | Superati | Totale |
|---|---:|---:|
| Test unitari | 216 | 216 |
| Test di integrazione | 332 | 332 |
| Test end-to-end applicativi | 3 | 3 |
| Da classificare | 0 | 0 |
| Totale | 551 | 551 |

Suite: 105.
Fallimenti: 0.
Errori: 0.
Test saltati: 0.

## Code coverage

| Indicatore | Coperti/Totali | Copertura |
|---|---:|---:|
| Linee | 5473/5845 | 93,64% |
| Branch | 2353/3247 | 72,47% |
| Istruzioni | 34012/37831 | 89,91% |
| Metodi | 1379/1529 | 90,19% |
| Classi | 297/297 | 100,00% |

Perimetro: codice Java applicativo analizzato
da JaCoCo.

Soglia minima automatica di coverage:
non configurata.

## Automazione

La pipeline GitHub Actions esegue Maven,
genera i report JaCoCo, classifica le suite
e pubblica un riepilogo dei risultati.

I report sono conservati come artefatti
per 90 giorni, secondo la configurazione.

## Riproducibilita

    ./mvnw -B clean verify
    python3 scripts/qa-summary.py

Report:

- target/surefire-reports/
- target/site/jacoco/index.html
- target/qa-summary.md

## Evidenze

Pipeline di sviluppo:
https://github.com/antmark17/PICUS-walking-skeleton/actions/runs/49132125073

## Limiti della verifica

La classificazione opera per suite, tramite
classificazioni esplicite e indicatori nei sorgenti.
Le nuove suite ambigue richiedono revisione.

I test end-to-end applicativi utilizzano MockMvc
e non un browser reale.

La coverage Java non misura direttamente
la copertura funzionale o del frontend.

I risultati V34 costituiscono una baseline.
La validazione finale deve essere ripetuta
sulla V35 integrata nella repository ufficiale.
