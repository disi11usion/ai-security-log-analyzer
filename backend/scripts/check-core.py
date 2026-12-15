"""Run isolated suites on a native temporary cluster or a disposable CI service."""

import argparse
from concurrent.futures import ThreadPoolExecutor, as_completed
from contextlib import contextmanager, nullcontext
import os
import re
from pathlib import Path
import secrets
import socket
import subprocess
import sys
import tempfile
import time

from bge_fixture import bge_fixture
from chat_fixture import chat_fixture
from cloudflare_fixture import cloudflare_fixture

BACKEND = Path(__file__).resolve().parents[1]
TARGET = BACKEND / 'target'


def free_port():
    with socket.socket() as sock:
        sock.bind(('127.0.0.1', 0))
        return str(sock.getsockname()[1])


def run(env, *command, timeout=90):
    # Never forward raw HTTP assertions, SQL or application logs to CI artifacts.
    return subprocess.run(command, env=env, cwd=env['TMPDIR'],
                          check=True, timeout=timeout,
                          capture_output=True, text=True).stdout.strip()


def check_database(env, database, server_port):
    migrations = sorted(path.name for path in
                        (BACKEND / 'src/main/resources/db/migration').glob('V*.sql'))
    query = """
        SELECT current_database(), inet_server_port(), current_setting('server_version_num'), extversion,
               EXISTS (SELECT FROM pg_stat_activity WHERE datname=current_database()
                       AND application_name LIKE '%JDBC%')
        FROM pg_extension WHERE extname='vector';
        SELECT script FROM flyway_schema_history WHERE success ORDER BY installed_rank;
    """
    result = run(env, 'psql', '-XAt', '-v', 'ON_ERROR_STOP=1', '-d', database, '-c', query,
                 timeout=10).splitlines()
    name, port, version, vector, connected = result[0].split('|')
    major, minor = divmod(int(version), 10000)
    if major != 19:
        raise RuntimeError(f'Expected PostgreSQL 19, connected to {major}.{minor}')
    if not re.fullmatch(r'1\.\d+\.\d+', vector):
        raise RuntimeError(f'Expected stable pgvector >=1.0.0 and <2, connected to {vector}')
    if (name, port, connected) != (database, server_port, 't') or not migrations or result[1:] != migrations:
        raise RuntimeError('Unexpected JDBC target or Flyway migration history')
    return f'PostgreSQL {major}.{minor}, pgvector {vector}, {len(migrations)} migrations'


def check_suite(env, jar, suite, work, server_port):
    started = time.monotonic()
    print(f'Running {suite}', flush=True)
    work.mkdir()
    env = dict(env, TMPDIR=str(work), AUTH_TEST_USERNAME='testadmin', AUTH_TEST_PASSWORD=secrets.token_hex(16))
    vector = suite == 'vector-retrieval'
    chat = suite == 'chat-analysis'
    fixture = {'vector-retrieval': bge_fixture, 'chat-analysis': chat_fixture}.get(suite, nullcontext)
    database = 'auth_test_vector_ai002a' if vector else 'auth_test_ai001_' + suite.replace('-', '_')
    run(env, 'createdb', database)
    app_env = dict(env, SERVER_ADDRESS='127.0.0.1',
                   DATABASE_URL=f"jdbc:postgresql://127.0.0.1:{env['PGPORT']}/{database}",
                   DATABASE_USERNAME=env['PGUSER'], DATABASE_PASSWORD=env['PGPASSWORD'],
                   AUTH_BOOTSTRAP_USERNAME=env['AUTH_TEST_USERNAME'],
                   AUTH_BOOTSTRAP_PASSWORD=env['AUTH_TEST_PASSWORD'])
    if suite == 'detection':
        app_env['DETECTION_WORKER_ENABLED'] = 'false'
        run(env, sys.executable, BACKEND / 'scripts/check-detection.py', 'history')
    log = work / 'startup.log'
    with log.open('w') as output, fixture() as fixture_port:
        if vector:
            app_env['KNOWLEDGE_EMBEDDING_BGE_FIXTURE_PORT'] = str(fixture_port)
        if chat:
            app_env['ANALYSIS_CHAT_FIXTURE_PORT'] = str(fixture_port)
            # Isolate the monthly quota check even on day one of a UTC month.
            app_env['ANALYSIS_FIXTURE_DAILY_BYTES'] = '536870912'
        # Let the OS bind atomically so two starting JVMs cannot select the same port.
        app_env['SERVER_PORT'] = '0'
        command = ['java', '-jar', jar]
        if suite == 'web-cloud':
            command = ['java', f'-Dloader.path={TARGET / "test-classes"}',
                       '-Dloader.main=com.aisecurityloganalyzer.evaluation.cloudflare.OfflineWebChecks',
                       '-cp', jar, 'org.springframework.boot.loader.launch.PropertiesLauncher']
        app = subprocess.Popen(command, env=app_env, cwd=work,
                               stdout=output, stderr=subprocess.STDOUT)
        try:
            for _ in range(240):
                if app.poll() is not None:
                    raise RuntimeError('Application exited during startup')
                startup = log.read_text()
                bound = re.search(r'Tomcat started on port (\d+)', startup)
                if bound and 'Local administrator was initialized' in startup:
                    port = bound[1]
                    break
                time.sleep(.25)
            else:
                raise TimeoutError('Application startup exceeded 60 seconds')
            evidence = check_database(env, database, server_port)
            args = ['--database', database] if suite != 'demo' else []
            if vector:
                args.append('--bge-fixture')
            if chat:
                args.append('--chat-fixture')
            script = 'mock-analysis' if chat else suite
            if suite == 'detection':
                plans = run(env, sys.executable, BACKEND / 'scripts/check-detection.py', port)
                assert 'Execution Time' in plans
                print(plans, flush=True)
            else:
                if suite in ('ssh-text','nginx','log-explorer'):
                    args = []
                try:
                    outcome = run(env, sys.executable, BACKEND / 'scripts' / f'check-{script}.py', '--port', port, *args)
                except subprocess.CalledProcessError as problem:
                    if suite in ('anomaly','web-cloud'):
                        lines = re.findall(r'check-[a-z-]+.py", line (\d+)', problem.stderr)
                        print(suite, 'check failed at lines', lines, flush=True)
                    raise
            if vector or chat:
                diagnostics = log.read_text()
                assert 'outcome=RATE_LIMITED' in diagnostics and 'outcome=BUDGET_DENIED' in diagnostics
                assert 'state=SETTLED outcome=HTTP_OK' in diagnostics
                for marker in ('qa@example.invalid', 'fixture-credential', 'synthetic-private-', 'fixture-safe-retry'):
                    assert marker not in diagnostics
            message = f'{suite} PASS {evidence}, {time.monotonic() - started:.1f}s'
            if suite == 'anomaly':
                message += ''.join('\n'+line for line in outcome.splitlines()
                                   if re.fullmatch(r'ANO [A-Za-z0-9_=., /-]+',line))
            return message
        finally:
            app.terminate()
            try:
                app.wait(50)
            except subprocess.TimeoutExpired:
                app.kill()
                app.wait()
                raise
            if os.name == 'posix' and sys.exc_info()[0] is None:
                diagnostics = log.read_text()
                assert 'WORKERS_STOPPED' in diagnostics
                assert not any(marker in diagnostics for marker in
                               ('DRAIN_TIMEOUT', 'WORKER_SLOT_LOST', 'POLL_START_FAILED'))


@contextmanager
def postgres(env, work, service):
    if service:
        # Docker publishes the database on loopback; inet_server_port() returns its internal port.
        env.update(PGPORT=os.environ['CI_POSTGRES_PORT'], PGPASSWORD=os.environ['CI_POSTGRES_PASSWORD'])
        yield '5432'
        return

    env.update(PGDATA=str(work / 'cluster'), PGPORT=free_port(), PGPASSWORD=secrets.token_hex(16))
    (work / 'password').write_text(env['PGPASSWORD'] + '\n')
    run(env, 'initdb', '-U', env['PGUSER'], '--pwfile=password', '-A', 'scram-sha-256',
        '--locale=C', '-E', 'UTF8', timeout=60)
    run(env, 'pg_ctl', '-o', f"-h 127.0.0.1 -p {env['PGPORT']} -k ''", '-l', 'db.log', '-w', 'start')
    try:
        yield env['PGPORT']
    finally:
        run(env, 'pg_ctl', '-m', 'fast', '-w', 'stop')


def check_runtime(env, jar):
    database = 'auth_test_rev004'
    run(env, 'createdb', database)
    local = dict(env, SERVER_ADDRESS='127.0.0.1',
                 DATABASE_URL=f"jdbc:postgresql://127.0.0.1:{env['PGPORT']}/{database}",
                 DATABASE_USERNAME=env['PGUSER'], DATABASE_PASSWORD=env['PGPASSWORD'])
    web = run(local, 'java', f'-Dloader.path={TARGET / "test-classes"}',
              '-Dloader.main=com.aisecurityloganalyzer.common.RuntimeChecks',
              '-cp', jar, 'org.springframework.boot.loader.launch.PropertiesLauncher', timeout=60)
    assert 'REV004_WEB_PASS' in web and 'WORKERS_STOPPED slots=5' in web
    assert not any(marker in web for marker in ('DRAIN_TIMEOUT', 'WORKER_SLOT_LOST', 'POLL_ERROR',
                                                 'POLL_START_FAILED'))
    cli = run(local, 'java', '-jar', jar, '--spring.main.web-application-type=none', timeout=40)
    assert 'Started SecurityLogAnalyzerApplication' in cli and 'WORKERS_STOPPED' not in cli


def check_cloudflare(env, jar):
    run(env, 'createdb', 'auth_test_ai002d')
    command = ['java', f'-Dloader.path={TARGET / "test-classes"}',
               '-Dloader.main=com.aisecurityloganalyzer.evaluation.cloudflare.CloudflareChecks',
               '-cp', jar, 'org.springframework.boot.loader.launch.PropertiesLauncher']
    with cloudflare_fixture() as port:
        result = run(env, *command, str(port))
        assert result.endswith('CLOUDFLARE_CHECKS_PASS')
        assert 'never-accept-this-as-content' not in result
        attempt, = [line.removeprefix('REPLAY_ID=') for line in result.splitlines() if line.startswith('REPLAY_ID=')]
        offline = {key: env[key] for key in ('PATH', 'HOME', 'JAVA_HOME', 'TMPDIR') if key in env}
        replay = run(offline, 'java', '-Dloader.main=com.aisecurityloganalyzer.evaluation.cloudflare.ChatReplay',
                     '-cp', jar, 'org.springframework.boot.loader.launch.PropertiesLauncher', attempt)
        assert replay.endswith('VALID') and 'mode=ORIGINAL' in replay
    with ThreadPoolExecutor(max_workers=2) as pool:
        results = list(pool.map(lambda _: run(env, *command, 'race').splitlines()[-1], range(2)))
    assert sorted(results) == ['DENIED', 'GRANTED']
    # Verify the packaged runner fails closed without a console. Never pass a credential.
    isolated = dict(env, SERVER_ADDRESS='127.0.0.1', AI_PROVIDER='cloudflare', AI_CLOUD_ENABLED='true',
                    DATABASE_URL=f"jdbc:postgresql://127.0.0.1:{env['PGPORT']}/auth_test_ai002d",
                    DATABASE_USERNAME=env['PGUSER'], DATABASE_PASSWORD=env['PGPASSWORD'])
    denied = subprocess.run(['java', '-Djdk.httpclient.disableRetryConnect=true', '-jar', jar,
                             '--spring.main.web-application-type=none', '--ai.smoke=PING',
                             '--ai.approval=00000000-0000-0000-0000-000000000001'],
                            env=isolated, cwd=env['TMPDIR'], stdin=subprocess.DEVNULL,
                            capture_output=True, text=True, timeout=40)
    assert denied.returncode != 0 and 'Unsafe process settings or missing terminal' in denied.stdout + denied.stderr


def run_suites(env, jar, work, server_port, report):
    started = time.monotonic()
    # Use isolated databases and at most two concurrent application JVMs.
    suites = ('web-cloud', 'anomaly', 'automation', 'detection', 'vector-retrieval', 'chat-analysis', 'mock-analysis', 'demo', 'nginx', 'ssh-text', 'log-explorer', 'auth')
    failures = []
    with ThreadPoolExecutor(max_workers=2) as pool:
        tasks = {pool.submit(check_suite, env, jar, suite, work / suite, server_port): suite for suite in suites}
        for task in as_completed(tasks):
            try:
                message = task.result()
            except Exception as exc:
                failures.append(tasks[task])
                message = f'{tasks[task]} FAIL {type(exc).__name__}'
            print(message, flush=True)
            print(message, file=report, flush=True)
    elapsed = f'Integration suites: {time.monotonic() - started:.1f}s'
    print(elapsed)
    print(elapsed, file=report)
    if failures:
        raise RuntimeError('Failed suites: ' + ', '.join(failures))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--ci-service', action='store_true', help='Use the disposable PostgreSQL service in CI')
    args = parser.parse_args()
    if not __debug__:
        raise RuntimeError('Integration checks require Python assertions')
    jar, = TARGET.glob('*.jar')
    with tempfile.TemporaryDirectory() as directory, (TARGET / 'core.txt').open('w') as report:
        work = Path(directory)
        env = {key: os.environ[key] for key in ('PATH', 'JAVA_HOME', 'HOME') if key in os.environ}
        env.update(TMPDIR=directory, PGHOST='127.0.0.1', PGUSER='engtest', PGCONNECT_TIMEOUT='5',
                   NO_PROXY='127.0.0.1', LANG='C')
        with postgres(env, work, args.ci_service) as server_port:
            run_suites(env, jar, work, server_port, report)
            assert run(env, sys.executable, BACKEND / 'scripts/check-index-fence.py') == 'INDEX_FENCE_PASS'
            print('REV004 locked index renew, publish and failure fencing PASS', file=report)
            check_runtime(env, jar)
            print('REV004 virtual HTTP, executor, shutdown and CLI exit PASS')
            print('REV004 virtual HTTP, executor, shutdown and CLI exit PASS', file=report)
            run(env, 'createdb', 'auth_test_rev003')
            result = run(env, 'java', f'-Dloader.path={TARGET / "test-classes"}',
                         '-Dloader.main=com.aisecurityloganalyzer.detection.repository.ReliabilityChecks',
                         '-cp', jar, 'org.springframework.boot.loader.launch.PropertiesLauncher')
            assert result.endswith('REV003_PASS')
            for line in result.splitlines():
                if line.startswith(('V012 ', 'V013 ', 'V015 ', 'R1 ', 'REV003_PASS')):
                    print(line)
                    print(line, file=report)
            check_cloudflare(env, jar)
            print('Cloudflare local contract and ledger PASS')
            print('Cloudflare local contract and ledger PASS', file=report)


if __name__ == '__main__':
    main()
