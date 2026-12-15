"""Convert selected MITRE ATT&CK Enterprise techniques from pinned STIX 2.1 data to Markdown.

Usage (the STIX bundle is downloaded separately and verified by SHA-256):

    python3 -I datasets/knowledge/tools/convert_attack.py ENTERPRISE_JSON OUTPUT_DIR

The output keeps MITRE's original prose for technique descriptions, mitigation
relationships, detection strategies and analytics. Procedure examples ("uses"
relationships) and Windows/macOS-only analytics are omitted to keep the corpus
focused on the project's Linux SSH, Nginx and JSON application logs.
"""

from hashlib import sha256
from pathlib import Path
import json
import re
import sys

ATTACK_COMMIT = 'a8db2f52eb933c9c99060c123e088b3326d3a607'
ATTACK_VERSION = '20.1'
BUNDLE_SHA256 = '539a843a7b53ed9749740b2123dddae3726b1a4831841c32aca740b011b910b5'
BUNDLE_PATH = 'enterprise-attack/enterprise-attack-20.1.json'
KEPT_PLATFORMS = {'Linux', 'Network Devices', 'Containers', 'IaaS', 'PRE', 'ESXi', 'Identity Provider'}
LICENSE_NOTICE = ('© 2026 The MITRE Corporation. This work is reproduced and distributed with the permission of '
                  'The MITRE Corporation. MITRE ATT&CK and ATT&CK are registered trademarks of The MITRE Corporation. '
                  'Licensed under the ATT&CK Terms of Use reproduced in LICENSE.txt in this directory.')

DOCUMENTS = [
    ('t1110-brute-force.md', 'STD-ATTACK-001', 'MITRE ATT&CK T1110: Brute Force and sub-techniques',
     ['T1110', 'T1110.001', 'T1110.002', 'T1110.003', 'T1110.004']),
    ('t1078-valid-accounts.md', 'STD-ATTACK-002', 'MITRE ATT&CK T1078: Valid Accounts and related sub-techniques',
     ['T1078', 'T1078.001', 'T1078.003']),
    ('remote-access-ssh.md', 'STD-ATTACK-003', 'MITRE ATT&CK remote access: SSH and External Remote Services',
     ['T1021', 'T1021.004', 'T1133']),
    ('web-scanning-and-exploitation.md', 'STD-ATTACK-004',
     'MITRE ATT&CK web reconnaissance and public-facing application exploitation',
     ['T1595', 'T1595.002', 'T1595.003', 'T1190']),
    ('denial-of-service.md', 'STD-ATTACK-005', 'MITRE ATT&CK network and endpoint denial of service',
     ['T1498', 'T1498.001', 'T1499', 'T1499.002', 'T1499.003']),
]


def external_id(obj):
    return next((r['external_id'] for r in obj.get('external_references', [])
                 if r.get('source_name') == 'mitre-attack' and 'external_id' in r), None)


def external_url(obj):
    return next((r['url'] for r in obj.get('external_references', []) if r.get('source_name') == 'mitre-attack'), None)


def clean(text, refs):
    """Replace (Citation: X) markers with numbered references collected per document."""
    def cite(match):
        name = match.group(1).strip()
        if name not in refs:
            refs[name] = len(refs) + 1
        return f'[{refs[name]}]'
    text = re.sub(r'\(Citation: ([^)]+)\)', cite, text or '')
    text = re.sub(r'\]\(/(techniques|tactics|mitigations|software|groups|datasources|detectionstrategies)/',
                  r'](https://attack.mitre.org/\1/', text)
    text = re.sub(r'<code>(.*?)</code>', r'`\1`', text)
    return text.replace('\r\n', '\n').strip()


def active(obj):
    return not obj.get('revoked') and not obj.get('x_mitre_deprecated')


def main():
    bundle_path, output = Path(sys.argv[1]), Path(sys.argv[2])
    data = bundle_path.read_bytes()
    if sha256(data).hexdigest() != BUNDLE_SHA256:
        sys.exit('STIX bundle hash mismatch')
    objects = [o for o in json.loads(data)['objects']]
    by_id = {o['id']: o for o in objects}
    techniques = {external_id(o): o for o in objects if o['type'] == 'attack-pattern' and active(o)}
    relations = [o for o in objects if o['type'] == 'relationship' and active(o)]
    citations = {}
    for o in objects:
        for ref in o.get('external_references', []):
            if ref.get('source_name') and ref.get('description') and ref['source_name'] != 'mitre-attack':
                citations.setdefault(ref['source_name'], (ref['description'], ref.get('url')))
    output.mkdir(parents=True, exist_ok=True)
    for filename, source_id, title, ids in DOCUMENTS:
        refs = {}
        lines = [f'# {title}', '',
                 f'> Project provenance — {source_id}. Source: MITRE ATT&CK Enterprise v{ATTACK_VERSION} STIX 2.1 data, '
                 f'https://github.com/mitre-attack/attack-stix-data/blob/{ATTACK_COMMIT}/{BUNDLE_PATH} '
                 f'(SHA-256 {BUNDLE_SHA256}). {LICENSE_NOTICE} MITRE prose is reproduced without rewording; '
                 'headings, reference numbering and link targets were adapted, procedure examples were omitted, and only '
                 'analytics for Linux, network, container, cloud, identity-provider or pre-compromise platforms are included.',
                 '']
        for tid in ids:
            technique = techniques[tid]
            tactics = ', '.join(p['phase_name'] for p in technique.get('kill_chain_phases', []))
            lines += [f"## {tid}: {technique['name']}", '',
                      f"- ATT&CK page: {external_url(technique)}",
                      f"- Tactics: {tactics}",
                      f"- Platforms: {', '.join(technique.get('x_mitre_platforms', []))}",
                      f"- Object version: {technique.get('x_mitre_version')} · modified {technique['modified'][:10]}",
                      '', '### Description', '', clean(technique.get('description'), refs), '']
            mitigations = list((by_id[r["source_ref"]], r) for r in relations
                                 if r['relationship_type'] == 'mitigates' and r['target_ref'] == technique['id']
                                 and active(by_id[r['source_ref']]))
            if mitigations:
                lines += ['### Mitigations', '']
                for mitigation, relation in sorted(mitigations, key=lambda pair: external_id(pair[0])):
                    lines += [f"#### {external_id(mitigation)}: {mitigation['name']}", '',
                              clean(relation.get('description'), refs), '']
            strategies = [by_id[r['source_ref']] for r in relations
                          if r['relationship_type'] == 'detects' and r['target_ref'] == technique['id']
                          and active(by_id[r['source_ref']])]
            for strategy in sorted(strategies, key=external_id):
                analytics = [by_id[a] for a in strategy.get('x_mitre_analytic_refs', []) if a in by_id]
                analytics = [a for a in analytics if active(a) and KEPT_PLATFORMS & set(a.get('x_mitre_platforms', []))]
                lines += [f"### Detection strategy {external_id(strategy)}: {strategy['name']}", '',
                          f"- ATT&CK page: {external_url(strategy)}", '']
                if not analytics:
                    lines += ['No analytic for the platforms kept in this project edition.', '']
                for analytic in sorted(analytics, key=external_id):
                    lines += [f"#### {external_id(analytic)} ({', '.join(analytic.get('x_mitre_platforms', []))})", '',
                              clean(analytic.get('description'), refs), '']
                    sources = analytic.get('x_mitre_log_source_references', [])
                    if sources:
                        lines += ['Log sources:', '']
                        for source in sources:
                            component = by_id.get(source.get('x_mitre_data_component_ref'), {}).get('name', 'Unknown')
                            lines.append(f"- {component}: `{source.get('name')}` — `{source.get('channel')}`")
                        lines.append('')
                    tunables = analytic.get('x_mitre_mutable_elements', [])
                    if tunables:
                        lines += ['Tunable elements:', '']
                        lines += [f"- `{e['field']}`: {clean(e.get('description'), refs)}" for e in tunables]
                        lines.append('')
        lines += ['## References', '']
        for name, number in refs.items():
            description, url = citations.get(name, (name, None))
            lines.append(f"{number}. {description}" + (f" {url}" if url else ''))
        lines += ['', '## Project provenance', '',
                  f'{source_id} · The MITRE Corporation. {LICENSE_NOTICE}', '']
        text = re.sub(r'\n{3,}', '\n\n', '\n'.join(lines))
        (output / filename).write_text(text, encoding='utf-8')
        print(filename, len(text.encode()), len(text))


if __name__ == '__main__':
    main()
