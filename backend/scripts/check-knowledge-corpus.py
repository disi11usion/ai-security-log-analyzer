"""Import the complete KB corpus into an empty, verified disposable local database."""

import argparse
import base64
from hashlib import sha256
import json
from pathlib import Path
import re
import subprocess
from time import monotonic, sleep
from uuid import UUID, uuid4

from auth_test_client import TestSession

MANIFEST = Path(__file__).resolve().parents[2] / 'datasets' / 'knowledge' / 'manifest.json'
API = '/api/v1/knowledge/documents'


def multipart(fields, filename, content):
    boundary = uuid4().hex
    parts = [
        (f'--{boundary}\r\nContent-Disposition: form-data; name="{k}"\r\n\r\n{value}\r\n').encode()
        for k, value in fields.items()
    ]
    parts.extend([
        (f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{filename}"\r\n'
         'Content-Type: text/markdown\r\n\r\n').encode() + content + b'\r\n',
        f'--{boundary}--\r\n'.encode(),
    ])
    return b''.join(parts), {'Content-Type': f'multipart/form-data; boundary={boundary}'}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--port', type=int, required=True)
    parser.add_argument('--database', required=True, help='Requires auth_test_knowledge_corpus_ prefix')
    parser.add_argument('--index', action='store_true', help='Publish the imported versions in the active vector space')
    parser.add_argument('--record-counts', action='store_true', help='Write measured chunk counts to the manifest after a complete pass')
    parser.add_argument('--phase', choices=('all','original','qa','kb003'), default='all',
                        help='Load original corpus first, then QA additions, then KB-003 additions for ablations')
    args = parser.parse_args()
    if not re.fullmatch(r'auth_test_knowledge_corpus_[a-z0-9_]+', args.database):
        parser.error('Refusing to import outside an auth_test_knowledge_corpus_… database')
    manifest = json.loads(MANIFEST.read_text(encoding='utf-8'))
    entries = [(source, item) for source in manifest['sources'] for item in source['import_files']]
    def phase(source):
        if source.get('batch') == 'KB-003':
            return 'kb003'
        return 'qa' if source['source_id'].startswith('PLAYBOOK-QA2-') else 'original'
    if args.phase != 'all':
        entries = [(source, item) for source, item in entries if phase(source) == args.phase]
    client = TestSession(args.port)
    client.login()
    # A matching JDBC session row proves the HTTP server is using the selected disposable database.
    session = UUID(base64.b64decode(client.session_cookie(), validate=True).decode())
    check = subprocess.run(
        ['psql', '-XqAt', '-v', 'ON_ERROR_STOP=1', '--dbname', args.database],
        input=f"SELECT EXISTS (SELECT 1 FROM spring_session WHERE session_id = '{session}' "
              "AND principal_name IS NOT NULL) AND "
              + ({'qa': "(SELECT count(*) FROM knowledge_document) = 41;",
                  'kb003': "(SELECT count(*) FROM knowledge_document) = 43;"}.get(
                  args.phase, "NOT EXISTS (SELECT 1 FROM knowledge_document);")),
        text=True, capture_output=True, check=True,
    )
    if check.stdout.strip() != 't':
        parser.error('HTTP session does not match the selected empty database')
    _, raw = client.expect(API, 200)
    if args.phase not in ('qa', 'kb003'):
        assert json.loads(raw)['items'] == []
    total_chunks = 0
    first = True
    index_jobs = []

    for source, item in entries:
        path = (MANIFEST.parent / item['path']).resolve()
        assert path.is_relative_to(MANIFEST.parent.resolve())
        content = path.read_bytes()
        text = content.decode('utf-8')
        assert sha256(content).hexdigest() == item['sha256']
        title = item['title']
        if len(source['import_files']) > 1:
            title += f" [Part {item['sequence']}/{len(source['import_files'])}]"
        body, headers = multipart({'title': title, 'source': item['source'], 'license': item['license'],
                                   'visibility': item['visibility']}, path.name, content)
        _, raw = client.expect(API, 201, method='POST', data=body, headers=headers)
        uploaded = json.loads(raw)
        document = API + '/' + uploaded['documentId']
        version = document + '/versions/' + uploaded['version']['id']
        _, raw = client.expect(document, 200)
        info = json.loads(raw)
        assert (info['status'], info['source'], info['license'], info['visibility']) == (
            'CHUNKED', item['source'], item['license'], item['visibility'])
        _, raw = client.expect(version, 200)
        detail = json.loads(raw)
        assert detail['content'] == text and detail['contentHash'] == item['sha256']
        assert detail['version']['characterCount'] == len(text)
        chunks = []
        page = 0
        while True:
            _, raw = client.expect(f'{version}/chunks?page={page}&size=100', 200)
            result = json.loads(raw)
            chunks.extend(result['items'])
            if not result['hasNext']:
                break
            page += 1
        assert 0 < len(chunks) == uploaded['version']['chunkCount'] <= manifest['limits']['max_chunks']
        assert any(chunk['headingPath'] for chunk in chunks), item['path']
        if item['chunk_count'] is not None:
            assert item['chunk_count'] == len(chunks), item['path']
        for index, chunk in enumerate(chunks):
            start, end = chunk['sourceStart'], chunk['sourceEnd']
            assert chunk['chunkIndex'] == index and 0 <= start < end <= len(text)
            assert text[start:end] == chunk['content'] and end-start == chunk['characterCount']
            assert 0 < chunk['characterCount'] <= manifest['limits']['chunk_size']
        if first:
            duplicate, headers = multipart({}, path.name, content)
            _, raw = client.expect(document + '/versions', 200, method='POST', data=duplicate, headers=headers)
            replay = json.loads(raw)
            assert replay['duplicate'] and replay['version']['id'] == uploaded['version']['id']
            first = False
        if args.index:
            headers, _ = client.expect(version + '/reindex', 202, method='POST')
            index_jobs.append(headers['Location'])
        total_chunks += len(chunks)
        item['chunk_count'] = len(chunks)
        item['chunk_count_method'] = 'java_http_import'
        print(f"PASS {source['source_id']} {item['path']} ({len(chunks)} chunks)", flush=True)
    if args.index:
        deadline = monotonic() + 90
        while index_jobs and monotonic() < deadline:
            pending = []
            for url in index_jobs:
                _, raw = client.expect(url, 200)
                job = json.loads(raw)
                assert job['status'] != 'FAILED', job
                if job['status'] == 'READY':
                    assert job['processed'] == job['chunkCount'], job
                else:
                    pending.append(url)
            index_jobs = pending
            if index_jobs:
                sleep(1)
        assert not index_jobs, 'Corpus indexes did not publish before the deadline'
        print(f'PASS: {len(entries)} published corpus indexes.')
    if args.record_counts:
        MANIFEST.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(f'PASS: {len(entries)} HTTP imports, {total_chunks} Java chunks, full offsets, metadata, SHA-256 and replay.')


if __name__ == '__main__':
    main()
