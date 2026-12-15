"""AI-004. The test-only provider has no network client or secrets."""
import argparse
import urllib.error
import urllib.request
import json
import os
import subprocess
from time import sleep, monotonic
from uuid import uuid4
from concurrent.futures import ThreadPoolExecutor
from auth_test_client import TestSession

parser = argparse.ArgumentParser()
parser.add_argument('--port', type=int, required=True)
parser.add_argument('--database', required=True)
args = parser.parse_args()
if args.database != 'auth_test_ai001_web_cloud' or os.environ['PGUSER'] != 'engtest' or not __debug__:
    raise RuntimeError('Disposable database required')
admin = TestSession(args.port)
admin.login()


def sql(query):
    return subprocess.run(['psql', '-XqAt', '-v', 'ON_ERROR_STOP=1', '-d', args.database],
                          input=query, text=True, capture_output=True, check=True, timeout=10).stdout.strip()


def call(path, status=200, client=admin, **kwargs):
    _, body = client.expect('/api/v1' + path, status, **kwargs)
    return json.loads(body) if body and status < 300 else None


def wait(read):
    end = monotonic() + 15
    while monotonic() < end:
        value = read()
        if value:
            return value
        sleep(.1)
    raise TimeoutError('Job deadline')


def ssh(source, start=0, count=5):
    payload = {'events': [dict(eventTime='2026-12-06T00:01:00Z', externalEventId='private-'+str(i),
                               sourceIp='192.0.2.12') for i in range(start,start+count)]}
    admin.detected(call('/demo/sources/'+source+'/ssh-failures', data=json.dumps(payload).encode(),
                        headers={'Content-Type':'application/json','Idempotency-Key':str(uuid4())}))
    return next(a['id'] for a in call('/demo/alerts') if a['sourceKey']==source)


def enqueue(alert, provider='CLOUDFLARE', status=202, key=None, client=admin):
    return call('/alerts/'+alert+'/analyses?provider='+provider, status, client, method='POST',
                headers={'Idempotency-Key':str(key or uuid4())})


def detail(job):
    def read():
        row = call('/analyses/'+job['id'])
        return row if row['summary']['status'] not in ('RUNNING','PENDING') else None
    return wait(read)


def index():
    text = 'SSH repeated authentication failure investigation brute force login'
    boundary = uuid4().hex
    fields = {'title':'Example','source':'Fixture','license':'CC0','visibility':'SHARED'}
    body = ''.join(f'--{boundary}\r\nContent-Disposition: form-data; name="{k}"\r\n\r\n{v}\r\n' for k,v in fields.items())
    body += (f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="test.md"\r\n'
             f'Content-Type: text/markdown\r\n\r\n{text}\r\n--{boundary}--\r\n')
    doc = call('/knowledge/documents',201,data=body.encode(),headers={'Content-Type':'multipart/form-data; boundary='+boundary})
    path = '/knowledge/documents/'+doc['documentId']
    job = call(path+'/versions/'+doc['version']['id']+'/reindex',202,method='POST')
    wait(lambda: call('/knowledge/index-jobs/'+job['id'])['status']=='READY')
    # Simulate recognized corpus provenance on the isolated synthetic document only.
    sql("UPDATE knowledge_index SET category='STANDARD'")
    return path


other = ssh('unapproved')
enqueue(other,status=403)
p = call('/analysis-policies')
policy = dict(p,enabled=True,provider='CLOUDFLARE',dailyLimit=10)
call('/analysis-policies/1',method='PATCH',headers={'Content-Type':'application/json'},data=json.dumps(policy).encode())
source = 'public-loghub-openssh'
alert = ssh(source)
path = '/alerts/'+alert
auto = detail(wait(lambda: next(iter(call(path+'/analyses')['items']),None)))
assert auto['summary']['triggerKind']=='AUTO' and auto['summary']['status']=='SUCCEEDED'
assert auto['usage'][0]['inputTokens']==300
sql("""
INSERT INTO app_user(username,password_hash) SELECT 'observer',password_hash FROM app_user WHERE username='testadmin';
INSERT INTO app_user_role SELECT u.id,r.id FROM app_user u,app_role r WHERE username='observer' AND code='ANALYST';
""")
analyst = TestSession(args.port)
analyst.login(username='observer')
call(path+'/cloud-status',403,analyst)
enqueue(alert,status=403,client=analyst)
assert detail(enqueue(alert,'CLOUDFLARE_RAG'))['summary']['reasonCode']=='NO_APPROVED_KNOWLEDGE'
doc = index()
rag = detail(enqueue(alert,'CLOUDFLARE_RAG'))
assert rag['summary']['status']=='SUCCEEDED' and rag['result']['citations'][0]['alias']=='K1'
assert [u['state'] for u in rag['usage']]==['UNKNOWN','SETTLED']
call(doc+'/withdraw',204,method='POST')
assert detail(rag['summary'])['result'] is None
key = uuid4()
job = enqueue(alert,key=key)
assert enqueue(alert,key=key)['id']==job['id']
enqueue(alert,'MOCK',409,key)
assert detail(job)['summary']['status']=='SUCCEEDED'
ssh(source,5,1)
failed = detail(enqueue(alert))
assert failed['summary']['status']=='FAILED' and failed['usage'][0]['state']=='UNKNOWN'
assert call(path+'/cloud-status')['used']==4
jobs = [enqueue(alert) for _ in range(5)]
for job in jobs:
    assert detail(job)['summary']['status']=='FAILED'
assert call(path+'/cloud-status')['used']==9
second = TestSession(args.port)
second.login()
with ThreadPoolExecutor(max_workers=2) as pool:
    def submit(client):
        req = urllib.request.Request(client.origin+'/api/v1'+path+'/analyses?provider=CLOUDFLARE',
                                     method='POST',headers={'Idempotency-Key':str(uuid4())})
        try:
            with client.open(req) as response:
                assert response.status == 202
                return json.load(response)
        except urllib.error.HTTPError as error:
            assert error.code == 429
            return {}
    rows = list(pool.map(submit,[admin,second]))
for row in rows:
    if 'id' in row:
        detail(row)
assert call(path+'/cloud-status')['used']==10
enqueue(alert,status=429)
assert detail(enqueue(alert,'MOCK'))['summary']['status']=='SUCCEEDED'
assert sql("SELECT count(*) FROM analysis_cloud_call WHERE purpose='CHAT'")=='10'
print('AI004_PASS')
