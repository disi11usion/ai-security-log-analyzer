#!/usr/bin/env bash
# Run from the repository root after packaging. Only public vulnerability databases are downloaded.
set -euo pipefail
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir "$work/java" "$work/bun"
cp backend/target/*.jar "$work/java/"
cp frontend/{bun.lock,package.json} "$work/bun/"
flags=(--disable-telemetry --no-progress --offline-scan --scanners vuln --list-all-pkgs --format json)
trivy rootfs "${flags[@]}" --output "$work/jar.json" "$work/java"
trivy fs "${flags[@]}" --include-dev-deps --output "$work/bun.json" "$work/bun"
python3 - "$work" <<'PY'
import json
from pathlib import Path
import sys

for kind in ('jar', 'bun'):
    data = json.loads((Path(sys.argv[1]) / f'{kind}.json').read_text())
    results = [r for r in data.get('Results', []) if r['Type'] == kind]
    packages = sum(len(r.get('Packages', [])) for r in results)
    if not packages:
        raise SystemExit(f'No {kind} packages identified; scan incomplete')
    findings = [v for r in results for v in r.get('Vulnerabilities', [])]
    print(f'{kind}: {packages} packages, {len(findings)} findings')
    for issue in findings:
        print(issue['Severity'], issue['VulnerabilityID'], issue['PkgName'], issue['InstalledVersion'])
PY
