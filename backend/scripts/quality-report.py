"""Report-only ENG-002 evidence from the compiled classes and Maven test run."""

from pathlib import Path
import re
import subprocess
import xml.etree.ElementTree as ET

target = Path(__file__).resolve().parents[1] / 'target'
reports = target / 'quality'
reports.mkdir(exist_ok=True)

# Keep per-test outcomes without JVM properties, captured streams, failure messages or stack traces.
for source in (target / 'surefire-reports').glob('TEST-*.xml'):
    suite = ET.parse(source).getroot()
    for item in list(suite):
        if item.tag != 'testcase':
            suite.remove(item)
            continue
        for child in list(item):
            if child.tag in ('failure', 'error', 'skipped'):
                child.clear()
            else:
                item.remove(child)
    ET.ElementTree(suite).write(reports / source.name, encoding='utf-8', xml_declaration=True)

coverage = ET.parse(target / 'site/jacoco/jacoco.xml')
for metric in ('LINE', 'BRANCH'):
    counter = coverage.find(f"counter[@type='{metric}']")
    covered = int(counter.get('covered'))
    total = covered + int(counter.get('missed'))
    rate = f'{covered / total:.2%}' if total else 'N/A'
    print(f'JUnit {metric}: {covered}/{total} ({rate})')

dependencies = subprocess.check_output(
    ['jdeps', '-verbose:package', '-filter:none', target / 'classes'], text=True, timeout=45)
package = r'com\.aisecurityloganalyzer\.(\w+)[\w.]*'
edges = set(re.findall(rf'{package}\s+->\s+{package}', dependencies))
if not edges:
    raise RuntimeError('No application packages found by jdeps')
for source, destination in sorted(edges):
    if source == destination:
        continue
    review = source == 'common' or (source in ('log', 'detection') and destination == 'analysis')
    print(f'{source} -> {destination}' + (' [REVIEW]' if review else ''))
