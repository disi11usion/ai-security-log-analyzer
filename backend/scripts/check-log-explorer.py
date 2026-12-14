import argparse
from datetime import datetime, timezone
import json
import urllib.error
from urllib.parse import urlencode
import urllib.request

from auth_test_client import TestSession

parser = argparse.ArgumentParser(description='Check the Log Explorer against an empty local test database.')
parser.add_argument('--port', type=int, default=8080)
client = TestSession(parser.parse_args().port)
client.login()
base = client.origin + '/api/v1/demo'


def request(path, body=None, content_type='application/json', status=200):
    req = urllib.request.Request(base + path, data=body, headers={'Content-Type': content_type})
    try:
        with client.open(req, timeout=8) as response:
            assert response.status == status, (path, response.status, status)
            return client.detected(json.load(response))
    except urllib.error.HTTPError as error:
        if error.code != status:
            raise AssertionError((path, error.code, error.read().decode())) from error


def logs(status=200, **params):
    return request('/logs?' + urlencode(params), status=status)


def event(event_id, time, ip='192.0.2.44'):
    return {'externalEventId': event_id, 'eventTime': time, 'sourceIp': ip}


def failures(source, events):
    response = request(f'/sources/{source}/ssh-failures', json.dumps({'events': events}).encode())
    assert response['accepted'] == len(events)


assert logs() == {'items': [], 'page': 0, 'size': 50, 'hasNext': False}
assert request('/log-sources') == []

tie_time = '2026-12-07T05:00:00Z'
bulk_events = [event(f'bulk-{index}', tie_time, '192.0.2.30') for index in range(207)]
for offset in range(0, len(bulk_events), 100):
    failures('log-bulk', bulk_events[offset:offset + 100])

start = '2026-12-08T10:00:00Z'
end = '2026-12-08T10:05:00Z'
failures('log-zulu', [event('lower', start), event('upper', end),
                      event('wrong-ip', '2026-12-08T10:02:00Z', '2001:db8::44')])
failures('log-alpha', [event('wrong-source', '2026-12-08T10:01:00Z')])
success_line = '2026-12-08T10:03:00Z host sshd[42]: Accepted publickey for demo from 192.0.2.44 port 55201 ssh2'
imported = request('/sources/log-zulu/ssh-text', success_line.encode(), 'text/plain')
assert imported['accepted'] == 1

sources = request('/log-sources')
assert [source['sourceKey'] for source in sources] == ['log-alpha', 'log-bulk', 'log-zulu']
assert len({source['id'] for source in sources}) == 3
default_page = logs()
assert len(default_page['items']) == 50 and default_page['size'] == 50 and default_page['hasNext']

filters = dict(sourceKey='log-zulu', sourceIp='192.0.2.44', eventType='AUTH_FAILURE',
               **{'from': '2026-12-08T21:00:00+11:00', 'to': end})
result = logs(**filters)
entry, = result['items']
assert entry['externalEventId'] == 'lower' and not result['hasNext']
detail = request('/logs/' + entry['id'])
assert detail == entry
assert set(detail) == {'id', 'sourceKey', 'sourceIp', 'eventType', 'eventTime', 'ingestedAt', 'externalEventId', 'detectionStatus'}
assert detail['detectionStatus'] == 'COUNTED'
assert datetime.fromisoformat(detail['eventTime']) == datetime.fromisoformat(start)
assert datetime.fromisoformat(detail['ingestedAt']).utcoffset() == timezone.utc.utcoffset(None)
assert logs(sourceIp='2001:0db8:0:0:0:0:0:0044')['items'][0]['externalEventId'] == 'wrong-ip'
success, = logs(eventType='AUTH_SUCCESS')['items']
assert success['externalEventId'] is None
assert logs(**{'from': end})['items'][0]['externalEventId'] == 'upper'
assert logs(sourceKey='unknown-source')['items'] == []

pages = [logs(sourceKey='log-bulk', size=50, page=page) for page in range(5)]
assert [chunk['hasNext'] for chunk in pages] == [True, True, True, True, False]
assert [len(chunk['items']) for chunk in pages] == [50, 50, 50, 50, 7]
assert [chunk['page'] for chunk in pages] == [0, 1, 2, 3, 4]
ids = [item['id'] for chunk in pages for item in chunk['items']]
assert len(set(ids)) == 207 and ids == sorted(ids, reverse=True)
assert logs(sourceKey='log-bulk', page=1, size=50) == pages[1]
assert len(logs(sourceKey='log-bulk', size=200)['items']) == 200
assert len(logs(sourceKey='log-bulk', size=1)['items']) == 1
assert logs(page=2147483647, size=200) == {'items': [], 'page': 2147483647, 'size': 200, 'hasNext': False}

for invalid in (
    {'page': -1}, {'page': 'NaN'}, {'page': 2147483648}, {'size': 0}, {'size': 201},
    {'sourceKey': "x' OR 1=1--"}, {'sourceIp': '999.0.0.1'}, {'sourceIp': '192.0.2.44/24'},
    {'sourceIp': '2001:db8:::44'}, {'sourceIp': '::ffff:192.0.02.44'}, {'eventType': 'OTHER'},
    {'from': '2026-12-08T10:00:00'}, {'from': '+999999999-12-08T10:00:00Z'},
    {'from': 'not-a-time'}, {'from': end, 'to': start}, {'from': start, 'to': start},
):
    logs(status=400, **invalid)

request('/logs/not-a-uuid', status=400)
request('/logs/00000000-0000-0000-0000-000000000000', status=404)
print('PASS: log filters, UTC range, paging limits and ties, validation, sources and details.')
