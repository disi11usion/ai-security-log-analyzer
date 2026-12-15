"""Replay datasets/logs samples over HTTP and compare fixed-rule alerts with the manifest.

Run against a packaged backend connected to an EMPTY test database. Each sample is sent in
chronological 100-line batches with a deterministic Idempotency-Key, so a rerun returns the
same batches instead of duplicating events.
"""

import argparse
import hashlib
import json
from pathlib import Path
import uuid
from urllib.parse import urlencode

from auth_test_client import TestSession

ROOT = Path(__file__).resolve().parents[2] / 'datasets' / 'logs'
FIXED_RULES = {'RULE-SSH-001', 'RULE-HTTP-001', 'RULE-HTTP-002'}

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--port', type=int, default=8080)
parser.add_argument('--only', help='replay only this sample id')
args = parser.parse_args()

manifest = json.loads((ROOT / 'manifest.json').read_text(encoding='utf-8'))
client = TestSession(args.port)
client.login()


def batches(lines, size=100):
    for start in range(0, len(lines), size):
        yield start // size, lines[start:start + size]


def replay(sample):
    data = (ROOT / sample['file']).read_bytes()
    assert hashlib.sha256(data).hexdigest() == sample['sha256'], f"{sample['file']} hash changed"
    lines = data.decode('utf-8').splitlines()
    assert len(lines) == sample['lines']
    query = ('?' + urlencode(sample['query'])) if sample['query'] else ''
    path = f"/api/v1/demo/sources/{sample['sourceKey']}/{sample['endpoint']}{query}"
    totals = {'accepted': 0, 'rejected': 0, 'duplicate': 0, 'counted': 0, 'tooLate': 0, 'futureEvents': 0}
    for index, chunk in batches(lines):
        key = str(uuid.uuid5(uuid.NAMESPACE_URL, f"{sample['id']}/{sample['sha256']}/{index}"))
        _, body = client.expect(path, 200, data='\n'.join(chunk).encode('utf-8'),
                                headers={'Content-Type': 'text/plain', 'Idempotency-Key': key})
        receipt = client.detected(json.loads(body))
        for name in totals:
            totals[name] += receipt.get(name) or 0
    return totals


def alerts_by_source():
    _, body = client.expect('/api/v1/demo/alerts', 200)
    found = {}
    for alert in json.loads(body):
        if alert['ruleCode'] in FIXED_RULES:
            key = (alert['sourceKey'], alert['ruleCode'])
            start = alert['windowStart'].replace('+00:00', 'Z')
            found.setdefault(key, []).append([alert['sourceIp'], start, alert['hitCount']])
    return found


results = {}
for sample in manifest['samples']:
    if args.only and sample['id'] != args.only:
        continue
    totals = replay(sample)
    expected = sample['expected']
    assert totals['accepted'] == expected['accepted'], (sample['id'], totals)
    assert totals['rejected'] == expected['rejected'], (sample['id'], totals)
    assert totals['tooLate'] == 0 and totals['futureEvents'] == 0, (sample['id'], totals)
    results[sample['id']] = totals

found = alerts_by_source()
for sample in manifest['samples']:
    if sample['id'] not in results:
        continue
    for rule in FIXED_RULES:
        want = sorted(sample['expected']['alerts'].get(rule, []))
        got = sorted(found.get((sample['sourceKey'], rule), []))
        assert got == want, (sample['id'], rule, got, want)
    results[sample['id']]['fixedAlerts'] = sum(len(v) for v in sample['expected']['alerts'].values())

print(json.dumps(results, indent=2))
print('public log samples: OK')
