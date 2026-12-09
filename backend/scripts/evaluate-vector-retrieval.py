"""Measure source-ranked retrieval using the existing bilingual gold set."""

import argparse
import hashlib
import subprocess
from collections import defaultdict
import json
import math
from pathlib import Path
from statistics import mean
from time import perf_counter

from auth_test_client import TestSession

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--port', type=int, required=True)
parser.add_argument('--output', type=Path, help='Write per-query evidence and run metadata as JSON')
args = parser.parse_args()

root = Path(__file__).resolve().parents[2]
manifest = json.loads((root / 'datasets/knowledge/manifest.json').read_text(encoding='utf-8'))
gold = json.loads((root / 'datasets/evaluation/knowledge-retrieval/queries.json').read_text(encoding='utf-8'))
categories = {'academic_article': 'ACADEMIC', 'technical_guideline': 'STANDARD', 'project_playbook': 'PLAYBOOK'}
source_category = {s['source_id']: categories[s['publication_type']] for s in manifest['sources'] if s['import_files']}
client = TestSession(args.port)
client.login()
json_headers = {'Content-Type': 'application/json'}
counts = defaultdict(list)
spaces = set()
traces = []
for category in (None, *categories.values()):
    for language, field in (('en', 'query'), ('zh', 'query_zh')):
        for case in gold['queries']:
            relevant = {source_id for source_id in case['expected_source_ids']
                        if category is None or source_category.get(source_id) == category}
            payload = json.dumps({'query': case[field], 'category': category, 'topK': 5}).encode()
            start = perf_counter()
            _, raw = client.expect('/api/v1/knowledge/search', 200, data=payload, headers=json_headers)
            elapsed = (perf_counter() - start) * 1000
            data = json.loads(raw)
            assert data['outcome'] in ('FOUND', 'NO_MATCHES'), data['outcome']
            spaces.add((data['space']['provider'], data['space']['model'], data['space']['dimensions']))
            ranked = list(dict.fromkeys(hit['sourceId'] for hit in data['items']))
            count = len(data['items'])
            duplicates = (count - len(ranked)) / count if count else 0
            rank = next((pos for pos, key in enumerate(ranked, 1) if key in relevant), None)
            scores = (float(rank is not None), len(relevant.intersection(ranked)) / len(relevant),
                      1 / rank if rank else 0) if relevant else None
            if args.output:
                hits = [{key: hit[key] for key in ('sourceId', 'category', 'headingPath', 'sourceStart',
                                                   'sourceEnd', 'distance', 'versionId', 'chunkId')}
                        for hit in data['items']]
                traces.append({'scenario': case.get('id') or case.get('query_id'), 'query': case[field],
                               'language': language, 'layer': category or 'COMBINED', 'expected': sorted(relevant),
                               'hits': hits, 'outcome': data['outcome'], 'milliseconds': round(elapsed, 3)})
            counts[(category or 'COMBINED', language)].append((scores, elapsed, duplicates, not data['items']))

assert len(spaces) == 1, 'Model space changed during evaluation'
space = spaces.pop()
print('Space:', space, '| K=5 | latency includes loopback HTTP and CSRF fetch')
print('Layer | Language | Positive/Total | Hit@5 | Recall@5 | MRR@5 | p95 ms | Duplicate ratio | No-label empty/total')
for (category, language), rows in counts.items():
    positives = [scores for scores, *_ in rows if scores is not None]
    latency = sorted(row[1] for row in rows)
    p95 = latency[math.ceil(.95 * len(latency)) - 1]
    scores = ' | '.join(f'{mean(values):.3f}' for values in zip(*positives)) if positives else '– | – | –'
    no_label_empty = sum(row[0] is None and row[3] for row in rows)
    print(f'{category} | {language} | {len(positives)}/{len(rows)} | {scores} | {p95:.1f} | '
          f'{mean(row[2] for row in rows):.3f} | {no_label_empty}/{len(rows) - len(positives)}')

if args.output:
    metadata = {
        'gitCommit': subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=root, text=True).strip(),
        'manifestSha256': hashlib.sha256((root / 'datasets/knowledge/manifest.json').read_bytes()).hexdigest(),
        'queriesSha256': hashlib.sha256((root / 'datasets/evaluation/knowledge-retrieval/queries.json').read_bytes()).hexdigest(),
        'topK': 5, 'space': space, 'transport': 'loopback HTTP including CSRF', 'traces': traces,
    }
    args.output.write_text(json.dumps(metadata, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
