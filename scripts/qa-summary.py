#!/usr/bin/env python3
"""Summarize Maven test executions and JaCoCo coverage without extra dependencies."""
from collections import defaultdict
from pathlib import Path
import os
import re
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
# Baseline V34: classification by suite, based on annotations and targeted source review.
# Add reviewed fully qualified class names here (including new E2E suites).
OVERRIDES = {
    'it.picus.catalog.application.MeasureValidityServiceTest': "Unitari",
    'it.picus.catalog.domain.MeasureTest': "Unitari",
    'it.picus.identity.api.AuthenticatedActorTest': "Unitari",
    'it.picus.identity.infrastructure.DemoUserDetailsServiceTest': "Unitari",
    'it.picus.identity.infrastructure.OperatorActorProviderTest': "Unitari",
    'it.picus.identity.infrastructure.SpringSecurityActorProviderTest': "Unitari",
    'it.picus.integration.IntegratedRecipientTest': "Unitari",
    'it.picus.integration.OptMeasureEligibilityAdapterTest': "Unitari",
    'it.picus.integration.ReportingIntegrationConfigurationTest': "Unitari",
    'it.picus.matching.application.MatchingServiceContractTest': "Unitari",
    'it.picus.matching.domain.ProviderRankingPolicyTest': "Unitari",
    'it.picus.operators.domain.OperatorTest': "Unitari",
    'it.picus.organizations.infrastructure.InMemoryOrganizationLookupTest': "Unitari",
    'it.picus.organizations.infrastructure.OrganizationLookupContractTest': "Unitari",
    'it.picus.providers.application.OptOfferHistoricalEligibilityServiceTest': "Unitari",
    'it.picus.providers.application.ProviderOfferDependencyTest': "Unitari",
    'it.picus.providers.domain.AvailabilityRulesTest': "Unitari",
    'it.picus.reporting.api.OptStatisticsApiContractTest': "Unitari",
    'it.picus.reporting.api.ReportingApiContractTest': "Unitari",
    'it.picus.reporting.domain.BeneficiaryStatisticsTest': "Unitari",
    'it.picus.reporting.domain.OptMeasureStatisticsTest': "Unitari",
    'it.picus.reporting.domain.QuarterlyReportTest': "Unitari",
    'it.picus.reporting.domain.QuarterlyReportWorkflowTest': "Unitari",
    'it.picus.reporting.domain.ReportActivityTest': "Unitari",
    'it.picus.reporting.domain.ReportingPeriodTest': "Unitari",
    'it.picus.reporting.web.ReportFormsTest': "Unitari",
    'it.picus.requests.application.RequestServiceTest': "Unitari",
    'it.picus.requests.domain.AppointmentRulesTest': "Unitari",
    'it.picus.requests.domain.ServiceRequestTest': "Unitari",
    'it.picus.requests.web.AppointmentFormFeedbackTest': "Unitari",
    'it.picus.requests.web.BancoAppointmentsPresentationTest': "Unitari",
    'it.picus.requests.web.OptFormsTest': "Unitari",
    'it.picus.requests.web.OptRequestControllerTest': "Unitari",
    'it.picus.requests.web.OptStatisticsPresentationTest': "Unitari",
    'it.picus.web.AccountDisplayConfigurationTest': "Unitari",
    'it.picus.web.DashboardControllerTest': "Unitari",
    'it.picus.web.PicusUiTest': "Unitari",
    "it.picus.requests.web.PicusWalkingSkeletonEndToEndTest": "E2E applicativi",
}
KINDS = ("Unitari", "Integrazione", "E2E applicativi", "Da classificare")
INTEGRATION = re.compile(r"\b(?:SpringBootTest|DataJpaTest|WebMvcTest|SpringJUnitConfig|ContextConfiguration|SpringApplicationBuilder|ApplicationContextRunner|MockMvc|MockitoBean|MockBean|JdbcTemplate)\b")


def classify(name):
    outer = name.split("$", 1)[0]
    path = ROOT / "src/test/java" / (outer.replace(".", "/") + ".java")
    if not path.is_file():
        return "Da classificare"
    source = path.read_text(encoding="utf-8")
    # Remove comments before matching framework identifiers.
    source = re.sub(r"/\*.*?\*/|//[^\n]*", "", source, flags=re.S)
    override = OVERRIDES.get(name, OVERRIDES.get(outer))
    # Do not silently retain a unit classification if the suite gains integration machinery.
    if override == "Unitari" and INTEGRATION.search(source):
        return "Da classificare"
    if override:
        return override
    if INTEGRATION.search(source):
        return "Integrazione"
    if re.search(r"@ExtendWith\s*\(\s*MockitoExtension\.class\s*\)", source):
        return "Unitari"
    return "Da classificare"


def main():
    counts = defaultdict(lambda: [0, 0, 0, 0])
    unknown = set()
    reports = sorted(p for directory in ("surefire-reports", "failsafe-reports")
                     for p in (ROOT / "target" / directory).glob("TEST-*.xml"))
    for path in reports:
        root = ET.parse(path).getroot()
        for suite in ([root] if root.tag == "testsuite" else root.findall("testsuite")):
            name = suite.attrib.get("name", path.stem)
            kind = classify(name)
            if kind == "Da classificare":
                unknown.add(name)
            for i, key in enumerate(("tests", "failures", "errors", "skipped")):
                counts[kind][i] += int(suite.attrib.get(key, 0))
    total = [sum(counts[k][i] for k in KINDS) for i in range(4)]
    lines = ["# PICUS – Quality Assurance", "", 
             f"Commit: `{os.environ.get('GITHUB_SHA', 'esecuzione locale')}`", "",
             "| Tipologia | Superati | Eseguiti* | Fallimenti | Errori | Saltati |",
             "|---|---:|---:|---:|---:|---:|"]
    for kind in (*KINDS, "Totale"):
        n, f, e, s = total if kind == "Totale" else counts[kind]
        lines.append(f"| {kind} | {n-f-e-s} | {n} | {f} | {e} | {s} |")
    lines += ["", "*Casi riportati da Maven, inclusi i saltati; classificazione per suite.",
              "E2E applicativi: MockMvc, non browser reale. Nuove suite ambigue richiedono revisione.", "",
              "## Copertura JaCoCo (codice Java)", ""]
    coverage = ROOT / "target/site/jacoco/jacoco.xml"
    if coverage.is_file():
        counters = {c.attrib['type']: c.attrib for c in ET.parse(coverage).getroot().findall('counter')}
        for key, label in (("LINE", "Line coverage"), ("BRANCH", "Branch coverage"), ("INSTRUCTION", "Instruction coverage")):
            if key in counters:
                c = counters[key]
                hit = int(c['covered']); n = hit + int(c['missed'])
                value = f"{100*hit/n:.2f}% ({hit}/{n})" if n else "Non applicabile"
                lines.append(f"- {label}: **{value}**")
            else:
                lines.append(f"- {label}: Non misurata")
    else:
        lines.append("Non misurata: report JaCoCo assente.")
    lines += ["", "Soglia di coverage: non configurata come vincolo Maven."]
    if not reports:
        lines += ["", "**Nessun report di test disponibile: verifica non documentata.**"]
    if unknown:
        lines += ["", "## Suite da classificare", ""] + [f"- `{name}`" for name in sorted(unknown)]
    summary = "\n".join(lines) + "\n"
    out = ROOT / "target/qa-summary.md"
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(summary, encoding="utf-8")
    if os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as f:
            f.write(summary)
    print(summary)


if __name__ == "__main__":
    main()
