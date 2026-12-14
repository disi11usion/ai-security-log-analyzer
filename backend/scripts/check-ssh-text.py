import argparse
import json
import urllib.error
from urllib.parse import urlencode
import urllib.request

from auth_test_client import TestSession

parser = argparse.ArgumentParser(description='Check SSH text ingestion against a fresh local test database.')
parser.add_argument('--port', type=int, default=8080)
client = TestSession(parser.parse_args().port)
client.login()
base = client.origin + '/api/v1/demo'


def request(path, body=None, status=200):
    headers = {'Content-Type': 'text/plain; charset=UTF-8'} if body is not None else {}
    req = urllib.request.Request(base + path, data=body, headers=headers)
    try:
        with client.open(req, timeout=6) as response:
            assert response.status == status, (path, response.status, status)
            return client.detected(json.load(response))
    except urllib.error.HTTPError as error:
        if error.code != status:
            raise AssertionError((path, error.code, error.read().decode())) from error


def ingest(source, lines, status=200, **context):
    path = f'/sources/{source}/ssh-text?{urlencode(context)}'
    return request(path, '\n'.join(lines).encode(), status)


assert request('/alerts') == [], 'Run against an empty test database.'
failure = 'host sshd[421]: Failed password for invalid user sample from 192.0.2.45 port 53200 ssh2'
success = 'host sshd[422]: Accepted publickey for sample from 192.0.2.45 port 53201 ssh2'
failures = [f'Dec  8 18:00:{index * 5:02d} {failure}' for index in range(5)]
body = [*failures[:4], '', f'2026-12-08T07:00:25Z {success}', 'unrecognized line']
result = ingest('ssh-text', body, year=2026, zone='Australia/Sydney')
assert (result['received'], result['accepted'], result['rejected'], result['alertsUpdated']) == (6, 5, 1, 0)
assert [error['line'] for error in result['errors']] == [7]
assert request('/alerts') == [], 'Successful login must not contribute to the threshold.'
assert ingest('ssh-text', failures[4:], year=2026, zone='Australia/Sydney')['alertsUpdated'] == 1
alert, = request('/alerts')
assert alert['sourceKey'] == 'ssh-text' and alert['hitCount'] == 5
assert alert['windowStart'].startswith('2026-12-08T07:00:00')
evidence = request(f"/alerts/{alert['id']}")['evidence']
assert len(evidence) == 5 and all(row['externalEventId'] is None for row in evidence)
assert ingest('ssh-text', [f'2026-12-08T07:05:00Z {failure}'])['alertsUpdated'] == 0
assert request(f"/alerts/{alert['id']}")['alert']['hitCount'] == 5

assert ingest('other', [f'2026-12-08T07:00:00Z {failure.replace("192.0.2.45", "2001:db8::5")}'])['accepted'] == 1
assert ingest('other', [f'2026-12-08T07:00:00Z {failure.replace("192.0.2.45", "999.0.0.1")}'])['rejected'] == 1
assert ingest('other', [f'2026-12-08T07:00:00Z {failure.replace("192.0.2.45", "2001:db8:::5")}'])['rejected'] == 1
assert ingest('other', failures[:1])['rejected'] == 1
assert ingest('other', [f'2026-02-30T07:00:00Z {failure}'])['rejected'] == 1
assert ingest('other', [f'Apr  5 02:30:00 {failure}'], year=2026, zone='Australia/Sydney')['rejected'] == 1
assert ingest('other', [f'Oct  4 02:30:00 {failure}'], year=2026, zone='Australia/Sydney')['rejected'] == 1
ingest('other', failures[:1], status=400, year=2026, zone='Invalid/Zone')
ingest('other', [''], status=400)
ingest('other', ['line'] * 101, status=413)
ingest('other', ['x' * 65537], status=413)
request('/sources/other/ssh-text', b'\xff', status=400)
print('PASS: mixed batch, SSH threshold/evidence, success exclusion, IPv4/IPv6, time context, DST, UTF-8 and limits.')
