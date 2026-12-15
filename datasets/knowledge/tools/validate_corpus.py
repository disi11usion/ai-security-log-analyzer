"""Offline checks for corpus metadata, source identity, licenses, and evaluation references."""

from collections import Counter
from hashlib import sha256
import json
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
EVAL = ROOT.parent / 'evaluation' / 'knowledge-retrieval' / 'queries.json'
NON_CONTENT = {'README.md', 'REFERENCES.md', 'QUALITY_REVIEW.md', 'THIRD_PARTY_LICENSES.md'}
IMPORT_TYPES = {'academic_article', 'technical_guideline', 'project_playbook'}
REQUIRED = set('source_id title authors year publication publication_type peer_reviewed doi source_url '
               'full_text_url language license license_url license_verified_at redistribution_allowed retrieved_at '
               'publication_version retraction_status topics quality_score quality_assessment relevance '
               'research_limitations content_sha256 original_file_sha256 extraction_method conversion_notes import_files'.split())
SOURCE_TAG = r'\[((?:STD|PAPER|PROJECT)-[A-Z0-9-]+)'
SHA = re.compile(r'[a-f0-9]{64}')
# MITRE-ATTACK-TERMS: royalty-free copy/distribution grant that requires MITRE's copyright
# designation and license in every copy (standards/mitre-attack/LICENSE.txt).
REDISTRIBUTABLE_LICENSES = {'CC-BY-4.0', 'CC-BY-SA-4.0', 'CC0-1.0', 'MITRE-ATTACK-TERMS'}
ATTACK_NOTICE = 'This work is reproduced and distributed with the permission of The MITRE Corporation.'


def require(condition, message):
    if not condition:
        raise ValueError(message)


def read_json(path):
    return json.loads(path.read_text(encoding='utf-8'))


def validate():
    manifest = read_json(ROOT / 'manifest.json')
    require(manifest['schema_version'] == 1, 'Unsupported manifest schema')
    limits = manifest['limits']
    entries = manifest['sources']
    sources = {entry['source_id']: entry for entry in entries}
    require(len(sources) == len(entries), 'Duplicate source_id')
    paths = set()
    dois = set()
    digests = set()
    totals = Counter()
    for source_id, entry in sources.items():
        require(REQUIRED <= entry.keys(), f'{source_id}: missing metadata {REQUIRED - entry.keys()}')
        require(re.fullmatch(r'[A-Z][A-Z0-9-]+', source_id), f'{source_id}: invalid source_id')
        require(entry['language'] == 'en', f'{source_id}: expected English')
        require(bool(entry['title'] and entry['publication_type'] and entry['source_url']), f'{source_id}: missing identity')
        if doi := entry['doi']:
            normalized = doi.casefold()
            require(normalized not in dois, f'{source_id}: duplicate DOI {doi}')
            require(re.fullmatch(r'10\.\d{4,}/\S+', normalized), f'{source_id}: invalid DOI')
            dois.add(normalized)
        files = entry['import_files']
        if not files:
            require(entry['content_sha256'] is None, f'{source_id}: non-imported source has a content hash')
            continue
        require(entry['publication_type'] in IMPORT_TYPES and entry['redistribution_allowed'] is True,
                f'{source_id}: license or import eligibility missing')
        require(entry['license'] in REDISTRIBUTABLE_LICENSES and
                all(entry[field] for field in ('license_url','license_verified_at','publication_version')),
                f'{source_id}: incomplete licensing record')
        if entry['publication_type'] == 'academic_article':
            require(read_json(ROOT / 'papers' / source_id / 'metadata.json') == entry,
                    f'{source_id}: metadata sidecar differs from manifest')
            require((ROOT / 'papers' / source_id / 'LICENSE.txt').stat().st_size > 0,
                    f'{source_id}: missing article license notice')
            score = entry['quality_assessment']
            require(entry['peer_reviewed'] is True and bool(entry['authors'] and entry['doi'] and score),
                    f'{source_id}: insufficient paper provenance')
            require(entry['quality_score'] == sum(value['points'] or 0 for value in score.values()),
                    f'{source_id}: invalid quality score')
            require(all(value['basis'] and (value['points'] is None or 0 <= value['points'] <= value['max'])
                        for value in score.values()), f'{source_id}: invalid quality components')
        if entry['publication_type'] != 'project_playbook':
            require(all(entry[field] for field in ('full_text_url','license_evidence_url','retrieved_at','extraction_method',
                                                    'conversion_notes')) and SHA.fullmatch(entry['original_file_sha256'] or ''),
                    f'{source_id}: incomplete full-text provenance')
        totals[entry['publication_type']] += 1
        joined = sha256()
        for sequence, item in enumerate(files, 1):
            name = item['path']
            path = (ROOT / name).resolve()
            require(not Path(name).is_absolute() and path.is_relative_to(ROOT) and path.suffix == '.md'
                    and path.name not in NON_CONTENT and path.relative_to(ROOT).as_posix() == name,
                    f'{source_id}: unsafe or non-canonical path {name}')
            require(name not in paths and path.is_file(), f'{source_id}: missing or duplicate {name}')
            require(item['sequence'] == sequence and item['sections'] and item['visibility'] in ('SHARED','RESTRICTED')
                    and item['license'] == entry['license'] and item['title'] == entry['title'] and item['source'],
                    f'{name}: incomplete import record')
            data = path.read_bytes()
            content = data.decode('utf-8', errors='strict')
            require(content.strip() and '\x00' not in content and '\ufffd' not in content and '\r' not in content
                    and not content.startswith('\ufeff') and not re.search('[ÃÂ][\u0080-\u00bf]|ï»¿', content),
                    f'{name}: replacement, mojibake, or noncanonical text')
            require(not re.search(r'<(?:script|iframe|object|embed|img)\b|!\[[^\]]*\]\((?:[^)]*)\)', content, re.I),
                    f'{name}: active embed or unexpected image markup')
            if entry['license'] == 'MITRE-ATTACK-TERMS':
                require(ATTACK_NOTICE in content and (path.parent / 'LICENSE.txt').is_file(),
                        f'{name}: MITRE copyright designation or license copy missing')
            require(0 < len(data) <= limits['max_bytes'] and 0 < len(content) <= limits['max_unicode_code_points'],
                    f'{name}: document exceeds parser limits')
            fingerprint = sha256(data).hexdigest()
            require(len(data) == item['byte_count'] and len(content) == item['unicode_code_points']
                    and fingerprint == item['sha256'] and fingerprint not in digests,
                    f'{name}: length/hash mismatch or duplicated file')
            body = re.sub(r'(?:^# [^\n]+\n\n)?(?:> Project provenance[^\n]*\n\n)(?:> Part [^\n]*\n\n)?', '', content, count=1)
            body_fingerprint = sha256(body.strip().encode()).hexdigest()
            require(body_fingerprint not in digests, f'{name}: duplicated body after provenance removal')
            paths.add(name)
            digests.update({fingerprint, body_fingerprint})
            joined.update(data)
            totals.update(files=1, bytes=len(data), code_points=len(content))
            count = item['chunk_count']
            if count is None:
                require(item['chunk_count_method'] is None, f'{name}: absent count has a method')
                totals['uncounted'] += 1
            else:
                require(type(count) is int and 0 < count <= limits['max_chunks'] and
                        item['chunk_count_method'] in ('java_http_import', 'estimate'), f'{name}: invalid chunk count')
                totals[item['chunk_count_method']] += count
            if entry['publication_type'] == 'project_playbook':
                refs = set(re.findall(SOURCE_TAG, content.split('\n## References\n', 1)[0]))
                require(refs == set(entry['references']) <= sources.keys()
                        and entry['project_commit'] == manifest['project_commit'], f'{name}: broken playbook references')
        require(entry['content_sha256'] == joined.hexdigest(), f'{source_id}: aggregate content hash mismatch')
    actual = {path.relative_to(ROOT).as_posix() for path in ROOT.rglob('*.md') if path.name not in NON_CONTENT}
    require(actual == paths, f'Unlisted or missing content files: {sorted(actual ^ paths)}')
    citations = read_json(ROOT / 'citation-map.json')['citations']
    for citation in citations:
        origin = sources.get(citation['playbook_id'], {})
        require(citation['source_id'] in origin.get('references', []) and all(
                citation.get(key) for key in ('section','claim_locator','source_locator','review_status')),
                f'Invalid citation: {citation}')
    mapped = {(row['playbook_id'], row['source_id']) for row in citations}
    require(mapped == {(key, ref) for key, item in sources.items() for ref in item.get('references', [])},
            'Some playbook references are absent from the citation map')
    queries = read_json(EVAL)['queries']
    require(len(queries) == len({item['query_id'] for item in queries}), 'Duplicate evaluation query IDs')
    languages = set()
    for item in queries:
        ids = set(item['expected_source_ids'])
        require(ids and ids == item['expected_sections'].keys()
                and all(sources.get(key, {}).get('import_files') for key in ids)
                and all(item['expected_sections'].values()) and item['expected_key_facts']
                and item['query'].strip() and re.search(r'[\u3400-\u9fff]', item['query_zh']),
                f"{item['query_id']}: malformed or non-importable gold sources")
        languages.update(('en', 'zh'))
    print(f"PASS: {totals['academic_article']} papers, {totals['technical_guideline']} guides, "
          f"{totals['project_playbook']} playbooks, {totals['files']} import files, "
          f"{totals['bytes']} UTF-8 bytes, {totals['code_points']} code points, "
          f"{totals['java_http_import']} measured chunks, {totals['estimate']} estimated chunks, "
          f"{totals['uncounted']} uncounted files, {len(citations)} citation links, "
          f"{len(queries)} scenarios × {len(languages)} languages.")
    return manifest


if __name__ == '__main__':
    try:
        validate()
    except (ValueError, KeyError, OSError, TypeError) as error:
        print(f'FAIL: {error}', file=sys.stderr)
        sys.exit(1)
