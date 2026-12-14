"""Only run via check-core against its disposable DB, with scheduled consumers disabled."""
from concurrent.futures import ThreadPoolExecutor
import json
import os
from pathlib import Path
import subprocess
import sys
from uuid import uuid4

from auth_test_client import TestSession

target = Path(__file__).resolve().parents[1] / 'target'
jar, = target.glob('*.jar')
database = 'auth_test_ai001_detection'
base = '/api/v1/demo'
ip = '192.0.2.4'


def driver(phase):
    return subprocess.check_output(['java', f'-Dloader.path={target / "test-classes"}',
        '-Dloader.main=com.aisecurityloganalyzer.detection.repository.DetectionChecks',
        '-cp', jar, 'org.springframework.boot.loader.launch.PropertiesLauncher', phase],
        text=True, timeout=30).strip()


def sql(query):
    return subprocess.run(['psql','-XqAt','-v','ON_ERROR_STOP=1','-d',database],
                          input=query, text=True, check=True, capture_output=True, timeout=10).stdout.strip()


def send(client, source, times, key=None, status=200):
    events = [dict(eventTime='2025-01-01T'+t+'Z', sourceIp=ip) for t in times]
    headers = {'Content-Type':'application/json'}
    if key is not None:
        headers['Idempotency-Key'] = key
    _, raw = client.expect(base+'/sources/'+source+'/ssh-failures',status,
                           data=json.dumps(dict(events=events)).encode(),headers=headers)
    if status==503:
        assert json.loads(raw)['detail']=='BATCH_STORAGE_UNAVAILABLE' and b'test rollback' not in raw
    if status==200:
        return json.loads(raw)['batchId']


def while_locked(statement, action):
    with subprocess.Popen(['psql','-XqAt','-v','ON_ERROR_STOP=1','-d',database],
                          stdin=subprocess.PIPE,stdout=subprocess.PIPE,text=True) as lock:
        try:
            lock.stdin.write("BEGIN; SET LOCAL idle_in_transaction_session_timeout='20s'; "+statement+";\n")
            lock.stdin.flush()
            assert lock.stdout.readline().strip() == 'locked'
            action()
            lock.stdin.write("SELECT 'still held';\n")
            lock.stdin.flush()
            assert lock.stdout.readline().strip() == 'still held'
        finally:
            lock.communicate('ROLLBACK;\n',timeout=5)


def race(command):
    with ThreadPoolExecutor(max_workers=2) as pool:
        return list(pool.map(lambda _: command(),range(2)))


if os.environ.get('PGHOST') != '127.0.0.1' or os.environ.get('PGUSER') != 'engtest' or not __debug__:
    raise RuntimeError('Requires isolated check-core environment')

if sys.argv[1]=='history':
    assert driver('history').endswith('DETECTION_OK')
    sys.exit()

client = TestSession(int(sys.argv[1]))
client.login()
times = ['00:05:01']+['00:00:00']*5
if len(sys.argv)==3:
    print(send(client,'alpha',times,sys.argv[2]))
    sys.exit()

assert sql("""
SELECT count(*)=5 AND bool_and(e.detection_status='COUNTED' AND e.event_time=s.watermark
 AND a.hit_count=5 AND h.analysis_result->'output'->>'summary'='historical'
 AND EXISTS(SELECT FROM jsonb_array_elements(h.evidence_snapshot->'events') ev WHERE ev->>'logId'=e.id::text))
FROM security_event e JOIN source_detection_state s USING(source_id) JOIN security_alert a USING(source_id)
JOIN alert_analysis h ON h.alert_id=a.id;
""")=='t'
history = sql("SELECT id FROM alert_analysis")
detail = json.loads(client.expect('/api/v1/analyses/'+history,200)[1])
assert detail['result']['output']['summary']=='historical' and len(detail['evidence']['events'])==5
sql("""
CREATE FUNCTION test_suppress() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF TG_OP='INSERT' AND EXISTS(SELECT FROM log_source WHERE id=NEW.source_id AND source_key='rollback')
 THEN RAISE EXCEPTION 'test rollback'; END IF;
 IF NEW.status='SUCCEEDED' AND current_setting('test.fence',true)='on' THEN RETURN NULL; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER test_suppress BEFORE INSERT OR UPDATE ON detection_task FOR EACH ROW EXECUTE FUNCTION test_suppress();
""")
send(client,'rollback',times,status=503)
assert sql("SELECT count(*) FROM ingest_batch; SELECT count(*) FROM security_event; SELECT count(*) FROM log_source;")=='0\n5\n1'
send(client,'alpha',times,'1-2-3-4-5',400)
key = str(uuid4())
a1, replay = race(lambda: subprocess.check_output([sys.executable,__file__,sys.argv[1],key],timeout=20,text=True).strip())
assert a1==replay
assert json.loads(client.expect(base+'/batches/'+a1,200)[1])['detectionStatus']=='PENDING'
assert json.loads(client.expect(base+'/logs?sourceKey=alpha',200)[1])['items'][0]['detectionStatus']=='PENDING'
assert send(client,'alpha',times,key)==a1
send(client,'alpha',times[:-1],key,409)
assert sql("SELECT count(*) FROM ingest_batch; SELECT count(*) FROM detection_task; SELECT count(*) FROM security_event;")=='1\n1\n11'
a2 = send(client,'alpha',['00:00:00','00:00:01','00:06:00','00:06:01'])
# Hold the ingestion clock fixed for two boundary events, independent of host date.
sql(f"""UPDATE security_event SET ingested_at='2025-01-01 00:01Z'
         WHERE batch_id='{a2}' AND event_time>='2025-01-01 00:06Z';""")
_, raw = client.expect(base+'/sources/alpha/ssh-text',200,data=b'invalid',
                       headers={'Content-Type':'text/plain','Idempotency-Key':key})
a3 = json.loads(raw)
assert a3['rejected']==1 and a3['received']==1
client.expect(base+'/sources/alpha/ssh-text?year=2025',409,data=b'invalid',
              headers={'Content-Type':'text/plain','Idempotency-Key':key})
assert sorted(r.splitlines()[-1] for r in race(lambda: driver('race')))==['CLAIMED','EMPTY']
assert driver('recover').endswith('DETECTION_OK')
path = base+'/batches/'+a2
failed = json.loads(client.expect(path,200)[1])
assert failed['canRetry'] and failed['detectionStatus']=='FAILED' and failed['errorCode']=='DETECTION_ERROR'
assert json.loads(client.expect(base+'/batches/'+a3['batchId'],200)[1])['detectionStatus']=='PENDING'
assert send(client,'alpha',times,key)==a1
sql("""
INSERT INTO app_user(username,password_hash) SELECT 'batch_analyst',password_hash FROM app_user WHERE username='testadmin';
INSERT INTO app_user_role SELECT u.id,r.id FROM app_user u, app_role r WHERE username='batch_analyst' AND code='ANALYST';
""")
analyst = TestSession(int(sys.argv[1]))
analyst.login(username='batch_analyst')
analyst.expect(path,404)
analyst.expect(path+'/retry',403,method='POST')
client.expect(path+'/retry',403,method='POST',with_csrf=False)
b1 = send(analyst,'beta',times[::-1],key)
analyst.expect(base+'/batches/'+b1,200)
assert driver('race').endswith('CLAIMED')
assert sql(f"SELECT status FROM detection_task WHERE batch_id='{b1}'")=='RUNNING'
sql(f"UPDATE detection_task SET lease_until=now()-interval '1 second' WHERE batch_id='{b1}';")
while_locked("SELECT 'locked' FROM app_user WHERE username='testadmin' FOR UPDATE",
             lambda: client.expect(path,200))
while_locked(f"SELECT 'locked' FROM source_detection_state WHERE source_id=(SELECT source_id FROM ingest_batch WHERE id='{a2}') FOR KEY SHARE",
             lambda: client.expect(path+'/retry',200,method='POST'))
client.expect(path+'/retry',409,method='POST')
assert sql(f"""SELECT count(*) FROM detection_retry_audit a JOIN detection_task t ON t.id=a.task_id
              JOIN app_user u ON u.id=a.actor_id WHERE batch_id='{a2}' AND username='testadmin'
              AND t.rule_snapshot_version='fixed-v1' AND attempt_count=0""")=='1'
out = driver('finish')
assert out.endswith('DETECTION_OK')
for line in out.splitlines():
    if line.startswith('PLAN '):
        print(line)
assert sql("""SELECT source_key,last_received_seq,last_completed_seq,blocked FROM source_detection_state
 JOIN log_source ON log_source.id=source_id WHERE source_key IN ('alpha','beta') ORDER BY 1""")=='alpha|3|3|f\nbeta|1|1|f'
assert sql(f"""SELECT string_agg(detection_status,',' ORDER BY event_time) FROM security_event
              WHERE batch_id='{a2}'""")=='TOO_LATE,COUNTED,COUNTED,FUTURE_EVENT_TIME'
assert sql("""SELECT count(*) FROM source_detection_state s JOIN log_source l ON s.source_id=l.id
    WHERE (source_key='alpha' AND watermark='2025-01-01 00:05:01Z')
       OR (source_key='beta' AND watermark='2025-01-01 00:05:01Z')""")=='2'
assert sql("SELECT hit_count FROM security_alert a JOIN log_source l ON l.id=a.source_id WHERE source_key='beta'")=='5'
assert json.loads(client.expect(path,200)[1])['alertsUpdated']==1
summary = json.loads(client.expect(path,200)[1])
assert (summary['counted'], summary['tooLate'], summary['futureEvents']) == (2,1,1)
raw_events = json.loads(client.expect(base+'/logs?sourceKey=alpha',200)[1])['items']
assert {e['detectionStatus'] for e in raw_events}=={'TOO_LATE','COUNTED','FUTURE_EVENT_TIME'}
# Same source, two host clocks. Keep the raw event windows while capping progress at receipt.
ahead = send(client, 'clock-skew', ['00:09:58'] * 5)
behind = send(client, 'clock-skew', ['00:04:57'] * 5)
sql(f"""UPDATE security_event SET ingested_at='2025-01-01 00:04:59Z'
        WHERE batch_id IN ('{ahead}','{behind}');""")
assert driver('skew').endswith('DETECTION_OK')
assert sql("""SELECT watermark='2025-01-01 00:04:59Z' AND last_completed_seq=2
              FROM source_detection_state JOIN log_source ON source_id=id WHERE source_key='clock-skew'""")=='t'
assert sql("""SELECT count(*)=2 AND min(window_start)='2025-01-01 00:00Z'
              AND max(window_start)='2025-01-01 00:05Z' AND min(hit_count)=5
              FROM security_alert a JOIN log_source l ON l.id=a.source_id WHERE source_key='clock-skew'""")=='t'
assert send(analyst,'alpha',times,key)!=a1
assert driver('exhaust').endswith('DETECTION_OK')
assert sql("SELECT count(*) FROM detection_task WHERE error_code='LEASE_EXPIRED' AND status='FAILED' AND attempt_count=3")=='1'
for order in (times, times[::-1]):
    body = [{'externalEventId':'conflicting','eventTime':'2025-01-01T'+t+'Z','sourceIp':ip} for t in order]
    _, raw = client.expect(base+'/sources/conflict/ssh-failures',200,data=json.dumps({'events':body}).encode(),
                           headers={'Content-Type':'application/json'})
    assert json.loads(raw)['rejected']==len(order)
