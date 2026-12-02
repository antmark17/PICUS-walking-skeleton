# PICUS — G1 Integration

## Identity, Organizations, Operators and Reporting

**Development phase:** Iteration 02\
**Integrated baseline:** Frontend V34\
**Integration milestone:** Pull Request #3, merged on 2 December 2026\
**Main integration commit:** `a805edc`

---

## 1. Overview

Group 1 is responsible for the identity, authorization, organization, operator and reporting capabilities of PICUS.

Its main responsibilities include:

- Authentication and authorization.
- Identification of authenticated actors and organizations.
- Operator directory management.
- Persistent personal accounts for eligible operators.
- Quarterly operator reporting.
- Aggregated OPT beneficiary statistics.
- Banco review and verification of submitted reports.
- PDF and CSV report exports.
- Integration with G2 service coordination and completed activities.
- Integration with G3 web interfaces.

PICUS follows a modular monolithic architecture.

Modules communicate through public application contracts and integration adapters rather than directly accessing repositories or JPA entities owned by other modules.

The G1 implementation is now part of the integrated application on `main`.

---

## 2. Technology Stack

| Component | Technology |
|---|---|
| Language | Java 21 |
| Application framework | Spring Boot 3.5.16 |
| Security | Spring Security |
| Web integration | Spring MVC and Thymeleaf |
| Persistence | Spring Data JPA and Hibernate |
| Development database | H2 |
| Build system | Maven Wrapper |
| Testing | JUnit 5, Spring Boot Test, MockMvc |
| PDF export | Apache PDFBox 3.0.8 |

---

## 3. Module Structure

```text
it.picus
├── identity
├── organizations
├── operators
├── reporting
│   ├── api
│   ├── application
│   ├── domain
│   └── infrastructure
│       ├── persistence
│       ├── export
│       └── stub
└── integration
```

The `integration` package contains shared integration configuration and adapters connecting the application modules.

MVC controllers must interact with public application contracts.

Persistence entities and repositories must not be exposed directly to the presentation layer or accessed across module boundaries.

---

## 4. Roles and Authentication

PICUS supports three application roles.

| Role | Responsibilities |
|---|---|
| `BANCO` | Service coordination, administration and reporting verification |
| `OPT` | Organization-specific requests, offers and aggregated statistics |
| `OPERATORE` | Personal service-provider activities and quarterly reporting |

### Login destinations

The role-specific application areas are:

| Role | Application area |
|---|---|
| `BANCO` | `/banco/**` |
| `OPT` | `/opt/**` |
| `OPERATORE` | `/operator/**` |

The exact landing pages are controlled by the current security configuration and MVC integration.

### HTTP Security

- `GET /login` exposes the public login page.
- `POST /login` is handled by Spring Security.
- `POST /logout` terminates the authenticated session.
- `/banco/**` requires the appropriate BANCO authorization.
- `/opt/**` requires OPT authorization.
- `/operator/**` requires personal operator authorization.
- CSRF protection remains enabled.
- Application services enforce additional authorization and ownership checks.

Presentation-layer restrictions do not replace backend authorization.

---

## 5. Current Actor Identification

Package:

```text
it.picus.identity.api
```

Public contract:

```java
public interface CurrentActorProvider {

    AuthenticatedActor currentActor();
}
```

The authenticated actor provides:

- `username`
- `role`
- `organizationId`
- `operatorId`

### Identity invariants

- BANCO actors do not require an OPT organization or personal operator identity.
- OPT actors must have an organization identifier.
- OPERATORE actors must have a personal operator identifier.

Authenticated identity and ownership information must be derived on the server.

Browser-submitted identifiers must never be treated as authoritative evidence of the current user's role or ownership.

The identity contract is shared with G2 and G3.

---

## 6. Operator Directory

Package:

```text
it.picus.operators.api
```

Supported operator types:

| Type | Description |
|---|---|
| `INTERNO_BANCO` | Internal Banco operator |
| `ESTERNO_BANCO` | External Banco operator |
| `ESTERNO_OPT` | External operator associated with an OPT |

Only eligible internal and external Banco operators can have personal accounts.

An external OPT operator remains associated with the corresponding organization and does not receive a personal demo account.

Inactive operators cannot authenticate. Operator eligibility is also checked after authentication to prevent deactivated accounts from retaining unauthorized access.

### Public directory contract

```java
public interface OperatorDirectory {

    Optional<OperatorSummary> findById(UUID id);

    List<OperatorSummary> listActive();
}
```

The directory provides read-only operator information to other modules.

It does not expose persistent entities or allow external modules to modify the directory directly.

G2 uses this contract to validate professional service providers and proposal recipients.

---

## 7. Organizations

Package:

```text
it.picus.organizations.api
```

Public contract:

```java
public interface OrganizationLookup {

    boolean existsById(UUID id);

    default Optional<OrganizationSummary> lookup(UUID id) {
        return Optional.empty();
    }
}
```

The organization associated with an authenticated OPT user is resolved through the identity context.

The same organization identifier is used for:

- Request ownership.
- Organization-specific offers.
- Territorial assignments.
- Proposal visibility.
- OPT statistical records.

Territorial information is managed through the G2 territory module rather than inferred from organization names or identifiers.

The current demonstration baseline contains synthetic organizations. A complete production organization registry remains outside the verified deployment scope.

---

## 8. Quarterly Operator Reporting

Package:

```text
it.picus.reporting.api
```

Main public contract:

```text
QuarterlyReportUseCases
```

Quarterly reports are uniquely identified by:

- Operator.
- Year.
- Quarter.

Operators can access and modify only their own eligible reports.

### Operator operations

```java
ReportSummaryDto createDraft(int year, int quarter);

List<ReportSummaryDto> listMine();

ReportDetailDto getMine(UUID reportId);

ReportDetailDto saveDraft(
    UUID reportId,
    SaveQuarterlyReportCommand command
);

List<CompletedActivityDto> listImportableActivities(
    UUID reportId
);

ImportResultDto importActivities(
    UUID reportId,
    ImportActivitiesCommand command
);

ReportDetailDto submit(
    UUID reportId,
    long expectedVersion,
    boolean accuracyConfirmed
);
```

### BANCO operations

```java
List<ReportInboxItemDto> listReceived(
    ReportFilter filter
);

ReportDetailDto getReceived(UUID reportId);

ReportSummaryDto startReview(
    UUID reportId,
    long expectedVersion
);

ReportSummaryDto returnForCorrection(
    UUID reportId,
    long expectedVersion,
    CorrectionReason reason
);

ReportSummaryDto verify(
    UUID reportId,
    long expectedVersion
);
```

### Shared operations

```java
List<ReportRevisionDto> listRevisions(
    UUID reportId
);

ExportedReport export(
    UUID reportId,
    ReportExportFormat format
);
```

Shared operations remain subject to role, ownership and workflow restrictions.

BANCO cannot access the private contents of reports that have not yet been submitted.

---

## 9. Reporting Lifecycle

The report lifecycle preserves the original Italian domain identifiers.

| State | Description |
|---|---|
| `BOZZA` | Draft |
| `INVIATA` | Submitted |
| `IN_VERIFICA` | Under review |
| `DA_CORREGGERE` | Returned for correction |
| `VERIFICATA` | Verified |

```mermaid
stateDiagram-v2
    [*] --> BOZZA
    BOZZA --> INVIATA: Operator submits
    INVIATA --> IN_VERIFICA: Banco starts review
    IN_VERIFICA --> DA_CORREGGERE: Correction requested
    DA_CORREGGERE --> INVIATA: Operator resubmits
    IN_VERIFICA --> VERIFICATA: Banco verifies
    VERIFICATA --> [*]
```

### Business rules

- Drafts and reports returned for correction can be edited by their owner.
- Submission requires explicit accuracy confirmation.
- Each submission creates an immutable revision.
- BANCO accesses the latest submitted revision.
- Unsubmitted corrections remain private to the operator.
- Verified reports cannot be edited.
- Invalid state transitions are rejected.
- Expected-version checks protect against concurrent updates.

---

## 10. Reportable Activities

Two activity sources are supported.

| Source | Description |
|---|---|
| `DIRECT` | Activity entered manually by the operator |
| `PICUS` | Activity imported from an eligible completed appointment |

Supported delivery modes:

- `IN_PERSON`
- `REMOTE`

Supported beneficiary types:

- `INDIVIDUAL`
- `FAMILY`
- `COLLECTIVE`

### Validation rules

- The activity date must belong to the selected quarter.
- Future activities cannot be reported as completed activities.
- Where required, the end time must be later than the start time.
- In-person activities require municipality information.
- Beneficiary counts cannot be negative.
- The same PICUS appointment cannot be imported twice into the same report.
- Imported information must retain its relationship to the original appointment.

Completed appointment information is accessed through a read-only integration contract.

Importing an activity does not modify the original appointment or request.

An imported appointment may require additional report details before submission. Missing appointment information must not be replaced with invented durations or other fabricated values.

---

## 11. Aggregated Beneficiary Statistics

The reporting module stores aggregated beneficiary information rather than individually identifiable beneficiary records.

### Required fields

- `totalDistinctBeneficiaries`
- `withDisability`
- `thirdCountryNationals`
- `foreignersAndMinorities`
- `homeless`

### Optional fields

- `minors`
- `adults18To64`
- `seniors65Plus`
- `familyUnits`

### Validation and semantics

- Counts cannot be negative.
- Category values are subject to the implemented total-count validation rules.
- Categories may overlap.
- The sum of categories does not necessarily equal the number of distinct beneficiaries.
- Activity participation counts are distinct from the declared number of unique beneficiaries.

The definitive semantics of optional categories, especially family units, remain subject to stakeholder confirmation.

No personally identifiable beneficiary information should be introduced into the reporting dataset.

---

## 12. Quarterly OPT Statistics

Package:

```text
it.picus.reporting.api
```

Public contract:

```java
public interface OptStatisticsUseCases {

    OptMeasureStatisticsDto saveForMeasure(
        UUID measureId,
        int year,
        int quarter,
        SaveOptStatisticsCommand command
    );

    List<OptMeasureStatisticsDto> listMine();

    List<OptMeasureStatisticsDto> listForBanco(
        OptStatisticsFilter filter
    );
}
```

Each record is uniquely identified by:

- `organizationId`
- `measureId`
- `year`
- `quarter`

The organization identifier is derived from the authenticated actor.

### Save command

```java
public record SaveOptStatisticsCommand(
    Long expectedVersion,
    BeneficiaryStatisticsDto statistics
) {}
```

- A null `expectedVersion` represents record creation.
- A non-null `expectedVersion` represents an update.
- Duplicate creation is rejected.
- Updates using obsolete versions are rejected.

### BANCO filters

```java
public record OptStatisticsFilter(
    int year,
    int quarter,
    UUID organizationId,
    UUID measureId
) {}
```

Year and quarter are required.

Organization and measure filters are optional.

### Authorization

| Role | Access |
|---|---|
| OPT | Create, update and consult its own eligible statistical records |
| BANCO | Consult statistics using filters |
| OPERATORE | No access to organization-level OPT statistics |

OPT statistics are separate from personal quarterly operator reports.

---

## 13. Integration with G2

The integrated implementation connects reporting to the real application services of G2 through `ReportingIntegrationConfiguration` and the relevant adapters.

```mermaid
flowchart LR
    Reports[G1 Quarterly Reporting]
    Stats[G1 OPT Statistics]
    Integration[Integration configuration and adapters]
    Catalog[G2 Measure Catalog]
    Activities[G2 Completed Activities]
    Offers[G2 Offer Approval History]
    Territory[G2 Territory]

    Reports --> Integration
    Stats --> Integration
    Integration --> Catalog
    Integration --> Activities
    Integration --> Offers
    Integration --> Territory
```

### Measure lookup

```java
public interface MeasureLookup {

    Optional<MeasureSummaryDto> findById(UUID measureId);
}
```

Provides:

- Measure identifier.
- Description.
- Activation status.

Historical references must remain meaningful when catalog measures are subsequently deactivated.

### Completed activity lookup

```java
public interface CompletedActivityLookup {

    List<CompletedActivityDto> listForOperator(
        UUID operatorId,
        LocalDate from,
        LocalDate to
    );
}
```

The contract provides completed activities for the requested operator and reporting period.

Relevant data includes:

- Appointment identifier.
- Request identifier.
- Measure identifier and description.
- Date and time information.
- Delivery mode.
- Municipality, when applicable.
- Requesting OPT identifier, when available.

The lookup must preserve authorization restrictions and must not expose personally identifiable beneficiary information.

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

Eligibility is evaluated using the integrated offer history.

It is not determined solely by the offer's current state.

Historical approval periods allow eligible activities and statistics to retain their reporting context when offers are later suspended.

### Municipality lookup

The reporting-side `MunicipalityLookup` is connected to G2 territorial information.

Canonical municipality information is used for validation. Ambiguous or unresolved references must not be silently replaced with fabricated values.

### Demonstration stubs

The isolated demonstration implementations include:

- `DemoReportingReferenceData`
- `DemoCompletedActivityLookup`
- `DemoOptMeasureEligibilityLookup`

These implementations belong to the dedicated `demo` configuration.

The `integrated-demo` profile activates the real integration configuration instead of using these reporting substitutes.

`IntegratedDemoProfileTest` verifies the presence of the real contracts and the absence of the demonstration reporting stubs.

---

## 14. Integration with G3

G3 connects the G1 application services to Spring MVC controllers and Thymeleaf views.

### Personal operator views

The reporting integration covers:

- Personal dashboard and navigation.
- Quarterly report listing.
- Draft creation and editing.
- Direct activity entry.
- Completed appointment import.
- Aggregated beneficiary statistics.
- Accuracy confirmation.
- Submission and resubmission.
- Revision consultation.
- PDF and CSV export.

### BANCO views

The reporting integration supports:

- Report inbox and filtering.
- Report detail and submitted revision consultation.
- Review initiation.
- Correction requests.
- Final verification.
- Revision history.
- PDF and CSV export.
- OPT statistics consultation.

### OPT views

The statistics integration supports:

- Eligible measure selection.
- Year and quarter selection.
- Aggregated beneficiary count entry.
- Consultation of organization-specific records.
- Version-controlled updates.

### Presentation-layer requirements

Forms must:

- Include CSRF protection.
- Preserve server-side ownership determination.
- Submit expected versions where required.
- Display validation and conflict feedback.
- Restrict actions according to the current workflow state.

The intended error categories include unauthorized access, missing resources, invalid input and concurrent or invalid state transitions.

Exact HTTP status mappings and rendered error responses must be checked against the current controllers.

Application internals, stack traces and database details must not be exposed to end users.

---

## 15. Persistence and Concurrency

The main G1 persistence tables include:

```text
operators
operator_accounts
quarterly_reports
report_activities
report_revisions
report_revision_activities
report_reviews
opt_measure_statistics
```

Records use UUID identifiers.

Concurrency and consistency are protected through:

- Optimistic locking with `@Version`.
- Expected-version validation.
- Database uniqueness constraints.
- Spring transaction boundaries.
- Rollback on failed operations and conflicts.

Previously submitted report revisions are retained.

Persistence verification also includes file-based H2 database reopening scenarios.

---

## 16. Report Exports

Supported export formats:

- PDF.
- CSV.

The export result is represented by:

```java
public record ExportedReport(
    String filename,
    String contentType,
    byte[] content
) {}
```

The web layer is responsible for providing the appropriate HTTP download headers.

Operators may export their own eligible reports.

BANCO may export reports that have already been submitted, subject to the applicable authorization rules.

The current PDF layout is a technical implementation. Adoption of an official reporting template remains subject to stakeholder confirmation.

---

## 17. Integrated Demonstration

G1 functionality can be demonstrated using the integrated application and Showcase dataset.

Configure a temporary local password.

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

Start Showcase:

```bash
java -jar target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar --spring.profiles.active=integrated-demo,showcase "--spring.datasource.url=jdbc:h2:file:./picus-showcase-v32;DB_CLOSE_ON_EXIT=FALSE"
```

Open:

<http://localhost:8080/login>

### Demo identities

| Username | Context |
|---|---|
| `banco` | BANCO |
| `opt_a` | OPT A |
| `opt_b` | OPT B |
| `operator_internal` | Internal Banco operator |
| `operator_external` | External Banco operator |

The Showcase dataset provides synthetic activity, appointment, reporting and statistics scenarios.

For database precautions, account configuration and manual testing instructions, see [TEAM_START.md](../TEAM_START.md).

---

## 18. Testing and Validation

The original G1 development stages were documented with the following historical test counts.

| Development stage | Recorded test count |
|---|---:|
| Initial Walking Skeleton | 94 |
| Identity and Operators | 146 |
| Quarterly Reporting | 228 |
| OPT Statistics | 270 |
| Original combined G1 target | 272 expected |

These figures describe earlier development snapshots and are not the current integrated test count.

The integrated V34 branch was verified locally before merging PR #3 on 2 December 2026.

```text
Tests run: 551
Failures: 0
Errors: 0
Skipped: 0

BUILD SUCCESS
```

The executable Spring Boot JAR was also generated successfully.

The integrated test suite covers G1, G2, G3 and their interactions.

Relevant G1 verification areas include:

- Authentication and authorization.
- Operator account eligibility and deactivation.
- Organization ownership.
- Reporting validation and state transitions.
- Immutable report revisions.
- Draft confidentiality.
- Completed activity import and deduplication.
- PDF and CSV exports.
- Database persistence.
- Concurrent updates.
- OPT statistics.
- Real reporting adapter configuration.

The automated result is an integrated project result, not a G1-only test count.

A complete manual acceptance test remains separate from automated verification.

---

## 19. Development and Integration History

The original G1 development branches include:

```text
feature/identity-organizations
feature/operators-identity
feature/quarterly-reporting
feature/opt-statistics
feature/g1-integration-completion
```

The operator, reporting and statistics branches formed successive development increments.

The final application combines the contributions of G1, G2 and G3.

The current integration milestone is PR #3, merged into `main` at commit `a805edc`.

Future development should start from an updated `main` and use dedicated branches and reviewed pull requests.

Historical branches remain useful as development references but are not the primary source for the current integrated implementation.

---

## 20. Scope and Remaining Validation

The G1 implementation includes identity, operator management, reporting and OPT statistics integrated with the other application modules.

The previous integration tasks involving catalog data, completed activities, offer history, territorial information and MVC presentation have corresponding implementations in the integrated baseline.

The following areas remain subject to additional validation or production preparation:

- Official reporting template and stakeholder acceptance.
- Definitive beneficiary category semantics.
- Official catalog and organization data.
- Complete manual acceptance testing across all roles.
- Production account provisioning and credential management.
- Production persistence, deployment and operational security.

The integrated academic application must not be interpreted as a certified production-ready deployment.

---

## Related Documentation

- [Project overview](../README.md)
- [Team setup and demonstration guide](../TEAM_START.md)
- [G2 integration contracts](G2-INTEGRATION.md)
- [G2 iteration 02 development report](G2-ITERATION-02-FINAL.md)

---

**Project:** PICUS — Banco Alimentare Campania\
**Group:** G1 — Identity, Organizations, Operators and Reporting\
**Status:** Integrated academic implementation — V34