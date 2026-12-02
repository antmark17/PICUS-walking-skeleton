# PICUS — G3 Frontend and Web Integration

## MVC Architecture, User Experience and Integrated V34 Interface

**Development phase:** Iteration 02\
**Frontend milestone:** V34.14.2\
**Integration date:** 2 December 2026\
**Integration pull request:** #3\
**Main integration commit:** `a805edc`

---

## 1. Overview

Group 3 is responsible for the web presentation layer, user experience and frontend integration of PICUS.

Its work connects the identity and reporting capabilities developed by G1 with the service coordination capabilities developed by G2.

The frontend evolved from the original Walking Skeleton into an integrated, role-specific web application supporting the operational workflows of Banco Alimentare Campania, OPT organizations and personal operators.

The V34 milestone consolidates the preceding functional integration, interface improvements, shared UI components and visual redesign.

---

## 2. Responsibilities

Group 3 is responsible for:

- Spring MVC web integration.
- Thymeleaf templates and reusable fragments.
- Role-specific application layouts.
- Navigation and dashboard design.
- Authentication interface.
- Request creation and consultation interfaces.
- Service offer management interfaces.
- Provider matching and selection interfaces.
- Proposal and appointment workflows.
- Territory management interfaces.
- Quarterly reporting interfaces.
- OPT statistics interfaces.
- Responsive layouts.
- Shared visual components.
- Frontend accessibility improvements.
- Frontend asset management.
- MVC and browser-oriented integration verification.

Business rules, authorization and persistence remain the responsibility of the corresponding backend modules.

---

## 3. Technology Stack

| Component | Technology |
|---|---|
| Application platform | Spring Boot 3.5.16 |
| Web framework | Spring MVC |
| Template engine | Thymeleaf |
| Markup | HTML |
| Styling | CSS |
| Client-side interaction | JavaScript |
| Authentication integration | Spring Security |
| Typography | Locally hosted Inter font |
| Icons | Lucide |
| Automated web testing | MockMvc and Spring Boot Test |
| Build and verification | Maven Wrapper |

The frontend is integrated directly into the Spring Boot application.

A separate Node.js frontend server or npm runtime is not required for the established server-rendered application architecture.

Node.js was used for specific development utilities, including frontend asset consolidation.

---

## 4. MVC Architecture

PICUS uses server-rendered views backed by Spring MVC controllers.

The frontend does not operate as an independently deployed single-page application.

```mermaid
flowchart TD
    Browser[User browser]
    Security[Spring Security]
    Controllers[Spring MVC Controllers]
    Services[Public Application Use Cases]
    G1[G1 Identity and Reporting]
    G2[G2 Service Coordination]
    Templates[Thymeleaf Templates and Fragments]
    Assets[CSS and JavaScript Assets]

    Browser --> Security
    Security --> Controllers
    Controllers --> Services
    Services --> G1
    Services --> G2
    Controllers --> Templates
    Templates --> Browser
    Assets --> Browser
```

This diagram represents the conceptual web architecture.

### Model

The model consists of:

- Application DTOs.
- Form objects.
- View-specific data.
- Validation results.
- Authenticated actor information.
- Workflow and presentation state.

Persistent JPA entities must not be exposed directly as presentation models.

### View

The view is implemented using:

- Thymeleaf templates.
- Shared layout fragments.
- Role-specific navigation.
- Reusable visual components.
- CSS stylesheets.
- JavaScript interaction modules.

The view renders information supplied by the controller and application services.

### Controller

Spring MVC controllers are responsible for:

- Receiving HTTP requests.
- Binding and validating form input.
- Invoking public application use cases.
- Preparing view models.
- Selecting templates.
- Redirecting after successful operations.
- Providing validation and error feedback.

Controllers must not duplicate domain rules or directly manipulate repositories belonging to other application modules.

---

## 5. Application Roles and Navigation

The web application supports three principal application roles.

| Role | Application area | Main purpose |
|---|---|---|
| `BANCO` | `/banco/**` | Service coordination, administration and reporting verification |
| `OPT` | `/opt/**` | Organization-specific requests, offers, appointments and statistics |
| `OPERATORE` | `/operator/**` | Personal professional activities and reporting |

The authenticated actor determines the accessible navigation and available workflow actions.

Role-based presentation restrictions complement, but never replace, backend authorization.

The application uses a shared visual identity while preserving role-specific operational interfaces.

---

## 6. Authentication Interface

The authentication interface integrates with Spring Security.

The login page is available at:

```text
/login
```

The frontend supports the existing authentication workflow, validation feedback and logout behavior.

### V34 branding

The V34 redesign updated the login presentation and PICUS branding.

The integrated login heading is:

```html
<h1 id="loginTitle">Accedi</h1>
```

The redesigned logo uses the CSS class:

```text
picus-logo-full
```

The public logo resource is:

```text
/images/picus-logo.svg
```

### Regression test alignment

The previous login presentation test expected the obsolete heading:

```text
Accedi a PICUS
```

It also referenced the earlier logo class:

```text
picus-mark
```

The test was updated to reflect the redesigned interface.

Relevant test class:

```text
src/test/java/it/picus/requests/web/PicusLoginPageMvcTest.java
```

Correction commit:

```text
bef3698 fix(test): align login assertions with frontend V34 redesign
```

The correction preserved the existing authentication and CSRF verification requirements.

The complete Maven verification subsequently passed.

---

## 7. BANCO Interface

The BANCO interface supports the operational coordination responsibilities of Banco Alimentare Campania.

### Request management

The request interfaces support:

- Consultation of submitted requests.
- Request details.
- Request status presentation.
- Starting request processing.
- Operational lifecycle actions.
- Consultation of relevant request history.

### Catalog and territory

The integrated web interfaces expose the relevant application capabilities for:

- Measure catalog management.
- Municipality information.
- Territorial assignments.
- Territory directory consultation.

### Service offers

The BANCO interfaces support the management and review of:

- OPT offers.
- Personal professional offers.
- PICUS remote offers.

Available operations depend on offer state and backend authorization.

### Provider matching

The matching interface presents compatible providers retrieved by G2.

The interface supports:

- Candidate consultation.
- Provider-type differentiation.
- Geographic ranking information.
- Available workload information.
- Provider selection.
- Remote fallback presentation.
- Operational proposal creation.

The frontend does not calculate an alternative ranking or manufacture candidates.

### Appointments

BANCO coordinates appointment scheduling and the relevant lifecycle actions through G2 application services.

The available operations depend on the accepted assignment, appointment state and current authorization.

### Reporting

BANCO reporting interfaces connect to G1 for:

- Quarterly report consultation.
- Report filtering.
- Review initiation.
- Correction requests.
- Final verification.
- Revision consultation.
- PDF and CSV downloads.
- Aggregated OPT statistics consultation.

---

## 8. OPT Interface

The OPT interface provides organization-specific operational functionality.

### Request workflow

OPT users can:

- Consult requests associated with their organization.
- Create requests using active catalog measures.
- Open request details.
- Consult current request status.
- Follow relevant coordination and appointment information.

Organization ownership is derived from the authenticated actor.

A browser-submitted organization identifier is not an authoritative ownership source.

### Offer management

OPT users interact with the service offer capabilities associated with their organization.

The interface exposes the applicable:

- Measure selection.
- Offer information.
- Availability.
- Delivery modes.
- Review status.
- Offer management actions.

### Proposals and appointments

The interface exposes proposals and appointment information according to the organization's participation in the workflow.

The available actions depend on whether the OPT is acting as a requester or service provider.

### Quarterly OPT statistics

The OPT statistics interface supports:

- Selection of an eligible measure.
- Selection of year and quarter.
- Aggregated beneficiary count entry.
- Consultation of existing statistical records.
- Version-controlled updates.

The underlying eligibility and ownership checks are implemented in G1 and the integrated G2 adapters.

---

## 9. Personal Operator Interface

The personal operator interface is available to eligible authenticated operators.

It connects personal service coordination functionality to the reporting capabilities of G1.

### Professional offers

Eligible operators can interact with the relevant personal offer workflows.

Offer eligibility, approval and availability are determined by G2.

### Proposal and appointment workflows

Personal operators can consult proposals and participate in appointment coordination according to the effective recipient identity and current workflow state.

The frontend must preserve the distinction between:

- Personal program-operator offers.
- Banco-managed PICUS remote offers.
- Organization-based OPT offers.

### Quarterly reporting

The operator reporting interface supports the applicable:

- Quarterly report listing.
- Draft creation.
- Draft editing.
- Direct activity entry.
- Completed PICUS activity import.
- Aggregated beneficiary statistics.
- Accuracy confirmation.
- Report submission.
- Correction and resubmission.
- Revision consultation.
- PDF and CSV export.

The corresponding G1 application services enforce the reporting lifecycle, validation and ownership requirements.

---

## 10. Appointment Change Requests

The appointment integration was extended during Step 9.11B to support change requests submitted by the requesting OPT.

### Published appointment version

`PublishedAppointmentView` exposes the actual appointment version.

`AppointmentViews` obtains the version from the underlying domain information.

The frontend must not generate artificial versions.

### Change-request form

The requesting OPT interface exposes the applicable form for published appointments.

The form uses the existing application endpoint and includes:

- Appointment version.
- Change-request reason.
- Change-request type.
- CSRF protection.

The operation is available only under the applicable published-appointment conditions.

Historical appointment versions remain consultable without enabling invalid mutations.

### Lifecycle responsibility

BANCO remains responsible for deciding how to resolve submitted change requests.

The application service validates:

- Participant identity.
- Appointment version.
- Current appointment state.
- Applicable authorization.

Submitting a change request does not automatically modify the appointment state.

The original Step 9.11B patch preserved the separation between presentation behavior and lifecycle policy.

For the original implementation record, see:

[G3-STEP-9.11B-INTEGRATION.md](G3-STEP-9.11B-INTEGRATION.md)

---

## 11. Integration with G1

G3 consumes the public identity, operator and reporting contracts provided by G1.

| Contract or application area | Web integration |
|---|---|
| `CurrentActorProvider` | Authenticated actor context |
| `OrganizationLookup` | Organization information |
| `OperatorDirectory` | Operator information |
| `QuarterlyReportUseCases` | Personal reporting and BANCO review |
| `OptStatisticsUseCases` | Organization statistics |
| Report export operations | Authorized PDF and CSV downloads |

The web layer preserves:

- Role-based authorization.
- Organization isolation.
- Personal operator ownership.
- Reporting state restrictions.
- Draft confidentiality.
- Expected-version validation.

G3 does not directly modify reporting persistence entities.

For additional details, see [G1-INTEGRATION.md](G1-INTEGRATION.md).

---

## 12. Integration with G2

G3 connects the operational service coordination interfaces to G2 public application contracts.

| Application area | Frontend integration |
|---|---|
| Catalog | Measure selection and management |
| Requests | Submission, consultation and processing |
| Territory | Municipality and territorial information |
| Provider offers | OPT, professional and remote offer interfaces |
| Matching | Candidate presentation and selection |
| Proposals | Proposal creation and recipient actions |
| Appointments | Coordination, confirmation and publication |
| Lifecycle | Permitted status-dependent operations |
| Operational history | Relevant request and appointment information |

The frontend does not duplicate provider eligibility, matching, scheduling or lifecycle algorithms.

All significant state changes are validated again by the backend.

For additional details, see [G2-INTEGRATION.md](G2-INTEGRATION.md).

---

## 13. Shared UI and Visual Design

The frontend evolved through successive interface iterations.

The established design system includes shared presentation responsibilities such as:

- Typography.
- Color and theme tokens.
- Buttons.
- Forms and validation feedback.
- Navigation.
- Responsive sidebars.
- Cards and panels.
- Dialogs and popups.
- Status indicators.
- Workflow-specific layouts.
- Motion and transition behavior.

The interface uses a consistent PICUS visual identity across the principal application roles.

### Responsive behavior

The frontend includes dedicated desktop and mobile layout improvements.

The historical development work includes:

- Responsive navigation.
- Mobile sidebar behavior.
- Popup interaction improvements.
- Layout and motion refinements.
- Light and dark theme checks.

### Accessibility

Accessibility-related improvements were included during the frontend development and consolidation work.

The original V23 consolidation preserved the validated interaction and styling behavior.

A complete formal accessibility compliance audit is not established by the available verification records.

---

## 14. Frontend Asset Consolidation — V23

The V23 consolidation reduced the number of versioned frontend resources accumulated during the preceding interface iterations.

Its objective was to simplify maintenance without changing the existing rendering behavior or operational workflows.

### Historical CSS structure

The V23 consolidation produced the following stylesheet organization.

| Stylesheet | Responsibility |
|---|---|
| `picus.css` | Base styles, design tokens, theme and shared components |
| `picus-buttons.css` | Shared buttons |
| `picus-motion.css` | Motion and responsive sidebar behavior |
| `picus-pages.css` | Page layouts and interface components |
| `picus-banco.css` | BANCO workflows |
| `picus-opt.css` | OPT-specific styles |
| `picus-login.css` | Login presentation |

The locally hosted Inter font retained its dedicated loading structure.

JavaScript resources were consolidated only where their loading conditions were equivalent.

The V23 asset organization is a documented historical milestone. Later V33 and V34 changes may have modified individual assets, and the current source tree remains authoritative.

### Recorded consolidation results

| Resource type | Before | After |
|---|---:|---:|
| Application CSS files | 14 | 7 |
| JavaScript files | 15 | 9 |

The CSS count excludes the dedicated font directory.

### CSS rule-order verification

The consolidation preserved the following CSSOM rule sequences in the reconstructed V23 copy.

| Interface | Rules compared |
|---|---:|
| BANCO | 854 |
| OPT | 900 |
| Personal operator | 800 |
| Login | 181 |

These counts describe the original V23 verification and must not be interpreted as current V34 stylesheet statistics.

### Consolidation utility

The historical development utility was:

```text
tools/g3-consolidate-frontend.cjs
```

The original workflow used:

```powershell
node .\tools\g3-consolidate-frontend.cjs --check
node .\tools\g3-consolidate-frontend.cjs --apply
.\mvnw.cmd clean verify
```

The utility checked the expected input resources and loading order before applying changes.

It also created an external backup of affected files.

This procedure is retained for historical traceability and is not required to run the current integrated application.

Do not reapply the historical consolidation script to V34 without checking its compatibility.

For the original consolidation report, see:

[G3-V23-CONSOLIDAMENTO.md](G3-V23-CONSOLIDAMENTO.md)

---

## 15. Frontend Evolution

The following milestones summarize the development of the G3 web interface.

| Phase | Main development focus |
|---|---|
| Walking Skeleton | Initial OPT and BANCO request pages |
| Iteration 02 integration | Extended MVC workflows and backend adapters |
| V5 | Motion and interaction improvements |
| V6–V7 | Visual refinements |
| V8 | OPT interface improvements |
| V12 | Integrated frontend and popup improvements |
| V13 | Dashboard improvements |
| V14 | BANCO interface improvements |
| V20 | Mobile and motion improvements |
| V21 | Sidebar improvements |
| V23 | Asset consolidation and accessibility improvements |
| V33 | Stable frontend checkpoint before the redesign |
| V34 | Integrated UX redesign, shared components and PICUS branding |
| V34.14.2 | Completed UI restyling and branding milestone |

The historical version documents remain useful for understanding the evolution of the interface.

They should not be treated as independent descriptions of the current application.

---

## 16. Final Integration and V34 Redesign

The final integration incorporated the functional capabilities of G1 and G2 into the web application and refined their presentation.

Relevant development areas include:

- Professional offer management.
- Provider matching usability.
- Territory directory integration.
- Quarterly OPT statistics.
- OPT offer management.
- Shared UI components.
- Consistent visual design.
- Final interface restyling.
- PICUS branding.
- Showcase demonstration data.

### Important commits

| Commit | Description |
|---|---|
| `a1dc954` | Initial OPT Thymeleaf page and test |
| `54851a8` | OPT request creation and detail pages |
| `64042b0` | BANCO request pages and processing flow |
| `5f4fd92` | Iteration 02 MVC frontend and backend integration through V12 |
| `5fb1a1c` | UI, accessibility and asset consolidation through V23 |
| `17e4c30` | Professional offers and provider matching integration |
| `e0e3a48` | Territory directory and quarterly statistics |
| `cafe412` | Unified visual design and matching usability |
| `9e1bf80` | OPT offer management interface refinements |
| `5895255` | Professional offer management interface refinements |
| `4c30b2d` | Stable V33 checkpoint before redesign |
| `6417eba` | Integrated frontend UX and shared UI components |
| `c92b7b1` | UI restyling and branding V34.14.2 |
| `c2b6d03` | Frontend update and populated Showcase database |
| `bef3698` | Login test alignment with the V34 redesign |

The final V34 frontend branch was merged into `main` through PR #3.

---

## 17. Resolution of Earlier Integration Dependencies

The original G3 integration notes identified backend dependencies that were not yet available during the corresponding development phase.

Subsequent commits addressed the principal integration areas.

| Earlier dependency | Subsequent integration evidence |
|---|---|
| Professional operator offers and remote PICUS offers | `8b35a49`, `17e4c30` |
| Complete provider matching integration | `8b35a49`, `17e4c30` |
| Published appointment version | `63440e0` |
| Historical OPT reporting eligibility | `5d9b411` |
| Incomplete imported PICUS activities | `525d464` |
| Reporting adapter validation and recipient ownership | `cf98713` |
| Integrated demonstration workflow | `8a59dfd` |
| MVC and matching regression alignment | `31cf078` |
| Territory directory and quarterly statistics interfaces | `e0e3a48` |
| Integrated frontend experience | `6417eba`, `c92b7b1` |

The previous dependency list must therefore be interpreted in its original historical context.

The current integrated baseline contains implementations addressing these areas.

Complete stakeholder acceptance and exhaustive manual validation remain separate activities.

---

## 18. Security and Form Handling

The frontend integrates with the existing Spring Security configuration.

### Authentication and authorization

- Protected application areas require authentication.
- Role-specific routes remain protected.
- Organization and operator ownership are determined on the server.
- Visibility of an action does not establish authorization to execute it.

### Form submission

State-changing forms must preserve:

- CSRF protection.
- Validated form input.
- Expected-version fields where required.
- Appropriate request and resource identifiers.
- Backend validation feedback.

### Concurrent operations

The frontend submits the actual resource version when required by the application contract.

It must not silently overwrite a resource when the backend detects a concurrent modification.

The application services remain authoritative for conflict detection and consistency.

### Sensitive data

The frontend must not expose:

- Password hashes.
- Internal authentication information.
- Database implementation details.
- Stack traces.
- Unauthorized organization or operator information.
- Personally identifiable beneficiary data.

---

## 19. Testing and Verification

G3 verification includes MVC tests and integrated application workflow tests.

Relevant test classes include:

```text
PicusLoginPageMvcTest
OptNewRequestFlowMvcTest
BancoRequestFlowMvcTest
AppointmentFlowIntegrationTest
PicusWalkingSkeletonEndToEndTest
```

These tests verify application behavior beyond visual appearance.

### Relevant verification areas

- Public login page.
- Static resource availability.
- Authentication integration.
- CSRF protection.
- Role-specific authorization.
- Request submission.
- Request details and ownership.
- BANCO processing.
- Appointment coordination.
- Published appointment versions.
- Change-request visibility.
- Integrated application workflows.

### Historical browser verification

The original V23 consolidation report recorded successful isolated browser checks involving:

- BANCO and OPT popups.
- Desktop and mobile interaction.
- Light and dark sidebar themes.

Those checks used test HTML in an isolated reconstructed environment.

They must not be interpreted as a complete browser acceptance test of the final V34 application.

### Final integrated Maven verification

On 2 December 2026, the V34 branch was verified locally using:

```powershell
.\mvnw.cmd -B clean verify
```

The obsolete login presentation assertions were corrected and the complete suite was executed again.

Final result:

```text
Tests run: 551
Failures: 0
Errors: 0
Skipped: 0

BUILD SUCCESS
```

The Spring Boot executable JAR was generated successfully.

The result represents the complete integrated project, including G1, G2, G3 and cross-module tests.

It is not a G3-only test count.

---

## 20. Running the Integrated Frontend

The web interface runs as part of the Spring Boot application.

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

### Standard integrated mode

```bash
java -jar target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar --spring.profiles.active=integrated-demo
```

### Showcase mode

For a demonstration with populated service coordination scenarios, use:

```bash
java -jar target/picus-walking-skeleton-0.1.0-SNAPSHOT.jar --spring.profiles.active=integrated-demo,showcase "--spring.datasource.url=jdbc:h2:file:./picus-showcase-v32;DB_CLOSE_ON_EXIT=FALSE"
```

The Showcase database URL must match the configured value exactly.

Open:

<http://localhost:8080/login>

### Demonstration accounts

| Username | Application context |
|---|---|
| `banco` | BANCO |
| `opt_a` | OPT A |
| `opt_b` | OPT B |
| `operator_internal` | Internal Banco operator |
| `operator_external` | External Banco operator |

For password configuration, database precautions and detailed startup instructions, see [TEAM_START.md](../TEAM_START.md).

---

## 21. Recommended Manual Acceptance Checklist

The following checklist defines a recommended validation procedure for the integrated frontend.

It is not a claim that every item has already been manually verified.

### Authentication and navigation

- [ ] Login succeeds for all configured demonstration accounts.
- [ ] Logout terminates the authenticated session.
- [ ] Role-specific navigation is displayed correctly.
- [ ] Unauthorized areas remain inaccessible.
- [ ] Organization isolation is preserved.

### BANCO workflows

- [ ] Request consultation and processing work.
- [ ] Catalog and territory interfaces are accessible.
- [ ] Compatible provider offers are visible.
- [ ] Matching results display the relevant ranking information.
- [ ] Professional and OPT offer workflows are accessible.
- [ ] Proposal and appointment actions follow backend state restrictions.
- [ ] Reporting review and export actions are available where permitted.
- [ ] OPT statistics can be consulted.

### OPT workflows

- [ ] Organization-specific requests are visible.
- [ ] A request can be submitted using an active measure.
- [ ] Offer management interfaces operate correctly.
- [ ] Proposal information is visible to the appropriate organization.
- [ ] Published appointments can be consulted.
- [ ] Permitted appointment change requests can be submitted.
- [ ] Quarterly statistics can be created or updated when eligible.

### Personal operator workflows

- [ ] Eligible operators can authenticate.
- [ ] Personal offer interfaces are accessible.
- [ ] Relevant proposals and appointments are visible.
- [ ] Quarterly reports can be prepared.
- [ ] Eligible completed activities can be imported.
- [ ] Reports can be submitted and exported where permitted.

### Visual and responsive verification

- [ ] Desktop layouts remain usable.
- [ ] Mobile layouts remain usable.
- [ ] Navigation and sidebar behavior are consistent.
- [ ] Dialogs and popups behave correctly.
- [ ] Validation messages are readable.
- [ ] Keyboard navigation is usable.
- [ ] Interactive elements have appropriate accessible names.
- [ ] Theme behavior remains consistent where supported.
- [ ] No required frontend resources fail to load.

---

## 22. Development Workflow

The original G3 work progressed through dedicated frontend and integration branches.

Relevant references include:

```text
feature/mvp-web-e2e
integration/g3-g1-g2
integration/g3-iteration-2-local
feature/g3-frontend-finalization
integration/iteration-2-final
feature/frontend-v34-redesign
```

The final integrated V34 milestone is now part of `main`.

Future frontend development should:

1. Update the local `main` branch.
2. Create a dedicated feature branch.
3. Preserve public G1 and G2 contracts.
4. Implement and verify the frontend changes.
5. Update relevant MVC tests when intentional presentation changes require it.
6. Run the complete Maven verification.
7. Perform targeted browser smoke tests.
8. Review the intended changes.
9. Open a pull request targeting `main`.
10. Merge after the required reviews and CI checks.

Local runtime database modifications must not be included in unrelated frontend commits.

---

## 23. Continuous Integration

The project uses the GitHub Actions workflow:

```text
PICUS Maven CI
```

The workflow executes on:

- Pushes to `main`.
- Pushes to `integration/**`.
- Pull requests targeting `main`.

Its execution environment includes:

- Ubuntu.
- Temurin Java 21.
- Maven dependency caching.

Verification command:

```bash
./mvnw -B clean verify
```

Frontend changes can affect MVC regression tests even when the underlying application services are unchanged.

Intentional presentation changes must be reflected in the relevant assertions without disabling security or functional verification.

---

## 24. Remaining Validation and Production Preparation

The integrated frontend provides the academic presentation and interaction layer for the implemented PICUS capabilities.

Further validation includes:

- Complete browser acceptance testing across all supported roles.
- Additional desktop and mobile compatibility checks.
- Formal accessibility assessment.
- Stakeholder confirmation of the user experience.
- Validation against official reporting templates.
- Production operational and deployment requirements.
- Review of frontend behavior with production organization and catalog data.

These activities are distinct from the original frontend integration dependencies that have already received implementation work.

The V34 milestone is an integrated and locally verified academic implementation.

It does not independently establish production readiness.

---

## 25. Historical Frontend Documentation

The following documents preserve the progressive development of the G3 interface.

### Integration and workflow notes

- [G3 Step 09.06](G3-STEP-09-06.md)
- [G3 Step 09.08](G3-STEP-09-08.md)
- [G3 Step 09.09](G3-STEP-09-09.md)
- [G3 Step 9.10 — Reporting](G3-STEP-9.10-REPORTING.md)
- [G3 Step 9.11A — Integration](G3-STEP-9.11A-INTEGRATION.md)
- [G3 Step 9.11B — Integration](G3-STEP-9.11B-INTEGRATION.md)

### Visual development notes

- [G3 Motion V5](G3-MOTION-V5.md)
- [G3 Visual V6](G3-VISUAL-V6.md)
- [G3 Visual V7](G3-VISUAL-V7.md)
- [G3 OPT V8](G3-OPT-V8.md)
- [G3 V12 — Popup](G3-V12-POPUP.md)
- [G3 V13 — Dashboard](G3-V13-DASHBOARD.md)
- [G3 V14 — BANCO](G3-V14-BANCO.md)
- [G3 V20 — Mobile and Motion](G3-V20-MOBILE-MOTION.md)
- [G3 V21 — Sidebar](G3-V21-SIDEBAR.md)
- [G3 V23 — Consolidation](G3-V23-CONSOLIDAMENTO.md)

Historical documentation may describe intermediate functionality, earlier asset configurations or integration work that has since been superseded.

The current source code and this integration document should be used as the primary technical references for the integrated V34 baseline.

---

## Related Documentation

- [Project overview](../README.md)
- [Team setup and demonstration guide](../TEAM_START.md)
- [G1 integration contracts](G1-INTEGRATION.md)
- [G2 integration contracts](G2-INTEGRATION.md)
- [G2 iteration 02 final report](G2-ITERATION-02-FINAL.md)

---

**Project:** PICUS — Banco Alimentare Campania\
**Group:** G3 — Frontend and Web Integration\
**Iteration:** 02\
**Frontend milestone:** V34.14.2\
**Integration commit:** `a805edc`\
**Status:** Integrated and locally verified