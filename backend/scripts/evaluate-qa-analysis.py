"""Check deterministic analysis behavior on an isolated synthetic fixture database."""

import argparse
import base64
from collections import Counter
import json
from pathlib import Path
import re
import subprocess
from time import monotonic, sleep
from uuid import UUID, uuid4

from auth_test_client import TestSession

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--port', type=int, required=True)
parser.add_argument('--database', required=True)
parser.add_argument('--output', type=Path, required=True)
args = parser.parse_args()
if not re.fullmatch(r'auth_test_qa_analysis_[a-z0-9_]+', args.database):
    parser.error('Use an empty auth_test_qa_analysis_… database')
fixtures = Path(__file__).resolve().parents[2] / 'datasets/evaluation/security-analysis/qa-001.json'
client = TestSession(args.port)
client.login()
cookie = UUID(base64.b64decode(client.session_cookie(), validate=True).decode())
verified = subprocess.check_output(['psql', '-XqAt', '--dbname', args.database], text=True, input=
    f"SELECT EXISTS (SELECT 1 FROM spring_session WHERE session_id = '{cookie}') AND NOT EXISTS (SELECT 1 FROM security_alert);")
assert verified.strip() == 't'


def get(path, status=200, **kwargs):
    _, raw = client.expect('/api/v1' + path, status, **kwargs)
    return client.detected(json.loads(raw))


def wait(alert_id):
    result = get(f'/alerts/{alert_id}/analyses', 202, method='POST', headers={'Idempotency-Key': str(uuid4())})
    until = monotonic() + 12
    while monotonic() < until:
        detail = get(f"/analyses/{result['id']}")
        if detail['summary']['status'] not in ('PENDING', 'RUNNING'):
            return detail
        sleep(.15)
    raise AssertionError('Analysis did not finish')


def coverage(records, full):
    def strata(values):
        return {(x['eventTime'][14:16], (x.get('httpStatus') or 0) // 100) for x in values}
    return len(strata(records)) / len(strata(full))


def grouped_sample(full, stratum):
    buckets = {}
    for row in full:
        buckets.setdefault(stratum(row), []).append(row)
    selected = []
    for depth in range(max(map(len, buckets.values()))):
        selected.extend(bucket[depth] for bucket in buckets.values() if len(bucket) > depth)
        if len(selected) >= 20:
            break
    return selected[:20]


results = []
for fixture in json.loads(fixtures.read_text())['scenarios']:
    mode = fixture['kind']
    if mode == 'contract':
        results.append({'id': fixture['id'], 'status': 'SEE_REGRESSION', 'test': fixture['test']})
        continue
    source = fixture['id'].lower()
    n = fixture['events']
    moments = [(i % 5 if fixture.get('spread') else 0, i % 59) for i in range(n)]
    if mode == 'ssh':
        events = [{'sourceIp':'192.0.2.172','externalEventId':f'fixture-untrusted-{i}',
                   'eventTime':f'2026-12-09T03:{m:02d}:{s:02d}Z'} for i,(m,s) in enumerate(moments)]
        endpoint = f'/demo/sources/{source}/ssh-failures'
        parts = [events[:5],events[5:]] if fixture.get('late') else [events]
        for part in parts:
            get(endpoint, data=json.dumps({'events':part}).encode(), headers={'Content-Type':'application/json'})
        if fixture.get('replay'):
            replay = get(endpoint, data=json.dumps({'events':events}).encode(), headers={'Content-Type':'application/json'})
            assert replay['duplicate'] == n
    else:
        statuses = fixture['statusCodes']
        lines = [f'192.0.2.173 - fixture-untrusted [09/Dec/2026:03:{m:02d}:{s:02d} +0000] '
                 f'"GET /fixture-untrusted?key=fixture-untrusted HTTP/1.1" {statuses[i % len(statuses)]} 42 "-" "-"'
                 for i,(m,s) in enumerate(moments)]
        for i in range(0,len(lines),90):
            get(f'/demo/sources/{source}/nginx-text', data='\n'.join(lines[i:i+90]).encode(), headers={'Content-Type':'text/plain'})
    alerts = [row for row in get('/demo/alerts') if row['sourceKey'] == source]
    if not fixture['expectedRule']:
        assert not alerts, (fixture, alerts)
        results.append({'id':fixture['id'],'status':'PASS','assertions':['below threshold']})
        continue
    match, = alerts
    assert match['ruleCode'] == fixture['expectedRule'] and match['hitCount'] == n, (fixture, match)
    first, second = wait(match['id']), wait(match['id'])
    assert first['summary']['status'] == 'SUCCEEDED', first
    assert first['summary']['evidenceFingerprint'] == second['summary']['evidenceFingerprint']
    assert first['evidence'] == second['evidence']
    assert first['result']['citations'] == [] and first['result']['retrievalOutcome'] == 'NO_ACTIVE_INDEX'
    assert 'fixture-untrusted' not in json.dumps(first) and '192.0.2.' not in json.dumps(first)
    evidence = first['evidence']
    claim = first['result']['output']['claims']
    assert claim['observed']['observedEvents'] == n and claim['observed']['sampleSize'] == min(n,20)
    assert claim['hypothesis']['status'] == fixture['requiredUncertainty']
    assert evidence['statistics']['observedCount'] == n
    assert sum(evidence['statistics']['minuteCounts'].values()) == n
    all_events = get(f"/demo/alerts/{match['id']}?size=200")['evidence']
    by_id = {row['id']:row for row in all_events}
    selected = [by_id[row['logId']] for row in evidence['events']]
    assert len({row['id'] for row in selected}) == min(n,20)
    assert selected[0]['id'] == all_events[0]['id'] and selected[-1]['id'] == all_events[-1]['id']
    assert evidence['statistics']['statusCounts'] == dict(Counter(str(row['httpStatus']) for row in all_events if 'httpStatus' in row))
    strategies = {
      'first20': all_events[:20], 'headTail': all_events if n <= 20 else all_events[:10] + all_events[-10:],
      'timeOnly': grouped_sample(all_events, lambda row: row['eventTime'][14:16]),
      'statusOnly': grouped_sample(all_events, lambda row: (row.get('httpStatus') or 0) // 100),
      'timeStatus': selected,
    }
    results.append({'id':fixture['id'],'status':'PASS','count':n,'sample':len(selected),
                    'strataCoverage':{key:round(coverage(rows,all_events),4) for key,rows in strategies.items()}})
passed = sum(row['status']=='PASS' for row in results)
args.output.write_text(json.dumps({'fixtureCount':len(results),'executed':passed,'status':'PASS',
                                   'llmQuality':'NOT RUN','fixtures':results},ensure_ascii=False,indent=2)+'\n',encoding='utf-8')
print(f'PASS: {passed} synthetic fixture scenarios; five additional cases reference named regression checks.')
