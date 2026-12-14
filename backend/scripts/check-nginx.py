"""Verify synthetic Combined ingestion and all built-in rule evidence on an empty test database."""

import argparse
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
import json
from urllib.parse import urlencode

from auth_test_client import TestSession

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--port', type=int, default=8080)
args = parser.parse_args()
client = TestSession(args.port)
base = '/api/v1/demo'
client.login()
source = 'nginx-rule-test'
ip = '192.0.2.86'
headers = {'Content-Type': 'text/plain'}


def request(path, status=200, **kwargs):
    _, response = client.expect(base + path, status, **kwargs)
    return client.detected(json.loads(response)) if response and status == 200 else None


def line(status=404, minute=1, second=1, address=ip, target='/api/v1/users/sample-private-id?token=query-secret',
         method='GET', offset='+1100'):
    return (f'{address} - sample-user [08/Dec/2026:18:{minute:02d}:{second:02d} {offset}] '
            f'"{method} {target} HTTP/1.1" {status} 42 "https://example.invalid/referrer-secret" '
            '"Agent-with-\\x22-ua-secret"')


def ingest(lines, key=source):
    return request(f'/sources/{key}/nginx-text', data='\n'.join(lines).encode(), headers=headers)


def logs(**filters):
    return request('/logs?' + urlencode(filters))


def find_alerts(key=source):
    return {(a['ruleCode'], a['windowStart']): a for a in request('/alerts') if a['sourceKey'] == key}


path = f'/sources/{source}/nginx-text'
anonymous = TestSession(args.port)
anonymous.expect(base + path, 401, data=line().encode(), headers=headers, with_csrf=False)
anonymous.expect(base + '/rules', 401)
client.expect(base + path, 403, data=line().encode(), headers=headers, with_csrf=False)
rules = {r['code']: (r['windowMinutes'], r['threshold'], r['severity']) for r in request('/rules')}
assert rules == {'RULE-SSH-001': (5, 5, 'HIGH'), 'RULE-HTTP-001': (1, 120, 'MEDIUM'),
                 'RULE-HTTP-002': (5, 20, 'MEDIUM')}

# 19 client errors plus 100 other requests, all within the same minute.
assert ingest([line(status=399)] * 49 + [line(status=500)] * 50)['accepted'] == 99
assert ingest([line(status=400)] + [line(status=499)] * 18 + [line(status=200)])['alertsUpdated'] == 0
assert find_alerts() == {}
trigger = ingest([line(status=404, second=59)])
assert (trigger['accepted'], trigger['alertsUpdated']) == (1, 2)
assert trigger['preview'][0]['http'] == {'method': 'GET', 'path': '/api/v1/users/:redacted', 'status': 404}
assert datetime.fromisoformat(trigger['preview'][0]['eventTime']) == datetime(2026, 12, 8, 7, 1, 59, tzinfo=timezone.utc)

before = find_alerts()
rate = next(a for a in before.values() if a['ruleCode'] == 'RULE-HTTP-001')
errors = next(a for a in before.values() if a['ruleCode'] == 'RULE-HTTP-002')
assert (rate['hitCount'], errors['hitCount']) == (120, 20)
rate_path = f"/alerts/{rate['id']}"
first, second = request(rate_path), request(rate_path + '?page=1')
assert (len(first['evidence']), len(second['evidence'])) == (100, 20)
assert first['hasNext'] and not second['hasNext']
assert request(rate_path + '?page=2147483647')['evidence'] == []
request(rate_path + '?size=201', 400)
request(rate_path + '?page=-1', 400)
all_rate = first['evidence'] + second['evidence']
ids = [event['id'] for event in all_rate]
assert len(set(ids)) == 120
assert [(event['eventTime'], event['id']) for event in all_rate] == sorted(
    (event['eventTime'], event['id']) for event in all_rate)
all_errors = request(f"/alerts/{errors['id']}")['evidence']
assert len(all_errors) == 20
assert all(400 <= event['httpStatus'] <= 499 and event['id'] in ids for event in all_errors)
assert logs(sourceKey=source, size=200)['items'] and len(logs(sourceKey=source, size=200)['items']) == 120
filtered = logs(sourceKey=source, sourceIp=ip, eventType='HTTP_REQUEST', httpMethod='GET', httpStatus=404,
                requestPath='/api/v1/users/:redacted')['items']
assert len(filtered) == 1 and filtered[0]['id'] in ids
assert request('/logs/' + filtered[0]['id']) == filtered[0]
assert logs(sourceKey=source, requestPath='/api/v1/users')['items'] == []
for query in ('httpStatus=999', 'httpMethod=bad', 'requestPath=%27%20OR%20TRUE'):
    request('/logs?' + query, 400)

# Exact boundary, independent source and IP, and IPv6 variants canonicalized by PostgreSQL.
assert ingest([line(minute=2)])['alertsUpdated'] == 1
assert ingest([line(minute=5), line(address='192.0.2.87')])['alertsUpdated'] == 0
assert ingest([line()] * 19, 'other-nginx')['alertsUpdated'] == 0
updated = find_alerts()
assert updated[(errors['ruleCode'], errors['windowStart'])]['hitCount'] == 21
assert updated[(rate['ruleCode'], rate['windowStart'])]['hitCount'] == 120

concurrent = 'nginx-parallel'
with ThreadPoolExecutor(max_workers=2) as pool:
    tasks = [
        pool.submit(ingest, [line(address='2001:0db8:0:0:0:0:0:0086')] * 60, concurrent),
        pool.submit(ingest, [line(address='2001:db8::86')] * 60, concurrent),
    ]
    results = [task.result() for task in tasks]
assert sum(result['accepted'] for result in results) == 120
assert sorted(a['hitCount'] for a in find_alerts(concurrent).values()) == [120, 120]

invalid = ingest([
    line(address='999.0.2.1'), line(status=700), line(offset='+9900'),
    line(target='http://name:private-pass@example.invalid/health'),
    line(target='//name:private-pass@example.invalid/health'),
    'broken raw text', line(method='OPTIONS', target='*', status=204, address='2001:db8::90'),
    line(target='/private-secret%3Fsecret', status=200),
], 'nginx-parser')
assert (invalid['received'], invalid['accepted'], invalid['rejected'], invalid['duplicate']) == (8, 2, 6, 0)
assert [error['line'] for error in invalid['errors']] == [1, 2, 3, 4, 5, 6]
assert [entry['http']['path'] for entry in invalid['preview']] == ['*', '/:redacted']
assert ingest(['bad'], 'all-invalid')['accepted'] == 0
request(path, 413, data=('x\n' * 101).encode(), headers=headers)
request(path, 413, data=b'x' * 65537, headers=headers)
request(path, 400, data=b'\xff', headers=headers)

# Real byte-identical requests without stable IDs are valid separate events. The SSH JSON
# API still deduplicates explicit IDs and yields the existing evidence shape.
assert ingest([line()] * 2, 'same-text')['accepted'] == 2
assert ingest([line()] * 2, 'same-text')['accepted'] == 2
assert len(logs(sourceKey='same-text')['items']) == 4
ssh_payload = json.dumps({'events': [
    {'externalEventId': f'ssh-{i}', 'eventTime': '2026-12-08T07:01:01Z', 'sourceIp': ip}
    for i in range(5)
]}).encode()
ssh_path = '/sources/mixed/ssh-failures'
assert ingest([line()], 'mixed')['accepted'] == 1
assert request(ssh_path, data=ssh_payload, headers={'Content-Type': 'application/json'})['alertsUpdated'] == 1
assert request(ssh_path, data=ssh_payload, headers={'Content-Type': 'application/json'})['duplicate'] == 5
ssh = next(iter(find_alerts('mixed').values()))
assert (ssh['ruleCode'], ssh['hitCount']) == ('RULE-SSH-001', 5)
assert len(request(f"/alerts/{ssh['id']}")['evidence']) == 5

response_data = json.dumps([trigger, logs(sourceKey=source, size=200), invalid, all_errors])
for secret in ('query-secret', 'sample-private-id', 'private-pass', 'sample-user', 'referrer-secret', 'ua-secret',
               'private-secret%3Fsecret', 'broken raw text'):
    assert secret not in response_data
print('PASS: Combined parsing/redaction, auth/CSRF, three rules, boundaries, concurrency, deduplication, log filters and evidence pagination.')
