"""Optional Chrome regression using a built JAR, frontend dist and isolated playwright-core."""
import contextlib
import importlib.util
import os
from pathlib import Path
import secrets
import subprocess
import tempfile
import time
import urllib.request

BACKEND = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location('core', BACKEND / 'scripts/check-core.py')
core = importlib.util.module_from_spec(spec)
spec.loader.exec_module(core)


@contextlib.contextmanager
def server(command, config, work):
    with subprocess.Popen(command, cwd=work, env=config, stdout=subprocess.DEVNULL, stderr=subprocess.STDOUT) as proc:
        try:
            yield proc
        finally:
            proc.terminate()
            try:
                proc.wait(15)
            except subprocess.TimeoutExpired:
                proc.kill()


def ready(proc, endpoint):
    for _ in range(140):
        if proc.poll() is not None:
            raise RuntimeError('Local server exited during startup')
        try:
            with urllib.request.urlopen(endpoint, timeout=1):
                return
        except OSError:
            time.sleep(.2)
    raise RuntimeError('Local startup timed out')


def verify(tmp):
    env = {k: os.environ[k] for k in ('PATH', 'JAVA_HOME', 'HOME') if k in os.environ}
    env.update(TMPDIR=tmp, PGHOST='127.0.0.1', PGUSER='engtest', LANG='C', NO_PROXY='127.0.0.1')
    with core.postgres(env, Path(tmp), False), contextlib.ExitStack() as stack:
        core.run(env, 'createdb', 'auth_test_browser')
        jar, = core.TARGET.glob('*.jar')
        port = core.free_port()
        secret = secrets.token_hex(12)
        api = 'http://127.0.0.1:' + port
        config = dict(env, SERVER_ADDRESS='127.0.0.1', SERVER_PORT=port,
                      DATABASE_URL='jdbc:postgresql://127.0.0.1:' + env['PGPORT'] + '/auth_test_browser',
                      DATABASE_USERNAME='engtest', DATABASE_PASSWORD=env['PGPASSWORD'],
                      AUTH_BOOTSTRAP_USERNAME='tester', AUTH_BOOTSTRAP_PASSWORD=secret)
        backend = stack.enter_context(server(['java', '-jar', jar], config, tmp))
        ready(backend, api + '/api/v1/auth/csrf')
        web = core.free_port()
        url = 'http://127.0.0.1:' + web
        preview = ['bun', '--bun', 'vite', 'preview', '--host', '127.0.0.1', '--strictPort', '--port', web]
        frontend = stack.enter_context(server(preview, dict(env, DEMO_BACKEND_URL=api), BACKEND.parent / 'frontend'))
        ready(frontend, url)
        psql = ['psql', '-XqAt', '-v', 'ON_ERROR_STOP=1', '-d', 'auth_test_browser', '-c']
        for _ in range(100):
            if core.run(env, *psql, "SELECT count(*) FROM app_user WHERE username='tester'") == '1':
                break
            time.sleep(.1)
        else:
            raise RuntimeError('Administrator not ready')
        core.run(env, *psql, """
            INSERT INTO app_user(username,password_hash) SELECT 'analyst',password_hash FROM app_user WHERE username='tester';
            INSERT INTO app_user_role SELECT u.id,r.id FROM app_user u,app_role r WHERE username='analyst' AND code='ANALYST';
            CREATE TABLE fixture_control (broken boolean);
            INSERT INTO fixture_control VALUES(false);
            CREATE FUNCTION reject_fixture() RETURNS trigger LANGUAGE plpgsql AS $$
            BEGIN
              IF NEW.status='SUCCEEDED' AND (SELECT broken FROM fixture_control) THEN
                RAISE EXCEPTION 'controlled failure';
              END IF;
              RETURN NEW;
            END $$;
            CREATE TRIGGER fail_fixture BEFORE UPDATE ON detection_task FOR EACH ROW EXECUTE FUNCTION reject_fixture();
        """)
        subprocess.run(['node', BACKEND / 'scripts/rev003-browser.cjs'], env=dict(env, REV_PASS=secret, BASE=url),
                       cwd=tmp, timeout=165, check=True)


if __name__ == '__main__':
    with tempfile.TemporaryDirectory() as tmp:
        verify(tmp)
