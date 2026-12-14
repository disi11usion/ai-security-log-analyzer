"""ANO-001B. Synthetic coverage in check-core's isolated PostgreSQL database only."""
import argparse
from datetime import datetime, timedelta, timezone
import json
from math import isclose
import os
import subprocess
from time import monotonic, sleep
from uuid import uuid4

from auth_test_client import TestSession

parser = argparse.ArgumentParser()
parser.add_argument('--port', required=True, type=int)
parser.add_argument('--database', required=True)
args = parser.parse_args()
if (args.database != 'auth_test_ai001_anomaly' or not __debug__
        or os.environ.get('PGHOST') != '127.0.0.1' or os.environ.get('PGUSER') != 'engtest'):
    raise RuntimeError('Requires isolated check-core environment')
admin = TestSession(args.port)
admin.login()
epoch = datetime(2025, 12, 8, tzinfo=timezone.utc)
baseline = [0, 1, 2] * 10
headers = {'Content-Type': 'application/json'}


def sql(query):
    return subprocess.run(['psql', '-XqAt', '-v', 'ON_ERROR_STOP=1', '-d', args.database],
                          input=query, text=True, capture_output=True, check=True, timeout=10).stdout.strip()


def call(path, status=200, client=admin, **kwargs):
    _, body = client.expect('/api/v1' + path, status, **kwargs)
    return json.loads(body) if body and status < 300 else None


def coverage(source, slots, gaps=False):
    # Internal fixture contract. No public API or ordinary import may vouch for completeness.
    sql(f"""
        INSERT INTO log_source(source_key) VALUES ('{source}');
        INSERT INTO source_detection_state(source_id) SELECT id FROM log_source WHERE source_key='{source}';
        INSERT INTO anomaly_coverage(source_id,window_start,coverage,proof)
        SELECT id,timestamptz '2025-12-08Z'+i*interval '5 minutes',
               CASE WHEN {gaps} AND i=30 THEN 'MISSING' WHEN {gaps} AND i=31 THEN 'INCOMPLETE'
                    ELSE 'COMPLETE' END,'SYNTHETIC'
        FROM log_source,generate_series(0,{slots-1}) i WHERE source_key='{source}';
    """)


def ssh(source, counts, *, key=None, start=0, same_ip=False, prefix='event'):
    events = [dict(externalEventId=f'{prefix}-{i}-{j}', eventTime=(epoch+timedelta(minutes=i*5)).isoformat(),
                   sourceIp='192.0.2.1' if same_ip else f'192.0.2.{j+1}')
              for i, count in enumerate(counts, start) for j in range(count)]
    receipt = call('/demo/sources/'+source+'/ssh-failures',data=json.dumps(dict(events=events)).encode(),
                   headers={**headers, 'Idempotency-Key': str(key or uuid4())})
    return admin.detected(receipt)


def alerts(source):
    return {a['ruleCode']: a for a in call('/demo/alerts') if a['sourceKey'] == source}


def analysis(alert):
    path = '/alerts/' + alert['id'] + '/analyses'
    deadline = monotonic() + 12
    while monotonic() < deadline:
        page = call(path)
        if page['automation']['state'] != 'PENDING' and page['items']:
            job, = page['items']
            if job['status'] not in ('PENDING', 'RUNNING'):
                assert job['status'] == 'SUCCEEDED' and job['triggerKind'] == 'AUTO'
                return job['id'], page['automation']['reason']
        sleep(.08)
    raise TimeoutError('Automatic analysis did not finish')


def policy(enabled):
    current = call('/analysis-policies')
    call('/analysis-policies/1', method='PATCH', headers=headers,
         data=json.dumps(dict(current, enabled=enabled, cooldownSeconds=0)).encode())


call('/anomalies',401,TestSession(args.port))
call('/anomalies/'+str(uuid4()),404)
call('/anomalies?size=201',400)
ssh('untrusted', [1, 2, 1])
assert call('/anomalies') == []
policy(True)
coverage('distributed', 33, gaps=True)
counts = baseline + [0, 0, 6, 1]
key = uuid4()
receipt = ssh('distributed',counts,key=key)
assert receipt['alertsUpdated'] == 1
alert = alerts('distributed')['ANO-SSH-001']
assert alert['sourceIp'] is None and alert['hitCount'] == 6
signal = alert['signal']
assert signal['samples'] == 30 and signal['mean'] == 1 and isclose(signal['score'],5/(20/29)**.5)
path = '/anomalies/' + signal['resultId']
original = call(path)
assert original['result']['revision'] == 1 and len(original['baseline']) == 30
assert not original['fixedAlerts'] and len(set(original['evidence'])) == 6
assert call(path+'?size=2&page=1')['evidence'] == original['evidence'][2:4]
assert [e['id'] for e in call('/demo/alerts/'+alert['id'])['evidence']] == original['evidence']
rows = call('/anomalies?size=200')
assert len(rows) == 99
assert {'MISSING','INCOMPLETE','ZERO_VARIANCE','INSUFFICIENT_HISTORY','ANOMALY'} <= {r['outcome'] for r in rows}
assert any(r['coverage']=='COMPLETE_ZERO' and r['observed']==0 for r in rows)
assert all(r['score'] is None and r['observed'] is None for r in rows if r['coverage'] in ('MISSING','INCOMPLETE'))
job, reason = analysis(alert)
snapshot = call('/analyses/'+job)['evidence']
assert snapshot['signal']==signal and snapshot['version']==3 and snapshot['statistics']['observedCount']==6
assert reason=='FIRST_MATCH'
assert ssh('distributed',counts,key=key)['batchId']==receipt['batchId']
assert ssh('distributed',counts)['duplicate']==sum(counts)
assert len(call('/anomalies?size=200'))==99
# Exactly on the inclusive five-minute lateness boundary. The earlier batch remains reproducible.
ssh('distributed',[1],start=32,prefix='late')
latest = alerts('distributed')['ANO-SSH-001']
assert latest['id']==alert['id'] and latest['hitCount']==7 and latest['signal']['revision']==2
assert call(path)==original and call('/analyses/'+job)['evidence']==snapshot
assert len(call('/anomalies?size=200'))==102
ssh('distributed',[1],start=31,prefix='expired')
assert len(call('/anomalies?size=200'))==102
assert analysis(latest)==(job,'BELOW_DELTA')

# Same IP shares a fixed rule. Preserve the two alert identities and make one analysis.
coverage('shared',31)
ssh('shared',baseline+[6,1],same_ip=True)
pair = alerts('shared')
fixed,stat = pair['RULE-SSH-001'],pair['ANO-SSH-001']
assert call('/anomalies/'+stat['signal']['resultId'])['fixedAlerts']==[fixed['id']]
assert analysis(stat)==(analysis(fixed)[0],'SHARED_EVIDENCE')
assert sql("SELECT count(*) FROM analysis_admission")=='2'

# Both source-wide HTTP metrics cross threshold together. Evidence differs by HTTP status.
coverage('web',31)
lines = []
for i,n in enumerate(baseline+[6,1]):
    for j in range(n+1):
        stamp = (epoch+timedelta(minutes=i*5)).strftime('%d/Dec/%Y:%H:%M:%S +0000')
        lines.append(f'192.0.2.8 - - [{stamp}] "GET /health HTTP/1.1" {404 if j<n else 200} 10 "-" "-"')
admin.detected(call('/demo/sources/web/nginx-text',headers={'Content-Type':'text/plain'},data='\n'.join(lines).encode()))
pair = alerts('web')
requests,errors = pair['ANO-HTTP-001'],pair['ANO-HTTP-002']
assert requests['hitCount']==7 and errors['hitCount']==6
assert all(e['httpStatus']==404 for e in call('/demo/alerts/'+errors['id'])['evidence'])
assert analysis(requests)[0]==analysis(errors)[0]
assert sql("SELECT count(*) FROM analysis_admission")=='3'
policy(False)

# Frozen synthetic benchmark. Labels describe simulated incidents, independent of the threshold.
# Four calibration windows precede the 16-window holdout. The closing marker is outside coverage.
calibration = [1, 2, 1, 0]
holdout = [1, 4, 2, 8, 1, 0, 3, 2, 9, 1, 2, 6, 1, 1, 2, 0]
incidents = {3, 8, 11}
series = baseline + calibration + holdout
coverage('quality',len(series))
begin = monotonic()
batch = ssh('quality',series+[1])
all_results = call('/anomalies?size=200')
visible_ms = (monotonic()-begin)*1000
# The observed DB time after the first successful GET bounds publication latency from above.
observed_at = sql("SELECT clock_timestamp()")
results = sorted((r for r in all_results if r['sourceKey']=='quality' and r['metric']=='SSH_FAILURES'),
                 key=lambda r: r['windowStart'])
assert len(results)==len(series) and [r['observed'] for r in results]==series
assert all(r['outcome']=='INSUFFICIENT_HISTORY' for r in results[:30])
assert all(r['samples']==i for i,r in enumerate(results))
evaluated = results[len(baseline)+len(calibration):]
predictions = {i for i,r in enumerate(evaluated) if r['outcome']=='ANOMALY'}
scored = {i for i,r in enumerate(evaluated) if r['score'] is not None}
tp,fp = len(predictions & incidents),len(predictions-incidents)
fn,tn = len((incidents & scored)-predictions),len(scored-incidents-predictions)
assert (tp,fp,fn,tn)==(2,1,1,12)
assert predictions-incidents=={1} and incidents-predictions=={11}
assert sql("""
    SELECT count(*) FROM analysis_intent i JOIN security_alert a ON i.alert_id=a.id
    JOIN log_source s ON s.id=a.source_id WHERE source_key='quality' AND reason='POLICY_DISABLED'
""")=='3'
print(f'ANO holdout={len(evaluated)} unscored={len(evaluated)-len(scored)} TP={tp} FP={fp} TN={tn} FN={fn} '
      f'precision={tp/(tp+fp):.4f} recall={tp/(tp+fn):.4f} F1={2*tp/(2*tp+fp+fn):.4f} FPR={fp/(fp+tn):.4f}')
print(f'ANO FP_index=1 Z={evaluated[1]["score"]:.3f} FN_index=11 Z={evaluated[11]["score"]:.3f} '
      f'http_replay_ms={visible_ms:.1f}')
# Report actual wall time separately from the simulated event timeline.
timings = sql(f"""
    SELECT round(extract(epoch FROM (t.completed_at-b.created_at))*1000,1),
           round(extract(epoch FROM (t.completed_at-t.started_at))*1000,1),
           round(extract(epoch FROM (timestamptz '{observed_at}'-t.started_at))*1000,1)
    FROM detection_task t JOIN ingest_batch b ON b.id=t.batch_id WHERE b.id='{batch["batchId"]}'
""").split('|')
print(f'ANO receipt_to_complete_ms={timings[0]} processing_ms={timings[1]} visible_upper_ms={timings[2]}')

# Cross the internal 64-window page boundary. Reject the first completion after the
# statistical writes and verify rollback/retry, including the unique analysis intent.
coverage('rollback',66)
sql("""
    CREATE SEQUENCE reject_once;
    CREATE FUNCTION abort_completion() RETURNS trigger LANGUAGE plpgsql AS $$
    BEGIN
        IF NEW.status='SUCCEEDED' AND nextval('reject_once')=1 THEN
            RAISE EXCEPTION 'controlled completion failure';
        END IF;
        RETURN NEW;
    END $$;
    CREATE TRIGGER test_rollback BEFORE UPDATE ON detection_task FOR EACH ROW EXECUTE FUNCTION abort_completion();
""")
retried = ssh('rollback',[0,1,2,1]*16+[7,1])
assert sql(f"SELECT attempt_count FROM detection_task WHERE batch_id='{retried['batchId']}'")=='2'
assert sql(f"SELECT count(*) FROM anomaly_window WHERE batch_id='{retried['batchId']}'")=='65'
assert sql(f"SELECT count(*) FROM analysis_intent WHERE batch_id='{retried['batchId']}'")=='1'
assert sql(f"SELECT count(*) FROM anomaly_window WHERE batch_id='{retried['batchId']}' AND revision<>1")=='0'
assert alerts('rollback')['ANO-SSH-001']['signal']['samples']==64
