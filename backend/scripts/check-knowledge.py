"""Verify document management on a disposable local PostgreSQL database."""

import argparse
from concurrent.futures import ThreadPoolExecutor
import json
import os
from pathlib import Path
import re
import subprocess
from uuid import UUID, uuid4

from auth_test_client import TestSession

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--port', type=int, default=8080)
parser.add_argument('--database', required=True)
args = parser.parse_args()
if not re.fullmatch(r'auth_test_knowledge_[a-z0-9_]+', args.database):
    parser.error('Use a disposable auth_test_knowledge_… database')

ROOT = '/api/v1/knowledge/documents'
ADMIN = os.environ['AUTH_TEST_USERNAME']
ANALYST = 'kb001_test_analyst'
admin = TestSession(args.port)
admin.login()


def sql(statement, *, succeeds=True):
    result = subprocess.run(
        ['psql', '-XqAt', '-v', 'ON_ERROR_STOP=1', '-v', f'admin={ADMIN}', '-v', f'analyst={ANALYST}',
         '--dbname', args.database],
        input=statement, text=True, capture_output=True,
    )
    assert (result.returncode == 0) == succeeds, result.stderr
    return result.stdout.strip()


def call(client, suffix='', status=200, **kwargs):
    headers, body = client.expect(ROOT + suffix, status, **kwargs)
    return headers, json.loads(body) if body and status in (200, 201) else None


def upload(client, suffix='', content=b'initial content', status=201, *, title='Shared notes',
           visibility='SHARED', filename='notes.md', mime='text/markdown', with_csrf=True):
    boundary = uuid4().hex
    payload = b''
    if not suffix:
        for name, value in {'title': title, 'source': 'Original synthetic notes', 'license': 'CC BY 4.0',
                            'visibility': visibility}.items():
            payload += (f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n\r\n'
                        f'{value}\r\n').encode()
    payload += (f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{filename}"\r\n'
                f'Content-Type: {mime}\r\n\r\n').encode() + content + f'\r\n--{boundary}--\r\n'.encode()
    return call(client, suffix, status, method='POST', data=payload, with_csrf=with_csrf,
                headers={'Content-Type': f'multipart/form-data; boundary={boundary}'})


assert sql("SELECT count(*) FROM knowledge_document;") == '0'
anonymous = TestSession(args.port)
call(anonymous, status=401)
upload(anonymous, status=401, with_csrf=False)
upload(admin, status=403, with_csrf=False)
upload(admin, status=415, filename='notes.pdf', mime='application/pdf')
upload(admin, status=400, filename='../notes.md')
upload(admin, status=400, content=b'\xff')
upload(admin, status=400, content=b' \n')
upload(admin, status=413, content=b'a' * 262145)
upload(admin, status=413, content=b'a' * 100001)
upload(admin, status=413, content=b'# header\n' * 513)
assert sql("SELECT count(*) FROM knowledge_document;") == '0'

# Fail on the second chunk, after the document, version and first chunk have been inserted.
sql("""
    CREATE FUNCTION kb_test_reject_second_chunk() RETURNS trigger LANGUAGE plpgsql AS $$
    BEGIN
        IF NEW.chunk_index = 1 THEN
            RAISE EXCEPTION 'synthetic chunk insertion failure';
        END IF;
        RETURN NEW;
    END $$;
    CREATE TRIGGER kb_test_reject_second_chunk BEFORE INSERT ON knowledge_chunk
    FOR EACH ROW EXECUTE FUNCTION kb_test_reject_second_chunk();
""")
try:
    upload(admin, content=b'# one\n\nfirst\n\n# two\n\nsecond\n', status=500)
    assert sql("""SELECT (SELECT count(*) FROM knowledge_document),
                         (SELECT count(*) FROM knowledge_version), (SELECT count(*) FROM knowledge_chunk);""") == '0|0|0'
finally:
    sql("DROP TRIGGER kb_test_reject_second_chunk ON knowledge_chunk; DROP FUNCTION kb_test_reject_second_chunk();")

source = '# 调查 🚦\r\n\r\n' + '防御😀ABC' * 200 + '\r\n\r\n## 复盘\r\n\r\nsafe review.\r\n'
headers, first = upload(admin, content=source.encode())
doc = UUID(first['documentId'])
first_version = UUID(first['version']['id'])
assert headers['Location'].endswith(str(doc)) and first['version']['versionNumber'] == 1
assert call(admin, f'/{doc}')[1]['status'] == 'CHUNKED'

normalized = source.replace('\r\n', '\n')
_, duplicate = upload(admin, f'/{doc}/versions', normalized.encode(), 200)
assert duplicate['duplicate'] and duplicate['version']['id'] == str(first_version)
assert len(call(admin, f'/{doc}/versions')[1]['items']) == 1
_, detail = call(admin, f'/{doc}/versions/{first_version}')
assert normalized == detail['content'] and len(normalized) == detail['version']['characterCount']
_, p1 = call(admin, f'/{doc}/versions/{first_version}/chunks?page=0&size=1')
assert p1['hasNext']
_, p2 = call(admin, f'/{doc}/versions/{first_version}/chunks?page=1&size=1')
assert p1['items'][0]['chunkIndex'] == 0 and p2['items'][0]['chunkIndex'] == 1
_, all_rows = call(admin, f'/{doc}/versions/{first_version}/chunks?size=100')
assert len(all_rows['items']) == first['version']['chunkCount']
for index, chunk in enumerate(all_rows['items']):
    assert chunk['chunkIndex'] == index
    assert chunk['content'] == normalized[chunk['sourceStart']:chunk['sourceEnd']]
    assert chunk['characterCount'] == len(chunk['content']) <= 800
assert all_rows['items'][0]['headingPath'] == ['调查 🚦']
sql(f"""
    INSERT INTO knowledge_chunk (version_id, chunk_index, content, heading_path, source_start, source_end,
                                 character_count, chunking_strategy, strategy_version)
    SELECT version_id, chunk_index, content, heading_path, source_start, source_end, character_count,
           chunking_strategy, strategy_version FROM knowledge_chunk WHERE version_id = '{first_version}' AND chunk_index = 0;
""", succeeds=False)

def concurrent(content):
    session = TestSession(args.port)
    session.login()
    return upload(session, f'/{doc}/versions', content)[1]


with ThreadPoolExecutor(max_workers=2) as executor:
    pending = [executor.submit(concurrent, content) for content in (b'version A', b'version B')]
    results = [future.result() for future in pending]
assert sorted(row['version']['versionNumber'] for row in results) == [2, 3]
assert [item['versionNumber'] for item in call(admin, f'/{doc}/versions')[1]['items']] == [3, 2, 1]
assert call(admin, f'/{doc}/versions/{first_version}')[1] == detail

_, hidden = upload(admin, visibility='RESTRICTED', title='Admin only', filename='hidden.txt', mime='text/plain')
hidden_id = UUID(hidden['documentId'])
hidden_version = UUID(hidden['version']['id'])
call(admin, f'/{doc}/versions/{hidden_version}', 404)
call(admin, f'/{doc}/versions/{hidden_version}/chunks', 404)
call(admin, '?size=101', 400)

sql("""
    INSERT INTO app_user (username, password_hash)
    SELECT :'analyst', password_hash FROM app_user WHERE username = :'admin';
    INSERT INTO app_user_role (user_id, role_id)
    SELECT u.id, r.id FROM app_user u CROSS JOIN app_role r WHERE u.username = :'analyst' AND r.code = 'ANALYST';
""")
analyst = TestSession(args.port)
analyst.login(username=ANALYST)
assert [row['id'] for row in call(analyst)[1]['items']] == [str(doc)]
for suffix in (f'/{doc}', f'/{doc}/versions', f'/{doc}/versions/{first_version}', f'/{doc}/versions/{first_version}/chunks'):
    call(analyst, suffix)
for suffix in (f'/{hidden_id}', f'/{hidden_id}/versions', f'/{hidden_id}/versions/{hidden_version}',
               f'/{hidden_id}/versions/{hidden_version}/chunks'):
    call(analyst, suffix, 404)
upload(analyst, status=403)
upload(analyst, f'/{doc}/versions', status=403)
call(analyst, f'/{doc}/withdraw', 403, method='POST')
call(analyst, f'/{doc}', 403, method='DELETE')
call(admin, f'/{doc}/withdraw', 403, method='POST', with_csrf=False)
call(admin, f'/{doc}', 403, method='DELETE', with_csrf=False)
call(admin, f'/{doc}/withdraw', 204, method='POST')
call(admin, f'/{doc}/withdraw', 204, method='POST')
assert call(admin, f'/{doc}')[1]['status'] == 'WITHDRAWN'
call(analyst, f'/{doc}/versions/{first_version}/chunks', 404)
upload(admin, f'/{doc}/versions', status=409)
call(admin, f'/{doc}', 204, method='DELETE')
call(admin, f'/{doc}', 204, method='DELETE')
assert call(admin, f'/{doc}')[1]['status'] == 'DELETED'
assert call(admin, f'/{doc}/versions/{first_version}')[1] == detail
assert call(analyst)[1]['items'] == []

dataset = Path(__file__).resolve().parents[2] / 'datasets' / 'knowledge'
corpus = json.loads((dataset / 'manifest.json').read_text(encoding='utf-8'))
examples = [dataset / item['path'] for entry in corpus['sources']
            if entry['publication_type'] == 'project_playbook' for item in entry['import_files']]
assert len(examples) >= 8
for file in examples:
    _, result = upload(admin, content=file.read_bytes(), filename=file.name, title=file.stem)
    assert result['version']['chunkCount'] > 0
assert len(call(analyst)[1]['items']) == len(examples)
print('PASS: UTF-8, upload limits, normalized hash, versions, concurrency, constraints, rollback, ownership, visibility, CSRF, withdrawal, deletion and datasets.')
