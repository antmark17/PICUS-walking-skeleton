# PICUS — G2 Iteration 02 Final Implementation Report

## Requests and Service Coordination

**Original completion date:** 29 November 2026\
**Integration update:** 2 December 2026\
**Integrated baseline:** V34

---

## 1. Executive Summary

During iteration 02, Group 2 extended the original PICUS Requests implementation into an integrated service coordination backend.

The implementation covers:

- Professional service offers.
- OPT and operator provider identities.
- Remote PICUS service delivery.
- Multi-provider matching.
- Proposal and assignment management.
- Shared professional calendars.
- Appointment coordination.
- Request lifecycle management.
- Completed activity integration.
- Reporting and historical eligibility adapters.

The implementation preserved the existing Requests functionality and used the public identity, operator and reporting contracts provided by G1.

The presentation-layer responsibilities of G3 were not duplicated.

The subsequent integration of the three development groups and the V34 frontend redesign established the current integrated academic application.

---

## 2. Original Development Milestone

The following information describes the G2 development state recorded on 29 November 2026.

| Item | Recorded value |
|---|---|
| Repository | `PICUS-walking-skeleton` |
| Development branch | `feature/g2-requests-iteration-2` |
| Final application commit | `8b35a49` |
| Local G1 integration commit | `b472b7b` |
| Local branch status | Seven commits ahead of its remote reference |
| Remote publication | Not performed at the original completion milestone |

Original application commit:

```text
8b35a49 feat(requests): integrate professional providers and reporting
```

Original local integration commit:

```text
b472b7b merge: integrate G1 identity and reporting contracts
```

These references are preserved for development traceability.

They do not represent the current head of the integrated `main` branch.

---

## 3. Functional Decisions

The following functional decisions guided the G2 implementation.

1. OPT organizations manage offers associated with their organization.
2. Eligible personal operators independently manage `PROGRAM_OPERATOR` offers.
3. BANCO reviews professional offers and can approve, reject or suspend them.
4. The `PICUS_REMOTE` channel is configured and administered by BANCO.
5. Remote offers use a real active operator as their effective recipient.
6. Personal and remote offers may coexist for the same operator and measure through typed provider identities.
7. Personal and remote offers belonging to the same operator share the professional calendar.
8. PICUS remote supports remote delivery without a physical delivery municipality.
9. Offer identity, provider eligibility and proposal recipients are revalidated on the server throughout the workflow.
10. Reporting integrations provide operational information without modifying reporting aggregates owned by G1.

These decisions preserve module boundaries and prevent alternative provider representations from bypassing authorization or calendar constraints.

---

## 4. Implementation Progress

| Step | Implementation result | Status |
|---|---|---|
| 1 — Contracts and integration | Integrated G1 identity, directory and reporting contracts | Implemented |
| 2 — Professional offers | Added personal and remote professional offer management | Implemented |
| 3 — Matching | Connected the three provider sources and five ranking tiers | Implemented |
| 4 — Proposals | Generalized provider selection and authenticated recipient resolution | Implemented |
| 5 — Appointments | Generalized appointment validation, confirmation and calendar locking | Implemented |
| 6 — Lifecycle | Extended cancellation, replacement, completion and search reopening | Implemented |
| 7 — Reporting | Added real catalog, territory, activity and historical eligibility adapters | Implemented |
| 8 — Review and delivery | Completed static review, diff verification and original implementation report | Completed |

The original execution of Maven tests was deferred until the end of the development steps.

The limitations of the original verification environment and the subsequent successful integrated verification are documented in Sections 13 and 14.

---

## 5. Professional Service Offers

A separate `ProfessionalOffer` aggregate was introduced to avoid altering the established OPT offer persistence model.

The provider identity is composed of:

```text
ProviderKind + Provider UUID
```

This distinguishes:

- OPT organizations.
- Personal program operators.
- Remote PICUS services.

### Implemented functionality

- Personal offer submission by authenticated eligible operators.
- Personal offer updates.
- Remote service offer registration and updates by BANCO.
- Offer approval.
- Reasoned rejection.
- Offer suspension.
- Reapproval following relevant modifications.
- Uniqueness by provider kind, operator and measure.
- Optimistic locking.
- Concurrent update conflict handling.
- Append-only operational history.
- Validation of active measures.
- Validation of remote compatibility.
- Municipality and venue validation.
- Weekly availability and availability exceptions.
- Persistent storage through JPA.

### Audit information

Professional offer events preserve relevant information about:

- Offer version.
- Offer state.
- Acting user.
- Actor role.
- Event timestamp.
- Reason, where applicable.

### Operator eligibility

Personal professional offers require an active operator who is eligible for a personal account according to the G1 operator directory.

External operators associated with OPT organizations are not treated as independent personal providers.

---

## 6. Matching Implementation

The matching subsystem retrieves offers from three concrete provider sources.

```text
OPT
PROGRAM_OPERATOR
PICUS_REMOTE
```

Corresponding adapters:

```text
OptOfferCandidateSource
ProgramOperatorCandidateSource
PicusRemoteCandidateSource
```

### Ranking priorities

> **Superata dalla V36.8 (requisito del committente).** Sono ammessi solo erogatori dello stesso comune della OPT richiedente o di un comune direttamente confinante; ordine: operatori stesso comune, OPT stesso comune, operatori confinanti, OPT confinanti, Centro PICUS da remoto (solo se non resta alcuna alternativa territoriale), poi rifiuto del Banco. Le fasce `OTHER_*` e l’area `OTHER_MUNICIPALITY` non vengono più prodotte. Vedi `docs/V36.8-FINAL-PRODUCT-REVIEW.md`.

| Priority | Provider category |
|---:|---|
| 1 | Local OPT |
| 2 | Local program operator |
| 3 | Other OPT |
| 4 | Other program operator |
| 5 | PICUS remote |

The remote fallback remains separate from the territorial candidate list.

Geographic proximity and workload contribute to the ordering of eligible providers.

Workload is compared only when the required workload information is available for all eligible candidates.

Incomplete workload information is explicitly represented in the matching result.

### Eligibility

Providers must satisfy the applicable measure, approval, activation, availability, delivery mode, municipality and venue requirements.

The requesting OPT cannot be selected as its own service provider.

Providers excluded during the current search cycle are removed from the eligible candidate list.

### Recipient identity

| Provider kind | Recipient kind | Recipient identifier |
|---|---|---|
| `OPT` | `OPT_ORGANIZATION` | Organization UUID |
| `PROGRAM_OPERATOR` | `PROGRAM_OPERATOR` | Operator UUID |
| `PICUS_REMOTE` | `PROGRAM_OPERATOR` | Responsible operator UUID |

All identities must remain consistent with the selected provider offer.

---

## 7. Proposals and Authenticated Recipients

`ProposalService` was extended beyond the original OPT-only provider model.

The `ProviderSelectionLookup` contract resolves the expected typed provider offer and applies the required consistency protection.

### Proposal validation

The workflow checks:

- Candidate presence and eligibility in the current search.
- Offer version.
- Requested measure.
- Typed provider identity.
- Effective recipient identity.
- Active and approved offer state.
- Ranking order or explicit operational justification.
- Search-cycle exclusions.

These conditions are revalidated at the relevant proposal operations.

### Authenticated recipient resolution

`OptProposalRecipientProvider` preserves the organization-based OPT behavior while supporting personal operator recipients.

Personal operators are resolved using:

- The authenticated `operatorId`.
- The G1 `OperatorDirectory`.
- The relevant operator eligibility rules.

This prevents browser-submitted identifiers from overriding the authenticated recipient.

---

## 8. Appointments and Professional Calendars

The appointment workflow was generalized to support:

- OPT providers.
- Personal program operators.
- Remote PICUS providers.

### Appointment validation

The application verifies the applicable:

- Provider identity.
- Accepted assignment.
- Offer version.
- Delivery mode.
- Declared availability.
- Availability exceptions.
- Municipality.
- Physical venue.
- Remote link.
- Recipient authorization.

### Shared professional calendar

Calendar protection is applied to:

- The relevant organization-based calendar for OPT providers.
- Professional offers belonging to the same operator for personal and remote services.

The shared professional calendar prevents simultaneous use of the same operator through different provider representations.

Appointment workload and performed activity retrieval also avoid double counting between personal and remote professional offers.

### Coordination workflow

```mermaid
sequenceDiagram
    participant OPT as Requesting OPT
    participant Banco as BANCO
    participant Matching as Matching Service
    participant Provider as Selected Provider
    participant Calendar as Appointment Service

    OPT->>Banco: Submit request
    Banco->>Matching: Search eligible providers
    Matching-->>Banco: Ranked candidates
    Banco->>Provider: Send proposal
    Provider-->>Banco: Accept proposal
    Banco->>Calendar: Coordinate appointment
    Provider->>Calendar: Confirm appointment
    Banco->>Calendar: Publish appointment
    Banco->>Calendar: Verify performed service
```

This diagram describes the ordinary coordination scenario. Alternative and exceptional workflows remain subject to the domain's state-transition and authorization rules.

---

## 9. Request Lifecycle

The coordinated lifecycle manages interactions between:

- Requests.
- Proposals and assignments.
- Appointments.
- Change requests.
- Operational events.

Implemented scenarios include:

- Verified service completion.
- Appointment cancellation.
- Provider replacement.
- Request cancellation.
- Request rejection.
- Change-request resolution.
- Search reopening.

Related mutations are coordinated through transaction boundaries.

Invalid operations must not leave partially updated requests, assignments or appointments.

The published appointment representation includes version information required for subsequent changes and conflict detection.

---

## 10. Reporting Integration

The real G1–G2 reporting integration is configured through:

```text
it.picus.integration.ReportingIntegrationConfiguration
```

Outside the isolated `demo` profile, reporting is connected to real operational application data.

### Integrated data sources

| G2 source | G1 reporting responsibility |
|---|---|
| Measure catalog | Measure descriptions and historical references |
| Territory | Canonical municipality information |
| Completed appointments | Performed operator activities |
| OPT offer approval history | Quarterly measure eligibility |

### Completed activities

The adapter converts the inclusive reporting-period end date used by G1 into the exclusive upper date boundary used by the G2 source query.

Source authorization rules and exceptions are preserved.

Completed activities remain linked to their original operational records.

G1 retains responsibility for import, validation, deduplication and quarterly report management.

### Historical OPT eligibility

Eligibility is reconstructed from historical approval events.

It is not calculated exclusively from the current offer state.

An offer suspended today can retain its reporting eligibility for a quarter in which it was previously approved, according to the implemented historical eligibility rules.

### Architectural boundaries

```mermaid
flowchart LR
    G2[G2 Operational Services]
    Adapters[Read-only Integration Adapters]
    G1[G1 Reporting Services]
    UI[G3 Reporting Views]

    G1 --> Adapters
    Adapters --> G2
    UI --> G1
```

The reporting module does not need to access Requests persistence entities directly.

The Requests module does not write into G1 quarterly report aggregates.

---

## 11. Main Files Introduced

The following file groups summarize the principal additions recorded during iteration 02.

Paths are relative to:

```text
src/main/java/it/picus/
```

### Public APIs and application services

```text
providers/api/ProfessionalOffer*
providers/api/ProviderSelectionLookup.java
providers/api/ProviderCalendarLookup.java
providers/api/OptMeasureReportingLookup.java
providers/application/ProfessionalOfferService.java
providers/application/ProviderIntegrationService.java
integration/ReportingIntegrationConfiguration.java
```

### Domain and persistence

```text
providers/domain/ProfessionalOffer.java
providers/domain/ProfessionalOfferEvent.java
providers/domain/ProfessionalOfferRepository.java
providers/infrastructure/ProfessionalOfferEntity.java
providers/infrastructure/ProfessionalOfferEventEntity.java
```

Additional Spring Data repositories and JPA adapters support persistence of professional offers and their associated information.

### Matching adapters

```text
matching/infrastructure/ProgramOperatorCandidateSource.java
matching/infrastructure/PicusRemoteCandidateSource.java
```

The complete implementation also modifies existing request, proposal, appointment and lifecycle services.

The listed files describe the main development additions, not an exhaustive source inventory.

---

## 12. Test Coverage Introduced

The iteration added or updated tests covering:

- Personal offer authorization.
- Operator eligibility.
- BANCO administration of remote offers.
- Remote-only delivery constraints.
- Absence of a delivery municipality for PICUS remote.
- Provider offer uniqueness.
- Ownership.
- Optimistic locking.
- Reapproval rules.
- Offer event history.
- Shared professional calendar locking.
- Matching across all provider sources.
- Authenticated recipient resolution.
- Professional provider end-to-end workflows.
- Proposal acceptance.
- Appointment confirmation and publication.
- Reporting adapter integration.
- Quarterly date boundaries.
- Reporting authorization.
- Historical offer eligibility.

The original development snapshot contained 80 test classes across the repository.

This figure describes the original completion milestone rather than the current integrated test-class count.

---

## 13. Original Verification Limitations

On 29 November 2026, the application implementation and static review were completed in the original development environment.

The final Maven verification could not start successfully because of environmental limitations.

The recorded blockers were:

- Maven Wrapper download failure.
- DNS resolution failure for `repo.maven.apache.org`.
- No usable JDK detected in the available environment.
- The need to redirect the Maven cache to a writable directory.

Consequently, no successful Maven execution was claimed at that original milestone.

Remote push, pull request creation and merge had not yet been performed when the original report was written.

This section preserves the historical development record and must not be interpreted as the current integrated verification status.

---

## 14. Subsequent Integrated Verification

The integrated V34 branch was subsequently built and tested locally on 2 December 2026 using JDK 21.

Verification command:

```powershell
.\mvnw.cmd -B clean verify
```

Final result:

```text
Tests run: 551
Failures: 0
Errors: 0
Skipped: 0

BUILD SUCCESS
```

The build also generated and repackaged the executable Spring Boot JAR:

```text
target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar
```

During the integrated validation, an obsolete MVC login assertion was identified following the V34 frontend redesign.

The login test was aligned with the new interface and the complete Maven verification was repeated successfully.

No test was disabled to obtain the successful build.

The CI workflow and G2 matching algorithm did not require modification as part of that correction.

### Integration milestone

| Item | Value |
|---|---|
| Integrated branch | `main` |
| Pull request | #3 |
| Merge commit | `a805edc` |
| Frontend baseline | V34 |
| Integrated local test result | 551/551 passed |

Merge commit:

```text
a805edc Merge pull request #3 from antmark17/feature/frontend-v34-redesign
```

The recorded local test result refers to the verified V34 branch before merging.

The latest CI execution status should be obtained from the repository's GitHub Actions page.

---

## 15. Integrated Showcase Demonstration

The Showcase configuration provides synthetic operational scenarios for demonstrating the integrated G2 functionality.

Both Spring profiles are required:

```text
integrated-demo
showcase
```

The dedicated database configuration is:

```text
jdbc:h2:file:./picus-showcase-v32;DB_CLOSE_ON_EXIT=FALSE
```

### Launch command

```bash
java -jar target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar --spring.profiles.active=integrated-demo,showcase "--spring.datasource.url=jdbc:h2:file:./picus-showcase-v32;DB_CLOSE_ON_EXIT=FALSE"
```

The demo password must be configured before startup.

See [TEAM_START.md](../TEAM_START.md) for complete instructions.

### Demonstration coverage

The intended initial dataset includes:

- Eight OPT offers.
- Six personal operator offers.
- Three PICUS remote offers.
- Different offer review states.
- Multiple request lifecycle scenarios.
- Proposal and assignment scenarios.
- Appointment coordination and completion scenarios.
- Completed activities for reporting.
- Quarterly OPT statistics.

The Showcase initializer deliberately requires its dedicated database and avoids overwriting an already populated request dataset.

### Matching demonstration

A suitable demonstration scenario is a request for psychological support submitted by OPT A.

When the relevant offers are active, approved and compatible, matching can return OPT B and eligible professional providers.

The absence of compatible candidates in an ordinary development database is not necessarily a matching defect.

Provider availability depends on the actual offers, their approval states and the request's eligibility conditions.

---

## 16. Repeatable Verification

All future changes should be verified from an updated repository baseline.

### Windows PowerShell

```powershell
.\mvnw.cmd -B clean verify
```

### macOS / Linux

```bash
./mvnw -B clean verify
```

Check the working tree and current revision:

```bash
git status
git log -5 --oneline
```

Do not include local runtime database changes in application or documentation commits.

### Continuous Integration

The repository uses the `PICUS Maven CI` GitHub Actions workflow.

It performs Maven verification using:

- Ubuntu.
- Temurin Java 21.
- Maven dependency caching.
- The repository's Maven Wrapper.

Verification command:

```bash
./mvnw -B clean verify
```

Future application changes must undergo the relevant review and CI checks before integration.

---

## 17. Scope and Remaining Validation

The iteration 02 implementation established the integrated G2 service coordination capabilities.

The remaining activities include stakeholder acceptance and production preparation rather than the original missing backend implementation tasks.

Relevant areas include:

- Official measure catalog.
- Production organization and territory information.
- Stakeholder confirmation of provisional business rules.
- Complete manual acceptance testing.
- Production persistence and migration.
- Operational deployment and security.
- Validation of official reporting requirements.

Passing the automated test suite does not independently establish production readiness.

---

## 18. Conclusion

Group 2 implemented the extended service coordination backend for iteration 02 while preserving the original Requests foundation.

The resulting integration supports the coordination of OPT organizations, personal operators and remote PICUS service providers.

It connects operational workflows with the identity and reporting services of G1 and the web interfaces of G3.

The V34 integration milestone was successfully verified locally with all 551 automated tests passing before its merge into `main`.

The historical implementation report remains available through the repository's version history.

---

## Related Documentation

- [Project overview](../README.md)
- [Team setup and demonstration](../TEAM_START.md)
- [G1 integration](G1-INTEGRATION.md)
- [G2 integration contracts](G2-INTEGRATION.md)
- [Original G2 baseline audit](G2-STEP-01-AUDIT.md)
- [G2 catalog implementation](G2-STEP-02-CATALOG.md)

---

**Project:** PICUS — Banco Alimentare Campania\
**Group:** G2 — Requests and Service Coordination\
**Iteration:** 02\
**Integrated baseline:** V34\
**Status:** Integrated and locally verified