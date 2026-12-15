"""AI-003. Run against check-core's disposable database and real web stack only."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import json
import os
import subprocess
from time import monotonic, sleep
from uuid import uuid4

from auth_test_client import TestSession

parser = argparse.ArgumentParser()
parser.add_argument('--port', type=int, required=True)
parser.add_argument('--database', required=True)
args = parser.parse_args()
if (args.database != 'auth_test_ai001_automation' or not __debug__
        or os.environ.get('PGHOST') != '127.0.0.1' or os.environ.get('PGUSER') != 'engtest'):
    raise RuntimeError('Requires isolated check-core environment')
admin = TestSession(args.port)
admin.login()


def sql(query):
    return subprocess.run(['psql', '-XqAt', '-v', 'ON_ERROR_STOP=1', '-d', args.database],
                          input=query, text=True, capture_output=True, check=True, timeout=10).stdout.strip()


def call(path, status=200, client=admin, **kwargs):
    _, body = client.expect('/api/v1' + path, status, **kwargs)
    return json.loads(body) if body and status < 300 else None


def wait(read):
    end = monotonic() + 12
    while monotonic() < end:
        result = read()
        if result:
            return result
        sleep(.08)
    raise TimeoutError('Automation condition not reached')


def patch(p, status=200, client=admin, csrf=True):
    return call('/analysis-policies/1', status, client, method='PATCH', with_csrf=csrf,
                data=json.dumps(p).encode(), headers={'Content-Type': 'application/json'})


def ssh(source, start=0, size=5, key=None, client=admin):
    body = {'events': [dict(eventTime='2026-12-06T00:01:00Z', externalEventId=str(i), sourceIp='192.0.2.12')
                       for i in range(start, start+size)]}
    receipt = call('/demo/sources/'+source+'/ssh-failures', client=client, data=json.dumps(body).encode(),
                   headers={'Content-Type': 'application/json', 'Idempotency-Key': str(key or uuid4())})
    return client.detected(receipt)['batchId']


def alert(source):
    found, = [a['id'] for a in call('/demo/alerts') if a['sourceKey'] == source]
    return found


def history(a):
    return call('/alerts/'+a+'/analyses')


def terminal(a, count=1):
    def read():
        entries = history(a)['items']
        return entries[0] if len(entries) == count and entries[0]['status'] not in ('PENDING','RUNNING') else None
    return wait(read)


def decision(a, reason):
    wait(lambda: history(a)['automation']['reason'] == reason)


endpoint = '/analysis-policies'
p = call(endpoint)
assert not p['enabled'] and p['version'] == 1
ssh('disabled')
disabled = alert('disabled')
assert not call('/alerts/'+disabled+'/cloud-status')['enabled']
call('/alerts/'+disabled+'/analyses?provider=CLOUDFLARE', 403, method='POST',
     headers={'Idempotency-Key': str(uuid4())})
patch(dict(p, enabled=True, provider='CLOUDFLARE'), 403)
assert not history(disabled)['items'] and history(disabled)['automation']['reason'] == 'POLICY_DISABLED'
sql("""
INSERT INTO app_user(username,password_hash) SELECT 'observer',password_hash FROM app_user WHERE username='testadmin';
INSERT INTO app_user_role SELECT u.id,r.id FROM app_user u,app_role r WHERE username='observer' AND code='ANALYST';
""")
analyst = TestSession(args.port)
analyst.login(username='observer')
call(endpoint, 403, analyst)
call(endpoint, 401, TestSession(args.port))
patch(p, 403, analyst)
patch(p, 403, csrf=False)
patch(dict(p, cooldownSeconds=-1), 400)
patch(dict(p, enabled=True, minimumSeverity='HIGH', ssh=False), 400)
other = TestSession(args.port)
other.login()
active = patch(dict(p, enabled=True, cooldownSeconds=300, minHitIncrease=3))
patch(p, 409)
assert active['version'] == 2 and sql("SELECT count(*) FROM analysis_policy_revision WHERE changed_by IS NOT NULL") == '1'
assert not history(disabled)['items']
key = uuid4()
with ThreadPoolExecutor(max_workers=2) as pool:
    batches = list(pool.map(lambda c: ssh('shared',key=key,client=c), (admin, other)))
assert batches[0] == batches[1]
a = alert('shared')
job = terminal(a)
assert job['status'] == 'SUCCEEDED' and job['triggerKind'] == 'AUTO' and job['policyVersion'] == 2
assert job['groupId'] == a and job['memberCount'] == 1
assert sql("SELECT count(*) FROM alert_analysis WHERE requested_by IS NULL AND authorization_version IS NULL") == '1'
detail = call('/analyses/'+job['id'])
assert detail['result']['retrievalOutcome']=='NO_ACTIVE_INDEX' and len(detail['evidence']['events'])==5
assert detail['result']['output']['claims']['observed']['alertHits']==5
ssh('shared',5,1)
decision(a,'BELOW_DELTA')
ssh('shared',6,2)
decision(a,'COOLDOWN')
assert len(history(a)['items'])==1
# Move the clock for this disposable fixture, leaving the policy and actual dispatcher intact.
sql("UPDATE alert_analysis SET created_at=now()-interval '301 seconds'; UPDATE analysis_intent SET available_at=now() WHERE state='PENDING';")
next_job = terminal(a,2)
assert next_job['status']=='SUCCEEDED' and next_job['evidenceFingerprint']!=job['evidenceFingerprint']
assert call('/analyses/'+job['id'])['evidence']==detail['evidence']
ssh('shared',8,3)
decision(a,'COOLDOWN')
off = patch(dict(active,enabled=False))
decision(a,'POLICY_CHANGED')
assert len(history(a)['items'])==2
manual = '/alerts/'+a+'/analyses?parentId='+job['id']
headers = {'Idempotency-Key':str(uuid4())}
request = call(manual,202,analyst,method='POST',headers=headers)
assert call(manual,202,analyst,method='POST',headers=headers)['id']==request['id']
assert request['triggerKind']=='MANUAL' and request['parentId']==job['id']
call('/alerts/'+a+'/analyses',409,analyst,method='POST',headers=headers)
call('/alerts/'+disabled+'/analyses?parentId='+job['id'],404,analyst,method='POST',headers=headers)
assert terminal(a,3)['status']=='SUCCEEDED'
p = patch(dict(off,enabled=True,ssh=False,cooldownSeconds=0))
ssh('filtered')
decision(alert('filtered'),'FILTERED')


def http(source, status, count, minute=1):
    line = (f'192.0.2.12 - - [08/Dec/2026:07:{minute:02d}:00 +0000] '
            f'"GET /demo HTTP/1.1" {status} 42 "-" "test"')
    receipt = call('/demo/sources/'+source+'/nginx-text',data='\n'.join([line]*count).encode(),
                   headers={'Content-Type':'text/plain'})
    return admin.detected(receipt)


# The last request crosses both thresholds. Two intents, one job with two members.
http('overlap',200,100)
assert http('overlap',404,20)['alertsUpdated']==2
pair = [i['id'] for i in call('/demo/alerts') if i['sourceKey']=='overlap']
assert len(pair)==2
group = terminal(pair[0])
assert group['status']=='SUCCEEDED' and group['memberCount']==2 and terminal(pair[1])['id']==group['id']
wait(lambda: sql("SELECT count(*) FROM analysis_intent WHERE state='PENDING'")=='0')
assert sql("SELECT count(*) FROM analysis_intent WHERE reason='DUPLICATE'")=='1'
http('apart',200,100)
http('apart',200,20)
http('apart',404,20,2)
separate = [terminal(i['id']) for i in call('/demo/alerts') if i['sourceKey']=='apart']
assert len({j['id'] for j in separate})==2 and all(j['memberCount']==1 for j in separate)
# A failing membership write must roll back the analysis insert. Detection already committed.
sql("""
CREATE FUNCTION fail_member() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF EXISTS (SELECT FROM security_alert a JOIN log_source l ON a.source_id=l.id
             WHERE a.id=NEW.alert_id AND l.source_key='dispatch-fault') THEN
     RAISE EXCEPTION 'synthetic dispatch failure';
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER member_fault BEFORE INSERT ON analysis_member FOR EACH ROW EXECUTE FUNCTION fail_member();
""")
http('dispatch-fault',404,20)
fault = alert('dispatch-fault')
wait(lambda: history(fault)['automation']['state']=='FAILED')
assert not history(fault)['items']
assert sql(f"SELECT failures,reason FROM analysis_intent WHERE alert_id='{fault}'")=='3|DISPATCH_ERROR'
# A new eligible revision can still progress after an exhausted intent.
sql("ALTER TABLE analysis_member DISABLE TRIGGER member_fault;")
http('dispatch-fault',404,1)
assert terminal(fault)['status']=='SUCCEEDED'
p = patch(dict(p,ssh=True,dailyLimit=0))
before = sql("SELECT count(*) FROM analysis_admission")
ssh('denied')
assert terminal(alert('denied'))['reasonCode']=='BUDGET_DENIED'
assert sql("SELECT count(*) FROM analysis_admission")==before
p = patch(dict(p,dailyLimit=100,perMinute=1))
ssh('limited')
assert terminal(alert('limited'))['reasonCode']=='RATE_LIMITED'
# A job committed before a policy revision must not be admitted afterwards.
stale = sql(f"""
    INSERT INTO alert_analysis(alert_id, trigger_kind, policy_version, group_id, group_revision, request_key,
        evidence_snapshot, evidence_fingerprint, model_version, prompt_version)
    SELECT alert_id, trigger_kind, policy_version, group_id, repeat('b',64), gen_random_uuid(),
        evidence_snapshot, evidence_fingerprint, model_version, prompt_version
    FROM alert_analysis WHERE id='{job['id']}' RETURNING id;
""")
wait(lambda: call('/analyses/'+stale)['summary']['reasonCode']=='POLICY_CHANGED')
assert sql("SELECT count(*) FROM analysis_admission")==before
assert sql("SELECT count(*) FROM fixture_usage")=='0'
print('PASS: AI-003 automation, RBAC, idempotency, grouping, cooldown, shutdown, quotas and manual lineage.')
