"""Short local A/B comparison using strictly disposable PostgreSQL and synthetic traffic."""
import argparse
from concurrent.futures import ThreadPoolExecutor
import importlib.util
import json
import math
import os
from pathlib import Path
import re
import secrets
import subprocess
import tempfile
import time

from auth_test_client import TestSession

spec = importlib.util.spec_from_file_location('core', Path(__file__).with_name('check-core.py'))
core = importlib.util.module_from_spec(spec)
spec.loader.exec_module(core)


def percentiles(values):
    ordered = sorted(values)
    return [round(ordered[math.ceil(len(values) * p) - 1], 2) for p in (.50, .95, .99)]


def workload(port, rate, seconds, pid, log, sql, user, password):
    clients = [TestSession(port) for _ in range(11)]
    for client in clients:
        client.login(username=user, password=password)
        client.expect('/api/v1/demo/logs', 200)
    samples = []
    rss = []
    backlog = []

    def observe():
        rows = re.findall(r'^SAMPLE (.*)$', log.read_text(), re.M)
        if not rows:
            raise RuntimeError('Missing JVM counters')
        samples.append(tuple(map(int, rows[-1].split())))
        rss.append(int(subprocess.check_output(['ps', '-o', 'rss=', '-p', str(pid)])))
        backlog.append(int(sql("SELECT count(*) FROM detection_task WHERE status IN ('PENDING','RUNNING')")))
        if backlog[-1] > 1500 or rss[-1] > 1536 * 1024:
            raise RuntimeError('Load guard reached')

    def submit(i):
        events = [dict(externalEventId=f'b{i}-{j}', eventTime='2026-12-01T12:00:00Z',
                       sourceIp=f'192.0.2.{j+1}') for j in range(25)]
        before = time.monotonic()
        _, data = clients[0].expect(f'/api/v1/demo/sources/bench-{i%8}/ssh-failures', 200,
                                    data=json.dumps(dict(events=events)).encode(),
                                    headers={'Content-Type': 'application/json'})
        if json.loads(data)['accepted'] != 25:
            raise RuntimeError('Batch count mismatch')
        return (time.monotonic() - before) * 1000

    def read(client):
        results = []
        for i in range(seconds):
            time.sleep(max(0, start + i - time.monotonic()))
            before = time.monotonic()
            client.expect('/api/v1/demo/logs?size=50', 200)
            results.append((time.monotonic() - before) * 1000)
        return results

    observe()
    start = time.monotonic()
    with ThreadPoolExecutor(max_workers=10) as executor:
        reads = [executor.submit(read, client) for client in clients[1:]]
        writes = []
        for i in range(rate * seconds):
            time.sleep(max(0, start + i / rate - time.monotonic()))
            writes.append(submit(i))
            if i % rate == rate - 1:
                observe()
        queries = [value for future in reads for value in future.result()]
    time.sleep(max(0, start + seconds - time.monotonic()))
    observe()
    elapsed = time.monotonic() - start
    completed = int(sql("SELECT count(*) FROM detection_task WHERE status='SUCCEEDED'"))
    if elapsed > seconds * 1.1:
        raise RuntimeError('Driver missed target load')
    deadline = time.monotonic() + seconds * 2 + 10
    while int(sql("SELECT count(*) FROM detection_task WHERE status='SUCCEEDED'")) < len(writes):
        if time.monotonic() >= deadline:
            raise RuntimeError('Queue failed to drain')
        time.sleep(.25)
    delays = [float(x) for x in sql('SELECT extract(epoch FROM completed_at-created_at)*1000 FROM detection_task').split()]
    if len(delays) != len(writes) or int(sql("SELECT count(*) FROM security_event WHERE detection_status='PENDING'")):
        raise RuntimeError('Unaccounted work')
    cpu, _, count, wait = [b - a for a, b in zip(samples[0], samples[-1])]
    return dict(reads=len(queries), writes=len(writes), read_ms=percentiles(queries), post_ms=percentiles(writes),
                detect_ms=percentiles(delays), events_s=round(completed * 25 / elapsed, 1),
                cpu_pct=round(cpu / elapsed / 1e7, 1), heap_mib=round(max(s[1] for s in samples)/2**20),
                rss_mib=round(max(rss)/1024), acquire_us=round(wait/count/1000, 2), peak_queue=max(backlog),
                end_queue=backlog[-1])


def trial(env, jar, database, rate, seconds):
    core.run(env, 'createdb', database)

    def sql(query):
        return core.run(env, 'psql', '-XqAt', '-v', 'ON_ERROR_STOP=1', '-d', database, '-c', query)

    secret = secrets.token_hex(12)
    settings = dict(env, DATABASE_URL=f"jdbc:postgresql://127.0.0.1:{env['PGPORT']}/{database}",
                    SERVER_ADDRESS='127.0.0.1', DATABASE_USERNAME=env['PGUSER'], DATABASE_PASSWORD=env['PGPASSWORD'],
                    AUTH_BOOTSTRAP_USERNAME='bench', AUTH_BOOTSTRAP_PASSWORD=secret)
    log = Path(env['TMPDIR']) / 'app.log'
    command = ['java', '-Xms128m', '-Xmx512m', '-XX:ActiveProcessorCount=4',
               f'-Dloader.path={core.TARGET / "test-classes"}',
               '-Dloader.main=com.aisecurityloganalyzer.common.BenchmarkProbe',
               '-cp', jar.resolve(), 'org.springframework.boot.loader.launch.PropertiesLauncher']
    with log.open('w') as output, subprocess.Popen(command, cwd=env['TMPDIR'], env=settings,
                                                   stdout=output, stderr=subprocess.STDOUT) as proc:
        try:
            for _ in range(200):
                port = re.search(r'^PORT (\d+)', log.read_text(), re.M)
                if port:
                    break
                if proc.poll() is not None:
                    raise RuntimeError('Application startup failed')
                time.sleep(.2)
            else:
                raise TimeoutError('Application startup exceeded 40s')
            sql("""INSERT INTO log_source(source_key) VALUES ('seed');
                INSERT INTO security_event(source_id,event_time,source_ip,event_type,detection_status)
                SELECT id, now()-n*interval '1 second','192.0.2.1','AUTH_FAILURE','COUNTED'
                FROM log_source,generate_series(1,100000) n; ANALYZE security_event;""")
            results = workload(port[1], rate, seconds, proc.pid, log, sql, 'bench', secret)
        finally:
            before = time.monotonic()
            proc.terminate()
            try:
                proc.wait(50)
            except subprocess.TimeoutExpired:
                proc.kill()
                raise
    diagnostics = log.read_text()
    if any(marker in diagnostics for marker in ('POLL_ERROR', 'DRAIN_TIMEOUT', 'WORKER_SLOT_LOST')):
        raise RuntimeError('Worker failure')
    results.update(jar=jar.name, rate=rate, shutdown_ms=round((time.monotonic()-before)*1000),
                   lease_lost=diagnostics.count('LEASE_LOST'))
    print(json.dumps(results), flush=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('jars', nargs='+', type=Path)
    parser.add_argument('--seconds', type=int, default=20, choices=range(5, 301), metavar='5..300')
    parser.add_argument('--rounds', type=int, default=1, choices=range(1, 4))
    args = parser.parse_args()
    with tempfile.TemporaryDirectory() as tmp:
        env = {key: os.environ[key] for key in ('HOME', 'PATH', 'JAVA_HOME') if key in os.environ}
        env.update(TMPDIR=tmp, PGHOST='127.0.0.1', PGUSER='engtest', NO_PROXY='127.0.0.1', LANG='C')
        with core.postgres(env, Path(tmp), False):
            for iteration in range(args.rounds):
                for rate in (4, 12):
                    for index, jar in enumerate(args.jars[::1 if iteration % 2 == 0 else -1]):
                        trial(env, jar, f'auth_test_bench_{iteration}_{rate}_{index}', rate, args.seconds)
