"""Verify KB-002 against a disposable database and the packaged loopback backend."""

import argparse
import base64
from concurrent.futures import ThreadPoolExecutor
import json
import os
from pathlib import Path
import re
import subprocess
from time import monotonic, sleep
from uuid import UUID, uuid4

from auth_test_client import TestSession

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--port', type=int, required=True)
parser.add_argument('--database', required=True)
parser.add_argument('--bge-fixture', action='store_true')
args = parser.parse_args()
if not re.fullmatch(r'auth_test_vector_[a-z0-9_]+', args.database):
    parser.error('Use an empty disposable auth_test_vector_… database')

KB = '/api/v1/knowledge'
admin = TestSession(args.port)
admin.login()


def sql(query, *, succeeds=True):
    answer = subprocess.run(
        ['psql', '-XqAt', '-v', 'ON_ERROR_STOP=1', '-v', f'admin={os.environ["AUTH_TEST_USERNAME"]}',
         '--dbname', args.database], input=query, text=True, capture_output=True,
    )
    assert (answer.returncode == 0) == succeeds, answer.stderr
    return answer.stdout.strip()


cookie_id = UUID(base64.b64decode(admin.session_cookie(), validate=True).decode())
assert sql(f"SELECT EXISTS (SELECT 1 FROM spring_session WHERE session_id = '{cookie_id}');") == 't'
assert sql("SELECT count(*) FROM knowledge_document;") == '0'


def call(path, *, client=admin, status=200, data=None, headers=None, method=None, with_csrf=True):
    response, raw = client.expect(KB + path, status, method=method, data=data, headers=headers, with_csrf=with_csrf)
    return response, json.loads(raw) if raw and status in (200, 201, 202) else None


def query(text='ssh identity', client=admin, category=None, top_k=5, status=200, with_csrf=True, **options):
    return call('/search', client=client, status=status, with_csrf=with_csrf, method='POST',
                data=json.dumps({'query': text, 'topK': top_k, 'category': category, **options}).encode(),
                headers={'Content-Type': 'application/json'})[1]


def upload(text, title='KB002 example', visibility='SHARED', document=None):
    boundary = uuid4().hex
    body = b''
    if document is None:
        fields = {'title': title, 'source': 'Local test', 'license': 'CC BY 4.0', 'visibility': visibility}
        for field, value in fields.items():
            body += (f'--{boundary}\r\nContent-Disposition: form-data; name="{field}"\r\n\r\n{value}\r\n').encode()
    body += (f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="notes.md"\r\n'
             f'Content-Type: text/markdown\r\n\r\n{text}\r\n--{boundary}--\r\n').encode()
    suffix = '' if document is None else f'/{document}/versions'
    _, result = call('/documents' + suffix, method='POST', status=201, data=body,
                     headers={'Content-Type': f'multipart/form-data; boundary={boundary}'})
    return UUID(result['documentId']), UUID(result['version']['id'])


def enqueue(document, version, *, space=None, client=admin, status=202, with_csrf=True):
    suffix = '' if space is None else f'?spaceId={space}'
    headers, job = call(f'/documents/{document}/versions/{version}/reindex' + suffix,
                        method='POST', client=client, status=status, with_csrf=with_csrf)
    if status == 202:
        assert headers['Location'] == KB + '/index-jobs/' + job['id']
        return job['id']


def wait(job, goal='READY'):
    deadline = monotonic() + 18
    while monotonic() < deadline:
        _, status = call('/index-jobs/' + job)
        if status['status'] in ('READY', 'FAILED'):
            assert status['status'] == goal, status
            return status
        sleep(.15)
    raise AssertionError('Index did not finish')


assert query()['outcome'] == 'NO_ACTIVE_INDEX'
query(client=TestSession(args.port), status=401, with_csrf=False)
query(with_csrf=False, status=403)
query(top_k=11, status=400)
query(text=' ', status=400)
doc, first = upload('# SSH evidence 🚦\n\nssh identity review.\n\n## Corroboration\n\nssh identity timeline.')
assert query()['items'] == []
sessions = (admin, TestSession(args.port))
sessions[1].login()
with ThreadPoolExecutor(max_workers=2) as pool:
    jobs = list(pool.map(lambda client: enqueue(doc, first, client=client), sessions))
assert jobs[0] == jobs[1]
job = wait(jobs[0])
assert job['processed'] == job['chunkCount'] == 2
hits = query(top_k=2)['items']
assert hits == query(top_k=2)['items']
assert len(hits) == 2 and hits[0]['sourceId'] == f'DOC-{doc}'
assert hits[0]['headingPath'] and hits[0]['sourceEnd'] > hits[0]['sourceStart']
assert query(category='PLAYBOOK')['outcome'] == 'NO_MATCHES'
assert query(top_k=1)['items'] == hits[:1]

# An independent space with a different dimension cannot become active before publishing.
space = UUID(call('/index-spaces')[1][0]['id'])
other = UUID(sql("""INSERT INTO embedding_space (provider, model, model_revision, dimensions, metric, preprocessor)
VALUES ('mock','lexical-hash','1',64,'COSINE','unicode-terms-v1') RETURNING id;"""))
call(f'/index-spaces/{other}/activate', status=409, method='POST')
wait(enqueue(doc, first, space=other))
call(f'/index-spaces/{other}/activate', status=204, method='POST')
assert query()['space']['dimensions'] == 64
call(f'/index-spaces/{space}/activate', status=204, method='POST')
assert query()['space']['dimensions'] == 256

# AI-002A: identical content rebuilt into a separate, explicitly synthetic space.
if args.bge_fixture:
    candidate = UUID(sql("""INSERT INTO embedding_space
        (provider, model, model_revision, dimensions, metric, preprocessor)
        VALUES ('mock','@cf/baai/bge-m3','fixture-v1',1024,'COSINE','raw-v1') RETURNING id;"""))
    activate = f'/index-spaces/{candidate}/activate'
    call(activate, status=409, method='POST')
    bad_doc, bad_version = upload('fixture-wrong-dimension')
    rejected = wait(enqueue(bad_doc, bad_version, space=candidate), 'FAILED')
    assert rejected['processed'] == 0 and rejected['failureCode'] == 'INDEXING_FAILED'
    call(activate, status=409, method='POST')
    assert query(top_k=2)['items'] == hits
    rebuild = enqueue(doc, first, space=candidate)
    assert wait(rebuild)['processed'] == 2
    assert query(top_k=2)['items'] == hits
    call(activate, status=204, method='POST')
    retrieved = query('timeline', top_k=2)
    assert retrieved['space']['id'] == str(candidate) and retrieved['space']['dimensions'] == 1024
    assert len(retrieved['items']) == 2 and 'timeline' in retrieved['items'][0]['content']
    assert {row['indexId'] for row in retrieved['items']} == {rebuild}
    for invalid in ('fixture-wrong-dimension', 'fixture-unavailable', 'fixture-redirect'):
        unavailable = query(invalid)
        assert unavailable['outcome'] == 'DEPENDENCY_UNAVAILABLE' and not unavailable['items']
    before = sql("SELECT count(*) FROM fixture_usage")
    assert query('qa@example.invalid', mode='HYBRID')['outcome'] == 'DEPENDENCY_UNAVAILABLE'
    assert sql("SELECT count(*) FROM fixture_usage") == before
    assert query('fixture-timeout')['outcome'] == 'DEPENDENCY_UNAVAILABLE'
    assert sql("SELECT count(*) FROM fixture_usage WHERE state='UNKNOWN' AND outcome='UNAVAILABLE'") == '1'
    assert query('fixture-safe-retry')['outcome'] == 'DEPENDENCY_UNAVAILABLE'
    assert sql("SELECT count(*) FROM fixture_usage WHERE outcome='RATE_LIMITED_UNBILLED' AND actual=0") == '2'
    assert sql("SELECT count(*) FROM fixture_usage WHERE outcome='RATE_LIMITED' AND state='UNKNOWN'") == '1'
    assert sql("SELECT count(DISTINCT purpose) FROM fixture_usage WHERE state='SETTLED' AND actual>0") == '2'
    # Leave room for exactly one maximum response, but not two even after the first settles.
    sql("""INSERT INTO fixture_usage(purpose, model, reserved)
           SELECT 'QUERY','test-hold',67108864 - 1049000 - sum(coalesce(actual,reserved))
           FROM fixture_usage WHERE created_at >= date_trunc('day', now(), 'UTC')""")
    with ThreadPoolExecutor(max_workers=2) as pool:
        results = list(pool.map(lambda client: query('timeline', client=client)['outcome'], sessions))
    assert sorted(results) == ['BUDGET_DENIED', 'FOUND']
    assert query('timeline')['outcome'] == 'BUDGET_DENIED'
    call(f'/index-spaces/{space}/activate', status=204, method='POST')
    assert query(top_k=2)['items'] == hits
    print('PASS: AI-002A loopback contract, isolated rebuild, publication, rejection and rollback.')

# A failed second batch must leave the old publication usable. Retry resumes saved chunks.
_, updated = upload(''.join(f'# Part {i}\n\nssh identity version two {i}.\n\n' for i in range(30)), document=doc)
sql(f"""
CREATE FUNCTION kb_test_bad_vector() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF NEW.version_id = '{updated}' AND EXISTS (
     SELECT 1 FROM knowledge_chunk WHERE id = NEW.chunk_id AND chunk_index >= 24
 ) THEN
   RAISE EXCEPTION 'Synthetic second-batch failure';
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER kb_test_bad_vector BEFORE INSERT ON knowledge_chunk_embedding
FOR EACH ROW EXECUTE FUNCTION kb_test_bad_vector();
""")
broken = enqueue(doc, updated)
failed = wait(broken, 'FAILED')
assert failed['attempts'] == 3 and failed['processed'] == 24
assert {hit['versionId'] for hit in query()['items']} == {str(first)}
sql("DROP TRIGGER kb_test_bad_vector ON knowledge_chunk_embedding; DROP FUNCTION kb_test_bad_vector();")
assert enqueue(doc, updated) == broken
assert wait(broken)['processed'] == 30
assert {hit['versionId'] for hit in query()['items']} == {str(updated)}
enqueue(doc, first, status=409)
if args.bge_fixture:
    call(activate, status=409, method='POST')
    assert query()['space']['id'] == str(space)

restricted, private_version = upload('SSH identity private review.', visibility='RESTRICTED')
fixture = Path(__file__).resolve().parents[2] / 'datasets/knowledge/ssh-brute-force.md'
play, play_version = upload(fixture.read_text(encoding='utf-8'))
enqueue(doc, private_version, status=404)
wait(enqueue(restricted, private_version))
wait(enqueue(play, play_version))
assert query(category='PLAYBOOK')['items'][0]['sourceId'] == 'PLAYBOOK-SSH-001'
assert any(hit['documentId'] == str(restricted) for hit in query('private review', top_k=10)['items'])

sql("""
INSERT INTO app_user (username, password_hash)
SELECT 'kb002_analyst', password_hash FROM app_user WHERE username = :'admin';
INSERT INTO app_user_role (user_id, role_id)
SELECT u.id, r.id FROM app_user u CROSS JOIN app_role r WHERE u.username = 'kb002_analyst' AND r.code = 'ANALYST';
""")
analyst = TestSession(args.port)
analyst.login(username='kb002_analyst')
assert all(hit['documentId'] != str(restricted) for hit in query(client=analyst, top_k=10)['items'])
for mode in ('LEXICAL', 'HYBRID'):
    result = query('SSH identity private review', client=analyst, mode=mode, enhanced=True, sourceLimit=1)
    assert all(hit['documentId'] != str(restricted) for hit in result['items'])
    bilingual = query('SSH 认证失败 暴力破解', category='PLAYBOOK', mode=mode, enhanced=True)
    assert bilingual['outcome'] == 'FOUND' and bilingual['items'][0]['sourceId'] == 'PLAYBOOK-SSH-001'
    assert bilingual['items'][0]['ranking']['lexicalRank'] is not None
    assert bilingual['items'] == query('SSH 认证失败 暴力破解', category='PLAYBOOK', mode=mode, enhanced=True)['items']
assert query('nebula asteroid unrelatedtext', mode='HYBRID', minimumTerms=2)['outcome'] == 'LOW_RELEVANCE'
query(mode='LEXICAL', candidateLimit=61, status=400)
enqueue(play, play_version, client=analyst, status=403)
enqueue(play, play_version, status=403, with_csrf=False)
call('/index-jobs/' + broken, client=analyst, status=403)
call(f'/documents/{play}/withdraw', status=204, method='POST')
assert query(category='PLAYBOOK')['items'] == []
assert query('ssh authentication failure', category='PLAYBOOK', mode='LEXICAL')['items'] == []
assert query('ssh authentication failure', category='PLAYBOOK', mode='HYBRID')['items'] == []
call(f'/documents/{doc}', status=204, method='DELETE')
assert query(client=analyst)['outcome'] == 'NO_ACTIVE_INDEX'
# Hold the publication lock until the worker stages the vector, then withdraw concurrently.
late, late_version = upload('ssh late publication')
lock = subprocess.Popen(['psql', '-XqAt', '--dbname', args.database], stdin=subprocess.PIPE,
                        stdout=subprocess.PIPE, text=True)
try:
    lock.stdin.write("BEGIN; SELECT singleton FROM knowledge_catalog FOR UPDATE;\n")
    lock.stdin.flush()
    assert lock.stdout.readline().strip() == 't'
    late_job = enqueue(late, late_version)
    deadline = monotonic() + 8
    while call('/index-jobs/' + late_job)[1]['processed'] < 1:
        assert monotonic() < deadline, 'Worker did not stage the vector'
        sleep(.1)
    call(f'/documents/{late}/withdraw', status=204, method='POST')
finally:
    lock.communicate("ROLLBACK;\n", timeout=5)
assert wait(late_job, 'FAILED')['failureCode'] == 'STALE_DOCUMENT'
assert query(client=analyst)['outcome'] == 'NO_ACTIVE_INDEX'
sql("UPDATE knowledge_chunk_embedding SET embedding = '[1]'::vector;", succeeds=False)
print('PASS: exact cosine, stable ties, provenance, Top-K, CSRF/RBAC, deduplication, partial retry, dimensions, space switching and withdrawal.')
