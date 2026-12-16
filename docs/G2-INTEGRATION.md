# PICUS — G2 Integration Contracts

## Requests, Service Providers, Matching and Appointments

**Original integration plan:** 28 November 2026\
**Updated baseline:** Integrated V34 — 2 December 2026\
**Main integration commit:** `a805edc`

---

## 1. Overview

Group 2 is responsible for the service coordination domain of PICUS.

Its responsibilities include:

- Measure catalog management.
- Territorial information.
- OPT service offers.
- Professional service offers.
- Provider availability.
- Request creation and lifecycle management.
- Provider matching and ranking.
- Proposal and assignment management.
- Appointment scheduling and lifecycle.
- Completed activity retrieval.
- Integration contracts for reporting and web presentation.

The original integration plan was created while parts of G1 were still under development.

The current document describes the resulting integrated architecture and retains the architectural constraints established during that phase.

---

## 2. Module Boundaries and Responsibilities

PICUS is a modular monolith.

Each module owns its domain logic and persistence implementation and exposes public contracts to the remaining application.

| Responsibility | Owner | Integration mechanism |
|---|---|---|
| Identity and authenticated actor | G1 | Public identity API |
| Organizations | G1 | Organization lookup |
| Operators and personal accounts | G1 | Operator directory and authenticated identity |
| Catalog and territory | G2 | Public DTOs and application contracts |
| OPT and professional offers | G2 | Provider application contracts |
| Matching and proposals | G2 | Matching and proposal use cases |
| Appointments and request lifecycle | G2 | Appointment and lifecycle use cases |
| Reporting and statistics | G1 | Read-only integration adapters towards G2 |
| Web interfaces | G3 | MVC controllers, forms and Thymeleaf views |
| Security configuration | G1, coordinated with G3 | Role-based HTTP and service authorization |

### Architectural constraints

- Do not duplicate identity classes across modules.
- Do not create parallel operator or organization registries.
- Do not access another module's JPA entities or repositories directly.
- Do not use browser-submitted identity values as authorization evidence.
- Do not bypass missing dependencies using fabricated production data.
- Do not introduce circular dependencies between Requests and Reporting.
- Keep integration adapters at the appropriate module boundary.

The original development strategy used isolated test substitutes where external contracts were not yet available.

The integrated application uses the actual application contracts.

---

## 3. Module Structure

```text
it.picus
├── catalog
├── territory
├── providers
├── matching
├── requests
└── integration
```

The modules follow the application's layered organization.

```text
api
application
domain
infrastructure
```

Web-specific controllers and presentation models connect these application contracts to the frontend.

### Dependency overview

```mermaid
flowchart TD
    Web[G3 MVC and Thymeleaf]
    Identity[G1 Identity and Operator Directory]
    Catalog[G2 Catalog]
    Territory[G2 Territory]
    Providers[G2 Provider Offers]
    Matching[G2 Matching]
    Requests[G2 Requests and Proposals]
    Appointments[G2 Appointments]
    Reporting[G1 Reporting and Statistics]
    Integration[Integration Adapters]

    Web --> Identity
    Web --> Requests
    Web --> Providers
    Web --> Appointments
    Requests --> Catalog
    Matching --> Catalog
    Matching --> Territory
    Matching --> Providers
    Providers --> Identity
    Requests --> Identity
    Appointments --> Providers
    Reporting --> Integration
    Integration --> Catalog
    Integration --> Territory
    Integration --> Providers
    Integration --> Appointments
```

This diagram represents conceptual application interactions rather than an exhaustive Java package dependency graph.

---

## 4. Shared G1 Contracts

The identity, organization and operator contracts are provided by G1.

### Current actor

```java
public interface CurrentActorProvider {

    AuthenticatedActor currentActor();
}
```

The authenticated actor contains:

- `username`
- `role`
- `organizationId`
- `operatorId`

G2 uses this identity for request ownership, provider authorization and proposal-recipient resolution.

### Organization lookup

```java
public interface OrganizationLookup {

    boolean existsById(UUID id);

    default Optional<OrganizationSummary> lookup(UUID id) {
        return Optional.empty();
    }
}
```

The organization summary provides identity information.

Territorial information is managed separately by G2.

Municipalities must not be inferred from organization names or UUIDs.

### Operator directory

```java
public interface OperatorDirectory {

    Optional<OperatorSummary> findById(UUID id);

    List<OperatorSummary> listActive();
}
```

The directory provides information about:

- Operator identity.
- Operator type.
- Active status.
- Organization association.
- Personal account eligibility.
- Relevant directory details.

Supported operator types include:

- `INTERNO_BANCO`
- `ESTERNO_BANCO`
- `ESTERNO_OPT`

External OPT operators remain associated with their organization.

They must not be treated as independent personal-account recipients.

---

## 5. Measure Catalog

The catalog is implemented in:

```text
it.picus.catalog
```

It is shared by requests, offers, matching and reporting.

The catalog remains independent of the Requests domain.

### Main capabilities

- Persistent measure identifiers.
- Measure descriptions.
- Activation and deactivation.
- Remote-delivery compatibility.
- Historical measure lookup.
- BANCO catalog management.
- Validation of measures during request submission.

New requests must reference an active catalog measure.

Historical requests retain their original description and remain readable.

The original request API was extended with:

```java
submitRequestForMeasure(UUID measureId)
```

The textual submission entry point must also validate the active measure rather than introducing an independent catalog source.

### Base demonstration catalog

- `Sostegno psicologico`
- `Sostegno scolastico`
- `Orientamento ai servizi`

The Showcase configuration extends this catalog with additional synthetic measures.

The demonstration catalog is not an official production catalog.

For the original catalog implementation and compatibility checks, see [G2-STEP-02-CATALOG.md](G2-STEP-02-CATALOG.md).

---

## 6. Territory and Geographic Information

G2 manages the territorial information required for matching and service coordination.

### Responsibilities

- Register municipalities.
- Associate OPT organizations with municipalities.
- Maintain direct adjacency relationships.
- Provide municipality lookup.
- Support geographic classification of providers.

Matching uses explicit territory information.

Direct adjacency must not be confused with transitive geographic proximity.

### Geographic areas

| Area | Meaning |
|---|---|
| `SAME_MUNICIPALITY` | Provider and requesting OPT share the same municipality |
| `ADJACENT_MUNICIPALITY` | Provider is located in a directly adjacent municipality |
| `OTHER_MUNICIPALITY` | Provider is located outside the local area |
| `REMOTE` | PICUS remote delivery |

Geographic distance determines ranking priority.

Providers outside the local area are not automatically excluded solely because they belong to another municipality.

The Showcase uses synthetic municipality records and adjacency relationships.

These records do not represent official geographic data.

---

## 7. Provider Offers

The integrated provider model supports three provider kinds.

| Provider kind | Description |
|---|---|
| `OPT` | Organization-based service provider |
| `PROGRAM_OPERATOR` | Eligible personal program operator |
| `PICUS_REMOTE` | Banco-managed remote service channel |

### Provider identity

Providers are identified through a typed key containing:

- `ProviderKind`
- Provider UUID

This prevents collisions between organization-based, personal and remote service offers.

### OPT offers

OPT offers remain associated with their owning organization.

The proposal recipient is the OPT organization, including when its activities involve external resources associated with that organization.

### Professional offers

Professional offers are managed through the separate `ProfessionalOffer` aggregate.

The implementation supports:

- Personal offer submission.
- Offer updates.
- BANCO approval, rejection and suspension.
- Mandatory reapproval following relevant modifications.
- Weekly availability.
- Availability exceptions.
- Delivery modes.
- Venue information.
- Version-controlled updates.
- Append-only offer history.

### Remote PICUS offers

The remote channel is configured and administered by BANCO.

It uses a real eligible operator as its proposal recipient.

Remote PICUS offers:

- Require a measure that permits remote delivery.
- Use the `REMOTE` delivery mode.
- Do not require a physical delivery municipality.
- Share the responsible operator's calendar with personal program offers.

An operator may have separate personal and remote offers for the same measure.

This does not permit simultaneous appointments for the same professional.

---

## 8. Matching and Ranking

The public matching entry point is:

```java
findCandidates(UUID requestId)
```

It is implemented by `MatchingService` and is restricted to BANCO.

### Candidate sources

```text
OptOfferCandidateSource
ProgramOperatorCandidateSource
PicusRemoteCandidateSource
```

Each source retrieves eligible offers from its corresponding application lookup.

### Matching preconditions

The request must:

- Exist and be accessible to BANCO.
- Be in the `IN_ELABORAZIONE` state.
- Reference an active catalog measure.
- Have a requesting OPT associated with a registered municipality.

Historical requests without a measure identifier require explicit reconciliation before matching.

### Candidate eligibility

A candidate must satisfy the applicable rules:

- Compatible measure identifier.
- Active and approved offer.
- Valid provider identity.
- Valid proposal recipient.
- Declared delivery mode.
- Declared availability.
- Venue information for in-person services.
- Registered municipality for non-remote providers.
- Remote compatibility where applicable.
- No exclusion from the current search cycle.

The requesting OPT itself cannot be selected as its own provider.

An organization or operator existing in the directory is not sufficient to become an eligible candidate.

### Ranking priorities

The matching policy uses five priority tiers.

> **Superata dalla V36.8 (requisito del committente).** Sono ammessi solo erogatori dello stesso comune della OPT richiedente o di un comune direttamente confinante; ordine: operatori stesso comune, OPT stesso comune, operatori confinanti, OPT confinanti, Centro PICUS da remoto (solo se non resta alcuna alternativa territoriale), poi rifiuto del Banco. Le fasce `OTHER_*` e l’area `OTHER_MUNICIPALITY` non vengono più prodotte. Vedi `docs/V36.8-FINAL-PRODUCT-REVIEW.md`.

| Priority | Provider |
|---:|---|
| 1 | Local OPT |
| 2 | Local program operator |
| 3 | Other OPT |
| 4 | Other program operator |
| 5 | PICUS remote |

Within the applicable tiers, candidates are ordered using geographic classification and available appointment workload information.

Workload comparison is applied only when the necessary workload data is available for all eligible candidates.

When workload information is incomplete, the result explicitly indicates that limitation rather than assuming a zero workload.

Stable identifiers provide deterministic ordering where further tie-breaking is required.

### Remote fallback

PICUS remote candidates are returned separately from geographically classified providers.

The remote fallback is considered only when the requested measure allows remote delivery.

### Matching and appointment availability

Matching verifies the existence of declared availability.

It does not reserve a specific time slot.

Actual appointment availability and calendar conflicts are evaluated during scheduling.

```mermaid
flowchart TD
    Request[Request in processing]
    Preconditions{Valid matching preconditions?}
    Sources[Retrieve provider offers]
    Eligibility[Apply eligibility filters]
    Exclusions[Apply search-cycle exclusions]
    Ranking[Rank eligible candidates]
    Territorial[Territorial candidates]
    Remote[Remote fallback]
    Unavailable[Reject invalid search]

    Request --> Preconditions
    Preconditions -->|Yes| Sources
    Preconditions -->|No| Unavailable
    Sources --> Eligibility
    Eligibility --> Exclusions
    Exclusions --> Ranking
    Ranking --> Territorial
    Ranking --> Remote
```

---

## 9. Proposals and Assignments

Proposal management supports all three provider kinds.

The selected provider is represented by its typed identity rather than an OPT-only identifier.

### Proposal recipients

| Provider kind | Recipient type |
|---|---|
| `OPT` | `OPT_ORGANIZATION` |
| `PROGRAM_OPERATOR` | `PROGRAM_OPERATOR` |
| `PICUS_REMOTE` | `PROGRAM_OPERATOR` |

PICUS remote proposals are addressed to the responsible operator.

### Validation

The selected provider is revalidated on the server.

Relevant checks include:

- Current candidate eligibility.
- Offer version.
- Measure compatibility.
- Provider kind and identity.
- Effective proposal recipient.
- Active and approved offer state.
- Search-cycle exclusions.
- Ranking position or explicit operational justification.

The proposal workflow prevents conflicting active assignments for the same request.

### Integration contract

```text
ProviderSelectionLookup
```

This contract allows the application to resolve and lock the expected provider offer without depending exclusively on OPT offers.

Proposal recipients are resolved from the authenticated actor and the appropriate organization or operator contract.

---

## 10. Appointments and Calendar Management

Appointment coordination uses a common model for OPT, program-operator and PICUS remote providers.

### Appointment requirements

- Accepted provider assignment.
- Valid provider offer and offer version.
- Compatible delivery mode.
- Declared availability.
- Availability exceptions.
- Calendar consistency.
- Applicable municipality and venue information.
- Remote link where required.
- Authorized recipient and actor.

### Shared professional calendar

A personal operator and the corresponding PICUS remote channel share the same professional calendar.

The different provider kinds must not allow overlapping appointments for the same operator.

The workload calculation also avoids double counting across those professional offer types.

### Appointment progression

The principal coordination flow is:

```mermaid
flowchart LR
    Accepted[Accepted assignment]
    Scheduled[Pending confirmation]
    Confirmed[Confirmed]
    Published[Published]
    Performed[Performed]

    Accepted --> Scheduled
    Scheduled --> Confirmed
    Confirmed --> Published
    Published --> Performed
```

This diagram represents the normal progression only.

Cancellation, replacement and change-request workflows are handled separately according to their respective state and authorization rules.

---

## 11. Request and Appointment Lifecycle

The application coordinates requests, proposals, appointments and operational events.

### Domain state identifiers

| Aggregate | States |
|---|---|
| Request | `DA_VALUTARE`, `IN_ELABORAZIONE`, `COMPLETATA`, `ANNULLATA`, `RIFIUTATA` |
| Proposal or assignment | `PENDING`, `ACCEPTED`, `DECLINED`, `WITHDRAWN`, `CLOSED` |
| Appointment | `PENDING_CONFIRMATION`, `CONFIRMED`, `PUBLISHED`, `PERFORMED`, `CANCELLED`, `SUPERSEDED` |
| Change request | `OPEN`, `RESOLVED`, `DISMISSED` |

These identifiers reflect the lifecycle model documented during iteration 02. The current domain enums and application services remain authoritative for exact allowed transitions.

### Request lifecycle overview

```mermaid
stateDiagram-v2
    [*] --> DA_VALUTARE
    DA_VALUTARE --> IN_ELABORAZIONE: Banco starts processing
    IN_ELABORAZIONE --> COMPLETATA: Verified completion
    IN_ELABORAZIONE --> ANNULLATA: Cancellation
    IN_ELABORAZIONE --> RIFIUTATA: Rejection
```

The diagram is intentionally simplified and does not enumerate every permitted cancellation, rejection or change-request condition.

### Lifecycle rules

- Intermediate appointment and proposal states are not arbitrary request states.
- Accepting a proposal maintains the active assignment until closure or revocation.
- Declining a proposal does not automatically complete the request.
- Cancelling an individual appointment does not necessarily terminate the request.
- Provider replacement and search reopening are coordinated through lifecycle operations.
- Verified service completion is coordinated with the associated appointment and assignment.
- Invalid operations must not leave partially updated aggregates.

The coordinated lifecycle uses transactions and operational event history to preserve consistency.

---

## 12. Integration with G1 Reporting

The integrated application connects G2 operational data to G1 reporting through read-only adapters.

```text
it.picus.integration.ReportingIntegrationConfiguration
```

### Measure lookup

```java
public interface MeasureLookup {

    Optional<MeasureSummaryDto> findById(UUID measureId);
}
```

The reporting adapter provides catalog identity, description and activation information while preserving historical references.

### Completed activities

```java
public interface CompletedActivityLookup {

    List<CompletedActivityDto> listForOperator(
        UUID operatorId,
        LocalDate from,
        LocalDate to
    );
}
```

The adapter retrieves performed activities belonging to the requested operator.

The reporting contract uses an inclusive reporting-period end date. The adapter converts it to the exclusive upper boundary used by the source query.

Activity information must not contain individually identifiable beneficiary data.

Authorization failures must not be suppressed by integration adapters.

### Completed activity details

The activity transfer includes:

- Appointment ID.
- Request ID.
- Measure ID.
- Measure description.
- Activity date.
- Start time.
- Optional end time.
- Activity mode.
- Optional municipality.
- Optional requesting OPT ID.

An absent end time must not be replaced by an invented appointment duration.

G1 owns the rules governing report preparation, import completion and submission validation.

### OPT measure eligibility

```java
public interface OptMeasureEligibilityLookup {

    boolean isReportable(
        UUID organizationId,
        UUID measureId,
        int year,
        int quarter
    );
}
```

Eligibility is reconstructed using historical offer approval information.

An offer's current state is not sufficient to determine whether the measure was reportable during a previous quarter.

### Municipality integration

G2 provides territory information used by the reporting-side municipality lookup.

Canonical municipality information must be used.

Ambiguous matches must not be silently accepted.

### Integration constraints

- G2 provides operational information without modifying reporting aggregates.
- G1 retains responsibility for voluntary import and deduplication.
- Reporting adapters must preserve historical information.
- Reporting operations remain subject to the appropriate identity and authorization rules.
- Only the intended implementation of each reporting port should be active.

The `integrated-demo` configuration uses real application adapters rather than isolated reporting stubs.

---

## 13. Integration with G3

G3 connects the G2 application services to the web interface through public contracts.

| Application area | Web responsibilities |
|---|---|
| Catalog | Active measure selection and BANCO management |
| OPT offers | Organization-owned offers and availability |
| Professional offers | Personal and remote offer management |
| Matching | Candidate display, ranking information and provider selection |
| Proposals | Sending, consultation and recipient responses |
| Appointments | Scheduling, confirmation, publication and permitted modifications |
| Requests | Submission, details, processing, lifecycle actions and history |

### Web integration rules

- Controllers invoke public use cases.
- DTOs are used instead of persistence entities.
- CSRF protection is maintained.
- Ownership is determined by the authenticated actor.
- Expected versions are submitted where required.
- Validation, authorization and conflict feedback are handled explicitly.
- Server-side application services remain authoritative.

Disabling an action in the frontend does not replace backend authorization.

The V34 frontend is part of the integrated baseline.

The exact available actions depend on the role and current workflow state.

---

## 14. Persistence and Historical Compatibility

The original request model stored a textual measure description.

The catalog increment introduced a nullable `measure_id` while retaining the historical description.

### Compatibility principles

- Preserve historical request identifiers and ownership.
- Preserve existing request descriptions.
- Require an active measure for new submissions.
- Reconcile historical records only when the mapping is unambiguous.
- Do not delete existing records merely to force schema compatibility.
- Keep database evolution separate from domain state transitions.

The original additive catalog migration was tested with an existing file-based H2 database.

A complete automated reconciliation of all historical requests was not established by that original migration work.

Hibernate `ddl-auto=update` is useful for local development but is not a complete production database migration strategy.

### Concurrency and consistency

The integrated application uses:

- Transactional service operations.
- Provider and request consistency checks.
- Expected-version validation.
- Optimistic locking.
- Appropriate calendar locking.
- Database uniqueness constraints.
- Operational event history.

Concurrency guarantees must be established through service and persistence tests, not only through UI restrictions.

---

## 15. Showcase Demonstration

The Showcase dataset demonstrates the integration of identity, catalog, offers, matching, proposals, appointments and reporting.

It is activated only when both of the following Spring profiles are enabled:

```text
integrated-demo
showcase
```

Configure a temporary local demo password before startup.

### Windows PowerShell

```powershell
$env:PICUS_DEMO_PASSWORD = "your-local-demo-password"
.\mvnw.cmd -B clean verify
```

### macOS / Linux

```bash
export PICUS_DEMO_PASSWORD="your-local-demo-password"
./mvnw -B clean verify
```

Start the application:

```bash
java -jar target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar --spring.profiles.active=integrated-demo,showcase "--spring.datasource.url=jdbc:h2:file:./picus-showcase-v32;DB_CLOSE_ON_EXIT=FALSE"
```

The database URL must exactly match the dedicated Showcase configuration.

### Intended initial dataset

| Category | Seeded scenarios |
|---|---|
| OPT offers | 8 |
| Personal operator offers | 6 |
| PICUS remote offers | 3 |
| Catalog | Base and additional synthetic measures |
| Territory | Synthetic municipalities and adjacency relationships |
| Requests | Multiple lifecycle states |
| Proposals | Pending, accepted and declined scenarios |
| Appointments | Different coordination and completion states |
| Reporting | Completed activity and quarterly reporting scenarios |

The dataset includes different offer approval states.

Only compatible active and approved offers can participate in matching.

If requests already exist in the selected database, the initializer skips population rather than overwriting them.

See [TEAM_START.md](../TEAM_START.md) for additional startup instructions and database precautions.

---

## 16. Verification and Continuous Integration

The integrated V34 branch was verified locally before merging PR #3 on 2 December 2026.

```text
Tests run: 551
Failures: 0
Errors: 0
Skipped: 0

BUILD SUCCESS
```

The Spring Boot JAR was generated successfully.

Relevant G2 verification areas include:

- Catalog persistence and historical compatibility.
- Request ownership and authorization.
- Provider offer validation.
- Professional and remote offer management.
- Matching eligibility and ranking.
- Proposal consistency and recipient resolution.
- Appointment coordination and calendar locking.
- Request lifecycle and operational history.
- Reporting adapter integration.
- MVC and end-to-end workflows.

The test count represents the integrated application, not an isolated G2 test suite.

### Verification commands

Windows:

```powershell
.\mvnw.cmd -B clean verify
```

macOS / Linux:

```bash
./mvnw -B clean verify
```

GitHub Actions executes the equivalent Unix command:

```bash
./mvnw -B clean verify
```

The workflow runs on pushes to `main` and `integration/**`, and on pull requests targeting `main`.

---

## 17. Development History

Relevant development branches include:

```text
feature/requests-core
feature/g2-requests-iteration-2
integration/g3-g1-g2
integration/iteration-2-final
feature/frontend-v34-redesign
```

The original G2 integration plan relied on incrementally available G1 contracts.

The subsequent G2 implementation introduced the complete professional provider model, shared calendar coordination and real reporting integration.

The historical completion report is available in:

[G2-ITERATION-02-FINAL.md](G2-ITERATION-02-FINAL.md)

The integrated V34 milestone was merged into `main` through PR #3 at commit `a805edc`.

Historical implementation branches remain useful for traceability.

Current development should use the updated `main` baseline.

---

## 18. Remaining Validation and Production Preparation

The integrated application provides the academic implementation of the G2 service coordination workflow.

The following areas require stakeholder confirmation or additional operational validation:

- Official measure catalog and remote-delivery policies.
- Official municipality and organization information.
- Definitive stakeholder acceptance of ranking and workload policies.
- Edge cases involving scheduling, cancellations and replacement.
- Historical data reconciliation policies.
- Official reporting requirements.
- Production database migration and recovery.
- Complete manual acceptance testing across all application roles.
- Production deployment and operational security.

These items must not be confused with the original missing implementation tasks that have since been integrated.

---

## Related Documentation

- [Project overview](../README.md)
- [Team setup and demonstration](../TEAM_START.md)
- [G1 integration contracts](G1-INTEGRATION.md)
- [G2 iteration 02 final report](G2-ITERATION-02-FINAL.md)
- [Original G2 baseline audit](G2-STEP-01-AUDIT.md)
- [Catalog implementation notes](G2-STEP-02-CATALOG.md)

---

**Project:** PICUS — Banco Alimentare Campania\
**Group:** G2 — Requests and Service Coordination\
**Status:** Integrated academic implementation — V34