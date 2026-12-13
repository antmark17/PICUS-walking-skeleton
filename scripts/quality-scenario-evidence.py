#!/usr/bin/env python3
"""Inventory related Maven suites; never infer scenario compliance from suite success."""
from pathlib import Path
import argparse
import subprocess
import xml.etree.ElementTree as ET
from collections import defaultdict

# Candidate suites identified on baseline V34. Review this mapping on the final version.
SCENARIOS = {
    'QS-SEC-01': ['requests.application.RequestOwnershipIntegrationTest', 'requests.application.RequestReadIntegrationTest', 'integration.OptHistoricalEligibilityIntegrationTest', 'requests.web.PicusWalkingSkeletonEndToEndTest'],
    'QS-SEC-02': ['identity.infrastructure.AuthorizationSecurityTest', 'identity.infrastructure.IdentityWebSecurityIntegrationTest', 'catalog.application.CatalogIntegrationTest'],
    'QS-PRI-01': ['requests.web.OptNewRequestFlowMvcTest', 'requests.domain.ServiceRequestTest'],
    'QS-PRI-02': ['reporting.web.ReportingMvcFlowTest', 'integration.ReportingOwnershipIntegrationTest'],
    'QS-USA-01': ['requests.web.OptNewRequestFlowMvcTest', 'requests.web.PicusWalkingSkeletonEndToEndTest'],
    'QS-PER-01': ['requests.application.RequestReadIntegrationTest', 'requests.web.OptRequestControllerTest'],
    'QS-PER-02': ['matching.domain.ProviderRankingPolicyTest', 'matching.application.MatchingOptIntegrationTest'],
    'QS-AVA-01': ['identity.application.OperatorPersistenceRestartTest', 'reporting.infrastructure.persistence.QuarterlyReportRestartTest', 'requests.application.RequestLifecycleAtomicityTest', 'requests.application.RequestLifecycleConcurrencyTest'],
    'QS-MOD-01': ['catalog.application.CatalogIntegrationTest', 'catalog.infrastructure.MeasureActivationHistoryIntegrationTest', 'integration.OptHistoricalEligibilityIntegrationTest'],
    'QS-MOD-02': ['matching.domain.ProviderRankingPolicyTest', 'matching.application.MatchingOptIntegrationTest'],
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=Path(__file__).resolve().parents[1], help='Root of PICUS checkout')
    args = parser.parse_args()
    root = args.root.resolve()
    if not (root / 'pom.xml').is_file():
        parser.error('Root PICUS non valida: pom.xml assente')
    reports = sorted(p for directory in ('surefire-reports', 'failsafe-reports')
                     for p in (root / 'target' / directory).glob('TEST-*.xml'))
    results = defaultdict(list)
    for path in reports:
        doc = ET.parse(path).getroot()
        for suite in ([doc] if doc.tag == 'testsuite' else doc.findall('testsuite')):
            name = suite.attrib['name']
            n, f, e, s = (int(suite.attrib.get(k, 0)) for k in ('tests', 'failures', 'errors', 'skipped'))
            if min(n, f, e, s) < 0 or f + e + s > n:
                raise ValueError(f'Conteggi incoerenti: {path}')
            results[name].append((path.relative_to(root).as_posix(), n, f, e, s))
    try:
        commit = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=root, text=True, stderr=subprocess.DEVNULL).strip()
    except (OSError, subprocess.CalledProcessError):
        commit = 'non disponibile'
    lines = ['# PICUS - Inventario delle evidenze per gli scenari di qualità', '',
             f'Checkout corrente: `{commit}`. Report XML trovati: {len(reports)}.', '',
             'Usare report appena prodotti con `clean verify` sul commit da presentare. Il checkout corrente, da solo, non certifica la provenienza dei report.', '',
             'La mappa elenca suite correlate, non misurazioni delle soglie. Una suite può comparire in più scenari: non sommare i conteggi. Le nuove suite vanno mappate dopo esame dei sorgenti. Gli esiti degli scenari restano da determinare con il protocollo dedicato.', '']
    for scenario, suites in SCENARIOS.items():
        lines += [f'## {scenario}', '', '| Suite correlata | Superati / riportati | Fallimenti | Errori | Saltati | Report |', '|---|---:|---:|---:|---:|---|']
        for suffix in suites:
            fqcn = 'it.picus.' + suffix
            entries = results.get(fqcn, [])
            if not entries:
                lines.append(f'| `{fqcn}` | Non disponibile | - | - | - | Report assente |')
                continue
            for report, n, f, e, s in entries:
                lines.append(f'| `{fqcn}` | {n-f-e-s}/{n} | {f} | {e} | {s} | `{report}` |')
        lines += ['', 'Esito scenario: da determinare mediante misurazione completa.', '']
    out = root / 'target/quality-scenarios-evidence.md'
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text('\n'.join(lines) + '\n', encoding='utf-8')
    print(f'Inventario scritto in {out}')
    print(f'Report XML: {len(reports)}; scenari: {len(SCENARIOS)}')
    if not reports:
        print('ATTENZIONE: nessuna evidenza Maven disponibile; eseguire clean verify.')
    print('Nessuna soglia dichiarata raggiunta automaticamente.')


if __name__ == '__main__':
    main()
