# PICUS — Banco Alimentare Campania

[![PICUS Maven CI](https://github.com/antmark17/PICUS-walking-skeleton/actions/workflows/maven.yml/badge.svg?branch=main)](https://github.com/antmark17/PICUS-walking-skeleton/actions/workflows/maven.yml)

PICUS is a web application developed for Banco Alimentare Campania as part of a university Software Architecture and Design project. It supports the coordination of service requests submitted by OPT organizations, the identification of suitable service providers, appointment management, and activity reporting.

The repository contains the integrated work of G1, G2, and G3, including the second-iteration functionality and the V34 frontend redesign. The original repository and Maven artifact names retain the term *walking skeleton* for continuity, but the application now extends well beyond that initial baseline. It remains an academic development and demonstration system, not a production-ready deployment.

## Contents

- [Implemented functionality](#implemented-functionality)
- [Architecture and team responsibilities](#architecture-and-team-responsibilities)
- [Technology stack](#technology-stack)
- [Getting started](#getting-started)
- [Demo accounts](#demo-accounts)
- [Showcase dataset](#showcase-dataset)
- [Application workflows](#application-workflows)
- [Security and data handling](#security-and-data-handling)
- [Testing and continuous integration](#testing-and-continuous-integration)
- [Technical documentation](#technical-documentation)
- [Development workflow](#development-workflow)
- [Scope and limitations](#scope-and-limitations)

## Implemented functionality

| Area | Capabilities |
|---|---|
| Identity and organizations | Session-based authentication, role-based authorization, OPT identification, operator directory and persistent eligible operator accounts |
| Catalog and territory | Persistent measure catalog, activation management, municipality registration, adjacency and OPT territorial assignment |
| Offers | OPT and professional service offers, review and approval, delivery modes, venues, recurring availability and exceptions |
| Requests | Request submission, organization ownership, Banco processing, lifecycle management and event history |
| Matching | Candidate discovery, eligibility checks, geographic ranking, appointment workload and search-cycle exclusions, with a remote PICUS fallback where allowed |
| Proposals and appointments | Provider proposals, responses, scheduling, confirmation, cancellation and activity recording |
| Reporting | Quarterly reports, completed-activity integration, review workflow and PDF/CSV export |
| Statistics | OPT statistics by measure and reporting period; aggregated Banco summaries with CSV export |
| Communications | Messages with attachments, recipient groups, e-mail notifications with address verification (local test mailbox in `academic`) |
| Appointments and availability | Map position picker and map view, `.ics` export, personal duty calendar |
| Web interface | V34 redesign, role-specific dashboards, navigation, forms and integrated operational views |

## Architecture and team responsibilities

PICUS is a modular monolith: the three groups contribute to one Spring Boot application and share a common persistence environment. Spring MVC controllers expose the application through server-rendered Thymeleaf views. Application services implement use-case contracts; domain components implement business rules; infrastructure adapters connect modules and persistence technologies.

```mermaid
flowchart LR
    Browser[Web browser] --> Security[Spring Security]
    Security --> MVC[Spring MVC and Thymeleaf]
    MVC --> G1[Identity, organizations, operators, reporting]
    MVC --> G2[Catalog, offers, territory, requests, matching]
    G1 --- Contracts[Cross-module contracts and adapters]
    G2 --- Contracts
    G1 --> Persistence[Spring Data JPA and H2]
    G2 --> Persistence
```

This is a conceptual view of the integrated application, not an exhaustive dependency or deployment diagram. Cross-module interactions are mediated by application contracts and adapters.

### G1 — Identity, organizations and reporting

- Authentication, authorization and identification of the current actor.
- OPT identity and organization isolation.
- Operator directory and persistent personal accounts for eligible operators.
- Quarterly reporting, completed-activity integration, report review and exports.
- OPT statistics and concurrency protection for relevant updates.

### G2 — Requests and service coordination

- Persistent measure catalog, service requests and lifecycle rules.
- Provider offers, territorial information, matching and candidate ranking.
- Proposal management, appointment coordination, activity recording and operational history.
- Application contracts used by the web and reporting integrations.

### G3 — Web interface and integration

- Server-rendered Thymeleaf pages, Spring MVC web integration, forms and navigation.
- BANCO, OPT and personal-operator interfaces for the relevant use cases.
- Integrated request, offer, appointment, reporting and statistics views.
- V34 visual redesign and associated MVC presentation checks.

### Repository layout

```text
src/main/java/it/picus/        Application modules and integration
src/main/resources/            Configuration, templates and static resources
src/test/java/it/picus/         Automated tests
.github/workflows/maven.yml    GitHub Actions CI
.mvn/                          Maven Wrapper configuration
docs/                          Integration notes and development history
README.md                      Project overview
TEAM_START.md                  Practical setup and demonstration guide
pom.xml                        Maven build definition
```

## Technology stack

| Component | Technology |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 3.5.16 |
| Web | Spring MVC, Thymeleaf, HTML, CSS, JavaScript |
| Security | Spring Security |
| Persistence | Spring Data JPA, Hibernate, H2 |
| Validation | Spring Boot Validation |
| PDF generation | Apache PDFBox 3.0.8 |
| Build | Maven Wrapper, Spring Boot Maven Plugin |
| Testing | JUnit 5, Spring Boot Test, MockMvc, Spring Security Test |
| Version control and CI | Git, GitHub, GitHub Actions |

## Getting started

### Avvio dell'ambiente accademico completo (consigliato)

Un solo comando, in PowerShell, dalla cartella del progetto:

```powershell
$env:PICUS_DEMO_PASSWORD = '<almeno 12 caratteri>'
.\tools\start-picus.ps1            # http://localhost:8136/login
```

Il primo avvio crea sul database `.local-data/academic/` le 344 OPT ufficiali, il territorio ISTAT (550 comuni, 1508 adiacenze), le posizioni già calcolate, il catalogo, le offerte, gli account e gli scenari simulati. Gli avvii successivi riusano i dati. `-Reset` mette da parte il database (non lo cancella) e lo ricrea. Utenti: `banco`, `opt_demo_01`, `operator_internal`, `operator_external`.

Offerte, richieste, appuntamenti e comunicazioni di questo ambiente sono **simulati**. Non servono chiavi API. L'archivio ANNCSU è facoltativo (senza, la verifica degli indirizzi risulta non disponibile); le tessere cartografiche Esri richiedono la rete.

Opzioni utili:

- `-DataDirectory ./.local-data/video` lavora su un secondo ambiente, senza toccare quello abituale.
- **Posta di prova** (menu del Banco): mostra le email generate, verifica indirizzo compresa. Nessun messaggio esce dal computer; i file `.eml` sono nella cartella `mail` dei dati.
- Invio reale (fuori da `academic`): `PICUS_MAIL_MODE=smtp`, variabili `SPRING_MAIL_*`, `picus.mail.base-url` e `picus.mail.from`. **Non è stato collaudato con un server vero.**
- Indirizzi: con l'archivio ANNCSU (`tools/anncsu-import.ps1`) la ricerca suggerisce vie e civici; senza, suggerisce le sedi registrate. In entrambi i casi si può scrivere l'indirizzo e indicare il punto sulla mappa.

Scenari passo per passo: [docs/DEMO-SCENARIOS.md](docs/DEMO-SCENARIOS.md). Stato dei requisiti: [docs/REQUIREMENTS-TRACEABILITY-MATRIX.md](docs/REQUIREMENTS-TRACEABILITY-MATRIX.md). Resoconto della versione: [docs/V36.9-FINAL-COMPLETION.md](docs/V36.9-FINAL-COMPLETION.md).

Le sezioni seguenti descrivono gli altri profili.

Install JDK 21 and Git. Maven is provided by the repository's wrapper; a separate Maven installation is not required. Run the following commands from the repository root.

```bash
git clone https://github.com/antmark17/PICUS-walking-skeleton.git
cd PICUS-walking-skeleton
java -version
```

### 1. Configure a local demo password

Choose a temporary password for the synthetic demo accounts. Replace the example value with your chosen password and keep it out of version control.

**Windows (PowerShell)**

```powershell
$env:PICUS_DEMO_PASSWORD = "your-local-demo-password"
```

**macOS / Linux**

```bash
export PICUS_DEMO_PASSWORD="your-local-demo-password"
```

### 2. Build and verify

**Windows (PowerShell)**

```powershell
.\mvnw.cmd -B clean verify
```

**macOS / Linux**

```bash
./mvnw -B clean verify
```

The executable artifact is generated at `target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar`.

### 3. Start the integrated application

For ordinary local development, run the following command in the same terminal session in which the password was configured:

```bash
java -jar target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar --spring.profiles.active=integrated-demo
```

For a populated demonstration of the integrated workflows, use the Showcase launch command instead (valid in PowerShell, bash and zsh):

```bash
java -jar target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar --spring.profiles.active=integrated-demo,showcase "--spring.datasource.url=jdbc:h2:file:./picus-showcase-v32;DB_CLOSE_ON_EXIT=FALSE"
```

Open <http://localhost:8080/login>. Stop the application with `Ctrl+C`.

The Showcase JDBC URL must match the value above exactly, including `DB_CLOSE_ON_EXIT=FALSE`. See [TEAM_START.md](TEAM_START.md) for a detailed walkthrough, database precautions and troubleshooting.

## Demo accounts

| Username | Account type | Context |
|---|---|---|
| `banco` | BANCO | Banco Alimentare operations |
| `opt_a` | OPT | OPT A |
| `opt_b` | OPT | OPT B |
| `operator_internal` | Personal operator | Internal Banco operator |
| `operator_external` | Personal operator | External Banco operator |

The demo password is configured through `PICUS_DEMO_PASSWORD`. Previously initialized persistent operator accounts may retain their stored password hashes; changing the environment variable is not necessarily a password reset for those accounts.

A third synthetic operator, associated with OPT A, exists in the directory but does not receive a personal demo account. These identities are intended only for local development and demonstration.

## Showcase dataset

`ShowcaseDataset` is an optional synthetic data initializer activated only when **both** `integrated-demo` and `showcase` are active. It uses application use cases rather than bypassing the domain workflow.

On an eligible empty demonstration database, it creates scenarios covering:

| Data | Intended seeded content |
|---|---|
| OPT offers | 8 (6 approved, 1 pending, 1 rejected) |
| Personal operator offers | 6 |
| Remote PICUS offers | 3 |
| Catalog and territory | Additional synthetic measures, municipalities and adjacency relationships |
| Requests and proposals | New, processing, proposed, declined, cancelled and rejected scenarios |
| Appointments | Pending, published, confirmed, cancelled and performed scenarios |
| Reporting and statistics | Quarterly reporting and measure-level statistics scenarios |

The basic integrated profile does not guarantee a populated set of compatible offers. Having registered OPTs and operators alone is insufficient for matching.

The initializer accepts only its dedicated file-based JDBC URL or its designated in-memory test URL. If requests already exist in the database, it skips seeding rather than overwriting them. Consequently, the actual data in a persistent Showcase database may differ from the initial seed.

## Application workflows

### Request processing and matching

1. An OPT user selects an active catalog measure and submits a request. The server derives the requesting organization from the authenticated identity.
2. A BANCO user opens the request and starts processing it (`DA_VALUTARE` to `IN_ELABORAZIONE`).
3. BANCO searches for compatible OPT offers, program-operator offers and, where permitted, PICUS remote offers.
4. The matching policy filters offers and ranks eligible candidates. BANCO selects an appropriate provider and sends a proposal.
5. The proposal and appointment workflows allow the relevant actors to coordinate the service and record the outcome.

Matching requires a compatible active and approved offer, declared availability, a valid delivery mode and, for in-person services, a venue. The requesting OPT itself and providers excluded in the current search cycle are not candidates. For non-remote providers, a registered municipality is required. Territorial providers are candidates only when they are in the requesting OPT's municipality or in a directly adjacent one. Order: program operators in the same municipality, provider OPTs in the same municipality, adjacent program operators, adjacent provider OPTs; within a band, fewer assigned appointments first, then a stable tie-break. The PICUS remote centre is offered only when no territorial alternative is available. Specific appointment availability is checked separately during scheduling.

### Reporting and statistics

Completed provider activities can be retrieved through the integrated reporting contracts. The application supports quarterly report preparation, review and export, as well as measure-level OPT statistics. Available operations depend on the authenticated account and the current workflow state.

### Selected HTTP entry points

| Method | Route | Access |
|---|---|---|
| GET | `/login` | Public |
| POST | `/login` | Spring Security authentication |
| POST | `/logout` | Authenticated |
| GET | `/opt/requests` | OPT |
| GET | `/opt/requests/new` | OPT |
| POST | `/opt/requests` | OPT |
| GET | `/opt/requests/{id}` | OPT, own organization |
| GET | `/banco/requests` | BANCO |
| GET | `/banco/requests/{id}` | BANCO |
| POST | `/banco/requests/{id}/start` | BANCO |

This table lists the core request entry points, not every route available in the integrated application.

## Security and data handling

- Authentication and authorization are enforced on the server through Spring Security.
- CSRF protection remains enabled for state-changing browser forms.
- OPT request ownership is derived from the authenticated principal, not a browser-submitted organization identifier.
- Personal operator accounts use password hashing and are subject to their own access rules.
- H2 is used for local development; automated tests use isolated test databases.
- Ordinary local runtime data is stored in `picus-dev.mv.db`. Showcase uses `picus-showcase-v32.mv.db`.
- The current repository includes a tracked Showcase database snapshot. Running the application can modify that binary locally. Do not include runtime database changes in unrelated commits; see the database precautions in [TEAM_START.md](TEAM_START.md).
- Do not commit credentials, real beneficiary information or other sensitive operational data.

## Testing and continuous integration

V36.9 was verified locally on 16 December 2026 with `mvnw verify`:

```text
Tests run: 935, Failures: 0, Errors: 0, Skipped: 1
BUILD SUCCESS
```

The skipped test is a live Geoapify smoke test that needs an external key. The count is a recorded baseline, not a substitute for running the current suite.

The automated suite includes domain, application, persistence, security, MVC and end-to-end checks. Relevant areas include matching, provider offers, proposals, appointments, reporting, identity and organization isolation.

GitHub Actions runs the workflow **PICUS Maven CI** from [`.github/workflows/maven.yml`](.github/workflows/maven.yml):

- Pushes to `main` and `integration/**`.
- Pull requests targeting `main`.
- Ubuntu runner (`ubuntu-latest`), Temurin Java 21 and Maven dependency caching.
- Verification command: `./mvnw -B clean verify`.

A failing test or build returns a non-zero exit status and fails the CI job. Pull requests should be reviewed and all required checks should pass before merging. See the [Actions page](https://github.com/antmark17/PICUS-walking-skeleton/actions) for the latest CI results.

## Technical documentation

| Document | Purpose |
|---|---|
| [TEAM_START.md](TEAM_START.md) | Setup, launch commands, demo accounts and manual validation |
| [G1 integration notes](docs/G1-INTEGRATION.md) | Identity, organizations, operators, quarterly reporting and OPT statistics |
| [G2 integration notes](docs/G2-INTEGRATION.md) | Requests, provider offers, matching, proposals and appointments |
| [G3 integration notes](docs/G3-INTEGRATION.md) | MVC architecture, frontend integration, UI evolution and V34 redesign |
| [G2 iteration 02 final report](docs/G2-ITERATION-02-FINAL.md) | Second-iteration implementation history and integrated verification |
| [G2 baseline audit](docs/G2-STEP-01-AUDIT.md) | Historical baseline audit and original development plan |
| [G2 catalog notes](docs/G2-STEP-02-CATALOG.md) | Catalog implementation record |
| [docs/](docs/) | Additional historical development, architecture and frontend documentation |

The G1, G2 and G3 integration documents describe the integrated V34 baseline.

Individual step documents may describe earlier implementation snapshots. They are preserved for historical traceability and should not be interpreted as the current implementation status.

Use the current source code, build configuration and updated integration documentation as the primary technical references.

## Development workflow

Start new work from an updated `main`, use a dedicated branch and review changes before committing. Stage only the intended files, run the appropriate tests and open a pull request targeting `main`. Coordinate changes to shared application contracts across the responsible groups.

See [TEAM_START.md](TEAM_START.md) for the Git commands and database precautions.

## Scope and limitations

PICUS is an academic integrated implementation with synthetic demonstration data. Production deployment, real organization and beneficiary data, production identity provisioning, official catalog validation, operational security, database migration and backup policies, real e-mail delivery, load testing, user testing and import of `.ics` files into third-party calendars are not established by this README as production-ready. The demo catalog and synthetic municipalities must not be interpreted as official operational data.

---

**Project:** PICUS — Banco Alimentare Campania\
**Development baseline:** Integrated G1 + G2 + G3, V36.9\
**Repository:** <https://github.com/antmark17/PICUS-walking-skeleton>
## Academic demo V36.9.1

See [video scenarios](docs/DEMO-SCENARIOS.md) and [verification notes](docs/V36.9.1-FINAL-POLISH.md). The academic profile shows seven initial measures and subsequent Banco additions. The standard twelve-entry seed and historical lookups remain available. Use a new data directory for a fresh recording.

## Avvio rapido - Consegna accademica

Prerequisiti:
- Java 21 JDK.
- Windows PowerShell.
- Connessione Internet per il primo build Maven e le mappe.

Dalla directory principale del progetto eseguire:

    .\tools\start-picus.ps1

Scegliere una password dimostrativa di almeno 12 caratteri,
da conservare per gli avvii successivi.

Aprire http://localhost:8136/login

Account disponibili:
- banco
- opt_demo_01
- opt_demo_02
- opt_demo_04
- opt_demo_12
- operator_internal
- operator_external

Lo script prepara automaticamente:
- Archivio geografico ANNCSU.
- Database applicativo H2 persistente.
- Anagrafiche OPT e coordinate preelaborate.
- Territorio e confini comunali.
- Account, offerte e scenari dimostrativi.

Non sono necessari database esterni o chiavi API.
Geoapify ed SMTP reale non sono attivi nella demo accademica.

Gli avvii successivi conservano i dati esistenti.
Per gli scenari dimostrativi consultare docs/DEMO-SCENARIOS.md.

Il test live Geoapify e' stato rimosso dalla suite ordinaria.
Restano i test automatici della geolocalizzazione con risposte simulate.
