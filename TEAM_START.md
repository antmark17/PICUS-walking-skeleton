# PICUS — Team Setup and Quick Start

This guide explains how to build, start and manually validate the integrated PICUS application (G1 + G2 + G3, iteration 2 / frontend V34). For project scope and architecture, see [README.md](README.md).

## 1. Requirements

Install JDK 21 and Git. An IDE such as IntelliJ IDEA or VS Code is optional. Maven is provided through the Maven Wrapper.

```bash
java -version
git --version
```

Verify that Java 21 is active.

On Windows, if `JAVA_HOME` is configured, check that it points to the root of your JDK 21 installation:

```powershell
$env:JAVA_HOME
Test-Path "$env:JAVA_HOME\bin\java.exe"
```

On macOS or Linux:

```bash
echo "$JAVA_HOME"
```

## 2. Clone or update the repository

For a new local copy:

```bash
git clone https://github.com/antmark17/PICUS-walking-skeleton.git
cd PICUS-walking-skeleton
```

For an existing copy, check for local changes before switching branches:

```bash
git status
git fetch origin --prune
git switch main
git pull --ff-only origin main
git branch --show-current
```

The expected branch is `main`. Do not discard local changes that you intend to keep.

If the repository was cloned with `--single-branch`, ordinary fetches may not retrieve other branches. If you need all remote branch references, use:

```bash
git config remote.origin.fetch "+refs/heads/*:refs/remotes/origin/*"
git fetch origin --prune
```

Run the remaining build and startup commands from the repository root unless explicitly stated otherwise.

## 3. Configure the demo password

Set a temporary local password for the synthetic demo accounts. Replace the sample value with your chosen password.

**Windows — PowerShell**

```powershell
$env:PICUS_DEMO_PASSWORD = "your-local-demo-password"
```

**macOS / Linux — bash or zsh**

```bash
export PICUS_DEMO_PASSWORD="your-local-demo-password"
```

Keep the same terminal session when launching the application. Do not commit credentials. A previously initialized persistent operator account may retain a password hash from an earlier run; changing the environment variable is not a guaranteed reset.

### Demo accounts

| Username | Account type | Intended use |
|---|---|---|
| `banco` | BANCO | Review requests and offers, coordinate services and review reports |
| `opt_a` | OPT | Submit and manage requests for OPT A; manage its relevant activities |
| `opt_b` | OPT | Submit and manage requests for OPT B; act as an alternative OPT provider |
| `operator_internal` | Personal operator | Internal Banco operator workflows |
| `operator_external` | Personal operator | External Banco operator workflows |

The OPT-associated external operator in the demo directory has no personal demo login.

## 4. Build and verify

**Windows — PowerShell**

```powershell
.\mvnw.cmd -B clean verify
```

**macOS / Linux**

```bash
./mvnw -B clean verify
```

If the Unix wrapper is not executable, check its permissions and, if necessary, use `chmod +x mvnw` before running it.

The build compiles the source code, executes the configured tests, generates the JAR and repackages it as an executable Spring Boot artifact.

The local V34 verification performed on 2 December 2026 before merging PR #3 reported:

```text
Tests run: 551, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
```

The artifact is:

```text
target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar
```

Use the freshly built artifact for manual testing. A successful build does not prove that the local demonstration database contains every scenario.

## 5. Choose an application profile

| Mode | Active profiles | Database | When to use |
|---|---|---|---|
| Integrated development | `integrated-demo` | `picus-dev.mv.db` (default local file) | Ordinary development and manually configured workflows |
| Showcase | `integrated-demo,showcase` | `picus-showcase-v32.mv.db` | Demonstration of offers, matching, proposals, appointments and reporting |

### Option A — Integrated development

The following command works in PowerShell, bash and zsh:

```bash
java -jar target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar --spring.profiles.active=integrated-demo
```

The base demo profile initializes the relevant synthetic identities and activates the integrated services. It does not guarantee the full Showcase scenario data.

### Option B — Showcase (recommended for demonstrations)

```bash
java -jar target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar --spring.profiles.active=integrated-demo,showcase "--spring.datasource.url=jdbc:h2:file:./picus-showcase-v32;DB_CLOSE_ON_EXIT=FALSE"
```

**Keep the quoted JDBC argument exactly as written.** `ShowcaseDataset` checks the complete URL string. Omitting `DB_CLOSE_ON_EXIT=FALSE`, using the normal `picus-dev` database or changing the relative file path in the URL causes its startup guard to reject the configuration.

The Showcase initializer seeds synthetic scenarios only when its eligibility conditions are satisfied. If requests already exist, it logs that the database is already populated and skips seeding. An existing database is not automatically reset.

### Open or stop the application

Open <http://localhost:8080/login> once startup and any initialization runners complete without an error. Keep the terminal open while using the application. Stop it with `Ctrl+C`.

## 6. Manual validation walkthrough

Use the Showcase mode for the following checks, or create equivalent test data manually in development mode. Existing database content can affect the exact requests and offers shown.

### A. Login and role-specific access

1. Sign in as `banco` and verify the BANCO interface and navigation.
2. Sign out and sign in as `opt_a`; verify the OPT interface and organization-specific requests.
3. Repeat with `opt_b` and verify that it cannot access requests belonging exclusively to OPT A.
4. Sign in with each personal operator demo account and verify access to the relevant workflows.

### B. Request submission

1. Sign in as `opt_a`.
2. Open the request creation form and select an active measure, such as psychological support (`Sostegno psicologico`).
3. Submit the request and confirm the initial status `DA_VALUTARE`.
4. Verify that the request is associated with OPT A, without manually specifying its organization identity.

The base catalog includes `Sostegno psicologico`, `Sostegno scolastico` and `Orientamento ai servizi`. The Showcase adds further synthetic measures. These are demonstration records, not an official catalog. The base catalog documentation also describes the `picus.catalog.demo-enabled=false` setting to prevent seeding missing base demo records without deleting existing ones; see [G2 catalog notes](docs/G2-STEP-02-CATALOG.md).

### C. BANCO processing and matching

1. Sign in as `banco` and open the submitted request.
2. Start processing and verify the status `IN_ELABORAZIONE`.
3. Run the provider search. For psychological support requested by OPT A, look for a compatible approved offer from OPT B or a program operator.
4. Review the provider type, geographic priority, declared availability and other ranking information displayed by the interface.
5. Select an appropriate candidate and send a proposal when the request state permits it.

A provider must have a compatible active, approved offer. A registered OPT or operator alone is not sufficient. The requesting OPT is excluded from its own candidate list, and previously excluded providers can be omitted from the current search cycle. PICUS remote is handled as a separate fallback where remote delivery is permitted.

If no candidates appear, first verify the active measure, registered municipalities, offer review status, delivery mode, venue (if needed), declared availability and search history. Do not change the ranking algorithm simply to compensate for missing demo data.

### D. Proposals and appointments

1. Sign in as the recipient of the proposal, using the corresponding OPT or personal operator account.
2. Verify that the proposal is visible and exercise the applicable response action.
3. Return to BANCO and follow the appointment coordination workflow as allowed by the request state.
4. Verify appointment scheduling, status changes and the relevant visibility for involved accounts.
5. Use an existing suitable Showcase scenario to check recorded completed activities.

The workflow enforces lifecycle preconditions and appointment availability. Not every action is valid in every state.

### E. Quarterly reports and OPT statistics

1. Open a relevant quarterly reporting scenario using the appropriate account.
2. Check completed-activity retrieval, report details, review actions and available PDF/CSV exports.
3. Verify that OPT statistics are accessible in the correct organizational context and reporting period.
4. Confirm that the relevant permissions and status-dependent actions are enforced.

### F. Final smoke-test checklist

- [ ] Login, logout and role-specific navigation work.
- [ ] OPT organization isolation is preserved.
- [ ] An OPT can submit a request for an active measure.
- [ ] BANCO can take the request into processing.
- [ ] Matching returns at least one deliberately compatible provider.
- [ ] A proposal and its subsequent actions are visible to the appropriate actors.
- [ ] An appointment scenario can be inspected and advanced where permitted.
- [ ] Reporting and OPT statistics views are accessible to the relevant actors.
- [ ] The working tree contains no unintended runtime data changes staged for commit.

This checklist is a suggested manual validation plan, not a record that every item has already been tested.

## 7. Database and local development precautions

PICUS uses H2 with Spring Data JPA. The ordinary local database is file-based and can retain data between runs. Tests use separate isolated databases.

The Showcase database is distinct from the ordinary database, but the repository currently contains a tracked `picus-showcase-v32.mv.db` snapshot. Running PICUS may modify that file even if you are only testing the interface.

Before committing, stop the application and check:

```bash
git status --short
git diff --stat
```

Do not stage runtime database changes or credentials. Prefer explicitly staging the files relevant to the task rather than using `git add .`.

If you need to preserve local demo changes, back up the database while the application is stopped. If you explicitly want to discard those changes and restore the tracked version, use:

```bash
git restore -- picus-showcase-v32.mv.db
```

This command discards unstaged local changes to the tracked snapshot; do not run it if you want to keep those changes. Do not delete the normal development database merely to enable Showcase.

### Optional: isolate Showcase runtime data

To avoid modifying the tracked snapshot, launch the built JAR from a separate empty working directory. The dedicated JDBC URL remains unchanged and is relative to that working directory. Use a new directory and configure the demo password in the same shell.

**Windows — PowerShell, from the repository root**

```powershell
$jar = (Resolve-Path 'target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar').Path
$runDir = Join-Path (Get-Location).Path "../picus-showcase-local"
New-Item -ItemType Directory -Path $runDir -Force | Out-Null
Push-Location $runDir
try {
    java -jar $jar --spring.profiles.active=integrated-demo,showcase "--spring.datasource.url=jdbc:h2:file:./picus-showcase-v32;DB_CLOSE_ON_EXIT=FALSE"
} finally {
    Pop-Location
}
```

**macOS / Linux, from the repository root**

```bash
jar="$PWD/target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar"
mkdir -p ../picus-showcase-local
(
    cd ../picus-showcase-local || exit 1
    java -jar "$jar" --spring.profiles.active=integrated-demo,showcase "--spring.datasource.url=jdbc:h2:file:./picus-showcase-v32;DB_CLOSE_ON_EXIT=FALSE"
)
```

This is an optional isolation technique based on the relative H2 database path; the repository-root launch is the configuration manually checked during V34 integration. An existing external working directory may already contain data, so use a fresh directory if you need a fresh seed.

## 8. Selected application routes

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

Use the role-specific navigation to access the remaining integrated functionality. This is not a complete endpoint reference.

## 9. Git collaboration and continuous integration

Start new work from the latest `main`:

```bash
git switch main
git pull --ff-only origin main
git switch -c feature/your-feature-name
```

After implementing and testing changes:

```bash
git status
git diff
git add path/to/changed-file
git diff --cached --stat
git commit -m "feat: describe your changes"
git push -u origin feature/your-feature-name
```

Replace the example branch and file names as appropriate. Open a pull request targeting `main`; subsequent pushes to the same branch update the existing pull request automatically.

GitHub Actions **PICUS Maven CI** runs on pushes to `main` or `integration/**` and pull requests targeting `main`. It uses Ubuntu, Temurin Java 21, Maven caching and `./mvnw -B clean verify`.

Before merging, review the actual changed files, verify the local build, check CI results and obtain any required approval. Do not bypass a failing test or modify the CI workflow simply to obtain a successful status.

## 10. Troubleshooting

| Symptom | Action |
|---|---|
| Java version or `JAVA_HOME` error | Select JDK 21 and ensure that `JAVA_HOME` points to the JDK root, if set. |
| Port 8080 already in use | Stop the existing local application or append `--server.port=8081` and open the corresponding URL. |
| Demo login fails | Check the password variable in the launch terminal and the account name. Persisted operator accounts may retain their previous password. |
| Showcase startup guard fails | Use both profiles and the exact JDBC URL, including `DB_CLOSE_ON_EXIT=FALSE`. Do not remove the guard. |
| Showcase starts but data is sparse | Check startup logs and existing requests. The initializer deliberately skips an already populated database. |
| No compatible providers | Check offers, approval, active measures, delivery modes, municipality data and exclusions; use a compatible Showcase scenario. |
| Maven build fails | Inspect the first failing test and the final Maven summary. Reports are available under `target/surefire-reports/`. |
| A remote branch is missing locally | Inspect `git remote -v` and `git config --get-all remote.origin.fetch`; a single-branch clone may have a restricted refspec. |
| Database appears modified in Git | Stop PICUS, preserve any needed local data and avoid staging the database. Restore it only if local changes can be discarded. |

To rerun an individual test class (for example, login presentation checks):

**Windows — PowerShell**

```powershell
.\mvnw.cmd "-Dtest=PicusLoginPageMvcTest" test
```

**macOS / Linux**

```bash
./mvnw -Dtest=PicusLoginPageMvcTest test
```

After resolving the problem, rerun the complete verification with `-B clean verify` before pushing.

## 11. Further documentation

- [Project overview and architecture](README.md)
- [G1 — Identity, organizations, operators and reporting](docs/G1-INTEGRATION.md)
- [G2 — Requests, matching and service coordination](docs/G2-INTEGRATION.md)
- [G3 — Frontend, MVC integration and V34 redesign](docs/G3-INTEGRATION.md)
- [G2 iteration 02 final implementation report](docs/G2-ITERATION-02-FINAL.md)
- [Historical development and frontend documentation](docs/)

The G1, G2 and G3 integration documents describe the integrated V34 baseline. Historical documents are retained for development traceability.

Keep shared application contracts coordinated across the three development groups.
Keep shared application contracts coordinated across the three groups. Historical development notes should retain their original context; current setup instructions should be maintained here.