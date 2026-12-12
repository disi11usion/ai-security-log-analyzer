"""Run ENG-002 against a private native PostgreSQL cluster and the packaged Mock application."""

from contextlib import nullcontext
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

BACKEND = Path(__file__).resolve().parents[1]
TARGET = BACKEND / 'target'


def free_port():
    with socket.socket() as sock:
        sock.bind(('127.0.0.1', 0))
        return str(sock.getsockname()[1])


def run(env, *command, timeout=90):
    # Never forward raw HTTP assertions, SQL or application logs to CI artifacts.
    return subprocess.run(command, env=env, cwd=Path(env['PGDATA']).parent,
                          check=True, timeout=timeout,
                          capture_output=True, text=True).stdout.strip()


def check_database(env, database):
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
    if (name, port, connected) != (database, env['PGPORT'], 't') or not migrations or result[1:] != migrations:
        raise RuntimeError('Unexpected JDBC target or Flyway migration history')
    return f'PostgreSQL {major}.{minor}, pgvector {vector}, {len(migrations)} migrations'


def check_suite(env, jar, suite, work):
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
    log = work / 'startup.log'
    with log.open('w') as output, fixture() as fixture_port:
        if vector:
            app_env['KNOWLEDGE_EMBEDDING_BGE_FIXTURE_PORT'] = str(fixture_port)
        if chat:
            app_env['ANALYSIS_CHAT_FIXTURE_PORT'] = str(fixture_port)
        port = free_port()
        app_env['SERVER_PORT'] = port
        app = subprocess.Popen(['java', '-jar', jar], env=app_env, cwd=work,
                               stdout=output, stderr=subprocess.STDOUT)
        try:
            for _ in range(240):
                if app.poll() is not None:
                    raise RuntimeError('Application exited during startup')
                if 'Local administrator was initialized' in log.read_text():
                    break
                time.sleep(.25)
            else:
                raise TimeoutError('Application startup exceeded 60 seconds')
            evidence = check_database(env, database)
            args = ['--database', database] if suite != 'demo' else []
            if vector:
                args.append('--bge-fixture')
            if chat:
                args.append('--chat-fixture')
            script = 'mock-analysis' if chat else suite
            run(env, sys.executable, BACKEND / 'scripts' / f'check-{script}.py', '--port', port, *args)
            return evidence
        finally:
            app.terminate()
            try:
                app.wait(15)
            except subprocess.TimeoutExpired:
                app.kill()
                app.wait()


def main():
    if not __debug__:
        raise RuntimeError('Integration checks require Python assertions')
    jar, = TARGET.glob('*.jar')
    with tempfile.TemporaryDirectory() as directory, (TARGET / 'core.txt').open('w') as report:
        work = Path(directory)
        env = {key: os.environ[key] for key in ('PATH', 'JAVA_HOME', 'HOME', 'TMPDIR') if key in os.environ}
        env.update(PGDATA=str(work / 'cluster'), PGHOST='127.0.0.1', PGPORT=free_port(),
                   PGUSER='engtest', PGPASSWORD=secrets.token_hex(16), PGCONNECT_TIMEOUT='5',
                   AUTH_TEST_USERNAME='testadmin', AUTH_TEST_PASSWORD=secrets.token_hex(16),
                   NO_PROXY='127.0.0.1', LANG='C')
        (work / 'password').write_text(env['PGPASSWORD'] + '\n')
        subprocess.run(['initdb', '-U', env['PGUSER'], '--pwfile=password', '-A', 'scram-sha-256',
                        '--locale=C', '-E', 'UTF8'], cwd=work, env=env, check=True, timeout=60,
                       capture_output=True)
        run(env, 'pg_ctl', '-o', f"-h 127.0.0.1 -p {env['PGPORT']} -k ''", '-l', 'db.log', '-w', 'start')
        try:
            for suite in ('demo', 'mock-analysis', 'vector-retrieval', 'chat-analysis'):
                print(f'Running {suite}', flush=True)
                try:
                    evidence = check_suite(env, jar, suite, work)
                except Exception as exc:
                    print(f'{suite} FAIL {type(exc).__name__}', file=report)
                    raise
                message = f'{suite} PASS {evidence}'
                print(message)
                print(message, file=report)
        finally:
            run(env, 'pg_ctl', '-m', 'fast', '-w', 'stop')


if __name__ == '__main__':
    main()
