import argparse
import concurrent.futures
import json
import urllib.error
import urllib.request

from auth_test_client import TestSession

parser = argparse.ArgumentParser(description='Check the local SSH demo against a fresh test database.')
parser.add_argument('--port', type=int, default=8080)
client = TestSession(parser.parse_args().port)
client.login()
base = client.origin + '/api/v1/demo'


def request(path, body=None, status=200):
    data = json.dumps(body).encode() if body is not None else None
    query = urllib.request.Request(f'{base}{path}', data=data, headers={'Content-Type': 'application/json'})
    try:
        with client.open(query, timeout=6) as response:
            assert response.status == status, (path, response.status, status)
            return client.detected(json.load(response))
    except urllib.error.HTTPError as error:
        if error.code != status:
            raise AssertionError((path, error.code, error.read().decode())) from error


def ingest(source, events, status=200):
    result = request(f'/sources/{source}/ssh-failures', {'events': events}, status)
    if result:
        return {k: result[k] for k in ('accepted','duplicate','alertsUpdated')}


def event(sequence, seconds='00', ip='192.0.2.44'):
    return dict(externalEventId=f'event-{sequence}', eventTime=f'2026-12-06T07:00:{seconds}Z', sourceIp=ip)


assert request('/alerts') == [], 'Run the check against an empty demo database.'
first_window = [event(n, seconds=f'{n:02d}') for n in range(5)]
assert ingest('synthetic-ssh', first_window[:4]) == {'accepted': 4, 'duplicate': 0, 'alertsUpdated': 0}
assert request('/alerts') == []
assert ingest('synthetic-ssh', first_window[4:]) == {'accepted': 1, 'duplicate': 0, 'alertsUpdated': 1}
alerts = request('/alerts')
assert len(alerts) == 1 and alerts[0]['ruleCode'] == 'RULE-SSH-001' and alerts[0]['hitCount'] == 5
alert_id = alerts[0]['id']
detail = request(f'/alerts/{alert_id}')
assert detail['alert'] == alerts[0]
assert set(detail['alert']) == {'id', 'sourceKey', 'sourceIp', 'ruleCode', 'windowStart', 'hitCount'}
assert [record['externalEventId'] for record in detail['evidence']] == [f'event-{n}' for n in range(5)]
assert all(set(record) == {'id', 'externalEventId', 'eventTime'} for record in detail['evidence'])
request('/alerts/00000000-0000-0000-0000-000000000000', status=404)
assert ingest('synthetic-ssh', first_window) == {'accepted': 0, 'duplicate': 5, 'alertsUpdated': 0}
assert ingest('synthetic-ssh', [event(5), dict(event(6), eventTime='2026-12-06T07:05:00Z')])['alertsUpdated'] == 1
assert request(f'/alerts/{alert_id}')['alert']['hitCount'] == 6
assert ingest('other-source', [event(0)])['alertsUpdated'] == 0
assert len(request('/alerts')) == 1
ingest('synthetic-ssh', [event(7), event(8, ip='999.0.0.1')], 400)
assert ingest('synthetic-ssh', [event(7)])['accepted'] == 1
assert request(f'/alerts/{alert_id}')['alert']['hitCount'] == 7
ingest('synthetic-ssh', [], 400)
ingest('synthetic-ssh', [event(20)] * 101, 400)
ingest('UPPERCASE', [event(21)], 400)
with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
    futures = [
        pool.submit(ingest, 'concurrent-source', [event(n) for n in range(start, start + 3)])
        for start in (100, 103)
    ]
    assert sum(future.result()['accepted'] for future in futures) == 6
alerts = request('/alerts')
concurrent = [alert for alert in alerts if alert['sourceKey'] == 'concurrent-source']
assert len(concurrent) == 1 and concurrent[0]['hitCount'] == 6
# An in-batch watermark advance would incorrectly reject the earlier window in reverse order.
events = first_window + [dict(event(99), eventTime='2026-12-06T07:10:00Z')]
for source, ordered in [('forward', events), ('reverse', events[::-1])]:
    assert ingest(source, ordered) == {'accepted': 6, 'duplicate': 0, 'alertsUpdated': 1}
pair = [a for a in request('/alerts') if a['sourceKey'] in ('forward','reverse')]
assert len(pair) == 2 and {a['sourceKey'] for a in pair} == {'forward','reverse'}
assert len({(a['ruleCode'],a['sourceIp'],a['windowStart'],a['hitCount']) for a in pair}) == 1
assert pair[0]['hitCount'] == 5
print('PASS: threshold, evidence, deduplication, window and source boundaries, invalid input rollback, request validation, and concurrent batches.')
