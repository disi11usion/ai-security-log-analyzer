"""Run against a freshly provisioned, disposable local database and its packaged backend."""

import argparse
import base64
import json
import os
import re
import subprocess
from uuid import UUID

from auth_test_client import TestSession

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--port', type=int, default=8080)
parser.add_argument('--database', required=True, help='Disposable DB with auth_test_ prefix. PGHOST/PGPORT/PGUSER apply.')
args = parser.parse_args()
if not re.fullmatch(r'auth_test_[a-z0-9_]+', args.database):
    parser.error('Use a disposable database named auth_test_…')

AUTH = '/api/v1/auth'
DEMO = '/api/v1/demo'
ADMIN = os.environ['AUTH_TEST_USERNAME']
ANALYST = 'auth001_test_analyst'


def sql(statement):
    return subprocess.run(
        ['psql', '-XqAt', '-v', 'ON_ERROR_STOP=1', '-v', f'admin={ADMIN}', '-v', f'analyst={ANALYST}',
         '--dbname', args.database],
        input=statement, text=True, check=True, capture_output=True,
    ).stdout.strip()


def replay(cookie, status):
    TestSession(args.port).expect(AUTH + '/me', status, headers={'Cookie': f'SESSION={cookie}'})


def db_session_id(cookie):
    return UUID(base64.b64decode(cookie, validate=True).decode())


anonymous = TestSession(args.port)
for endpoint in ('/logs', '/logs/00000000-0000-0000-0000-000000000000', '/log-sources', '/alerts',
                 '/alerts/00000000-0000-0000-0000-000000000000'):
    anonymous.expect(DEMO + endpoint, 401)
for endpoint in ('/ssh-text', '/ssh-failures'):
    anonymous.expect(DEMO + '/sources/auth-test' + endpoint, 401, method='POST', with_csrf=False)
anonymous.expect(AUTH + '/me', 401)
anonymous.expect(AUTH + '/logout', 401, method='POST', with_csrf=False)
anonymous.login(403, with_csrf=False)
anonymous.login(401, password='incorrect-test-password')
anonymous.login(401, password='x' * 73)
headers, _ = anonymous.expect(AUTH + '/csrf', 401, method='OPTIONS',
                              headers={'Origin': 'https://example.invalid',
                                       'Access-Control-Request-Method': 'GET'})
assert headers['Access-Control-Allow-Origin'] is None
anonymous.login(401, username='unknown-test-user')

admin = TestSession(args.port)
csrf_headers, csrf_body = admin.expect(AUTH + '/csrf', 200)
cookie_header = csrf_headers['Set-Cookie'].lower()
assert 'httponly' in cookie_header and 'samesite=lax' in cookie_header and 'path=/' in cookie_header
assert 'domain=' not in cookie_header and 'no-store' in csrf_headers['Cache-Control']
assert (initial_csrf := json.loads(csrf_body))['token']
old_cookie = admin.session_cookie()
admin.login()
cookie = admin.session_cookie()
assert cookie != old_cookie
replay(old_cookie, 401)
assert sql(f"SELECT count(*) FROM spring_session WHERE session_id = '{db_session_id(cookie)}' AND principal_name = :'admin';") == '1'
assert sql("SELECT CASE WHEN password_hash LIKE '$2a$12$%' THEN 1 ELSE 0 END FROM app_user WHERE username = :'admin';") == '1'
_, current = admin.expect(AUTH + '/me', 200)
assert json.loads(current) == {'username': ADMIN, 'roles': ['ADMIN']}
admin.expect(AUTH + '/admin/status', 204)
admin.expect(DEMO + '/logs', 200)
admin.expect(DEMO + '/sources/auth-test/ssh-text', 403, method='POST', with_csrf=False)
admin.expect(AUTH + '/logout', 403, method='POST', with_csrf=False)
admin.expect(AUTH + '/logout', 403, headers={initial_csrf['headerName']: initial_csrf['token']},
             method='POST', with_csrf=False)
headers, _ = admin.expect(AUTH + '/logout', 204, method='POST')
assert 'max-age=0' in headers['Set-Cookie'].lower()
replay(cookie, 401)
assert sql(f"SELECT count(*) FROM spring_session WHERE session_id = '{db_session_id(cookie)}';") == '0'

admin.login()
sql(f"UPDATE spring_session SET last_access_time = 0, expiry_time = 0 WHERE session_id = '{db_session_id(admin.session_cookie())}';")
admin.expect(AUTH + '/me', 401)

assert sql("""
    INSERT INTO app_user (username, password_hash)
    SELECT :'analyst', password_hash FROM app_user WHERE username = :'admin';
    INSERT INTO app_user_role (user_id, role_id)
    SELECT u.id, r.id FROM app_user u CROSS JOIN app_role r WHERE u.username = :'analyst' AND r.code = 'ANALYST'
    RETURNING 1;
""") == '1'
analyst = TestSession(args.port)
analyst.login(username=ANALYST)
_, current = analyst.expect(AUTH + '/me', 200)
assert json.loads(current)['roles'] == ['ANALYST']
analyst.expect(AUTH + '/admin/status', 403)
analyst.expect(DEMO + '/alerts', 200)
_, receipt = analyst.expect(DEMO + '/sources/auth-test/ssh-text', 200,
               data=b'2026-01-01T00:00:00Z host sshd[310]: Failed password for demo from 192.0.2.48 port 35000 ssh2',
               headers={'Content-Type': 'text/plain'})
batch = DEMO + '/batches/' + json.loads(receipt)['batchId']
analyst.expect(batch,200)
sql("""
    UPDATE app_user_role SET role_id = (SELECT id FROM app_role WHERE code = 'ADMIN')
    WHERE user_id = (SELECT id FROM app_user WHERE username = :'analyst');
""")
analyst.expect(AUTH + '/me', 401)
analyst.expect(batch,401)
analyst.login(username=ANALYST)
analyst.expect(AUTH + '/admin/status', 204)
sql("UPDATE app_user SET enabled = false WHERE username = :'analyst';")
analyst.expect(DEMO + '/logs', 401)
analyst.expect(batch,401)
analyst.login(401, username=ANALYST)

print('PASS: anonymous access, password checks, roles, CSRF, cross-origin preflight, cookie attributes, JDBC session, rotation, expiry, replay, role change and disabled account.')
