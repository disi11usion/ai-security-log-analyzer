"""Offline retrieval evaluation through real loopback HTTP with an isolated test corpus."""

import argparse
from collections import defaultdict
import hashlib
import gzip
import json
import math
from pathlib import Path
from statistics import mean, median
from time import perf_counter

from auth_test_client import TestSession

BASE = Path(__file__).resolve().parents[2]
DATA = BASE / 'datasets/evaluation/knowledge-retrieval'
MODES = {
    'A': {},
    'B': {'mode': 'LEXICAL'},
    'C': {'mode': 'HYBRID'},
    'D': {'mode': 'HYBRID', 'enhanced': True},
    'E': {'mode': 'HYBRID', 'enhanced': True, 'sourceLimit': 1},
    'F': {'mode': 'HYBRID', 'enhanced': True, 'sourceLimit': 1, 'minimumTerms': 2},
    'F-K10': {'mode': 'HYBRID', 'enhanced': True, 'sourceLimit': 1, 'minimumTerms': 2, 'rrfK': 10},
    'F-C40': {'mode': 'HYBRID', 'enhanced': True, 'sourceLimit': 1, 'minimumTerms': 2, 'candidateLimit': 40},
    'F-T3': {'mode': 'HYBRID', 'enhanced': True, 'sourceLimit': 1, 'minimumTerms': 3},
    'B-PROJECTED': {'mode': 'LEXICAL', 'enhanced': True, 'sourceLimit': 1, 'minimumTerms': 2},
    'PLAYBOOK': {'mode': 'HYBRID', 'enhanced': True, 'sourceLimit': 1, 'minimumTerms': 2, 'category': 'PLAYBOOK'},
}
LAYERS = (None, 'ACADEMIC', 'STANDARD', 'PLAYBOOK')
CATEGORIES = {'academic_article': 'ACADEMIC', 'technical_guideline': 'STANDARD', 'project_playbook': 'PLAYBOOK'}


def load(path):
    return json.loads(path.read_text(encoding='utf-8'))


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def search(client, case, mode, category=None, top_k=5):
    filters = dict(MODES[mode])
    if category:
        filters['category'] = category
    data = json.dumps({'query': case['query'], 'topK': top_k, **filters}).encode()
    started = perf_counter()
    _, raw = client.expect('/api/v1/knowledge/search', 200, data=data, headers={'Content-Type': 'application/json'})
    ms = (perf_counter() - started) * 1000
    result = json.loads(raw)
    assert result['outcome'] in ('FOUND', 'NO_MATCHES', 'LOW_RELEVANCE', 'NO_ACTIVE_INDEX'), result['outcome']
    hits = [dict(source=hit['sourceId'], category=hit['category'], section=hit['headingPath'],
                 offsets=[hit['sourceStart'], hit['sourceEnd']], distance=hit['distance'],
                 chunk=hit['chunkId'], ranking=hit.get('ranking')) for hit in result['items']]
    space = result['space']
    return dict(id=case['id'], split=case['split'], group=case['group'], language=case['language'],
                strategy=mode, layer=category or 'COMBINED', k=top_k, expected=case['judgments'],
                space={k: space[k] for k in ('id','provider','model','modelRevision','dimensions','preprocessor')} if space else None,
                milliseconds=round(ms, 3), hits=hits, outcome=result['outcome'])


def evaluate(row, k):
    expected = row['expected']
    hits = row['hits'][:k]
    sources = list(dict.fromkeys(hit['source'] for hit in hits))
    matching = [i for i, hit in enumerate(hits, 1) if hit['source'] in expected]
    source_ranks = [i for i, source in enumerate(sources, 1) if source in expected]
    section = any(expected[hit['source']]['section'].lower() in map(str.lower, hit['section'])
                  for hit in hits if hit['source'] in expected and expected[hit['source']]['section'])
    section_labeled = any(value['section'] for value in expected.values())
    graded = [expected.get(hit['source'], {}).get('grade', 0)
              if hit['source'] not in [h['source'] for h in hits[:i]] else 0 for i,hit in enumerate(hits)]
    ideal = sorted((v['grade'] for v in expected.values()), reverse=True)[:k]

    def dcg(grades):
        return sum((2 ** value - 1) / math.log2(i + 2) for i, value in enumerate(grades))

    return {'hit': bool(matching) if expected else None,
            'precision': len(source_ranks) / k if expected else None,
            'chunkSourcePrecision': len(matching) / k if expected else None,
            'recall': len(source_ranks) / len(expected) if expected else None,
            'mrr': 1 / source_ranks[0] if source_ranks else (0 if expected else None),
            'chunkSourceMrr': 1 / matching[0] if matching else (0 if expected else None),
            'ndcg': dcg(graded) / dcg(ideal) if ideal else None,
            'sectionHit': section if section_labeled else None,
            'abstention': not hits if not expected else None,
            'diversity': len(sources),
            'dup': 1 - len(sources) / len(hits) if hits else 0}


def summarize(rows, k):
    values = defaultdict(list)
    for row in rows:
        for key, value in evaluate(row, k).items():
            if value is not None:
                values[key].append(value)
    elapsed = sorted(row['milliseconds'] for row in rows)
    return {**{key: round(mean(value), 4) for key, value in values.items()}, 'n': len(rows),
            'positive': sum(bool(row['expected']) for row in rows), 'p50': median(elapsed),
            'p95': elapsed[math.ceil(.95 * len(elapsed)) - 1]}



def compare_alert_queries(client):
    cases = [
        ('RULE-SSH-001', 'PLAYBOOK-SSH-001',
         'SSH repeated authentication failure brute force login investigation false positive',
         'SSH authentication failure authorized maintenance expired credential investigation false positive'),
        ('RULE-HTTP-001', 'PLAYBOOK-HTTP-001',
         'HTTP high request rate request flood traffic baseline rate limiting investigation false positive',
         'HTTP traffic spike capacity business activity caching rate investigation false positive'),
        ('RULE-HTTP-002', 'PLAYBOOK-HTTP-002',
         'HTTP repeated 4xx client error status response investigation false positive',
         'HTTP client error routing deployment configuration investigation false positive')
    ]
    comparisons = []
    for rule, source, threat, investigation in cases:
        base = dict(id=rule, split='diagnostic', group=rule, language='en', judgments={})
        ranks = [search(client, {**base, 'query':query}, 'F-C40')['hits'] for query in (threat, investigation)]
        combined = {}
        for route in ranks:
            for index, hit in enumerate(route,1):
                key = hit['source']
                combined[key] = combined.get(key,0) + 1 / (60 + index)
        fused = sorted(combined, key=lambda key:(-combined[key],key))[:5]
        first = [hit['source'] for hit in ranks[0]]
        comparisons.append({'rule':rule,'expectedPlaybook':source,'singleSources':first,'multiSources':fused,
                            'singleHit':source in first,'multiHit':source in fused})
    return comparisons


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--port', type=int, required=True)
    parser.add_argument('--output', type=Path, required=True)
    parser.add_argument('--corpus', choices=('original', 'expanded'), required=True)
    parser.add_argument('--supplement', action='store_true')
    parser.add_argument('--diagnostics-only', action='store_true')
    parser.add_argument('--selected', choices=MODES, help='Frozen strategy from the original development run')
    args = parser.parse_args()
    if args.corpus == 'expanded' and not args.selected:
        parser.error('Expanded evaluation requires a frozen development choice')
    manifest = BASE / 'datasets/knowledge/manifest.json'
    cats = {x['source_id']: CATEGORIES[x['publication_type']] for x in load(manifest)['sources'] if x['import_files']}
    historical = []
    for item in load(DATA / 'queries.json')['queries']:
        for language, name in [('en','query'),('zh','query_zh')]:
            historical.append(dict(id=item['query_id'], split='historical', group=item['topic'],
                language=language, query=item[name],
                judgments={sid: {'grade': 2, 'section': item['expected_sections'].get(sid)}
                           for sid in item['expected_source_ids']}))
    cases = load(DATA / 'qa-001.json')['cases']
    client = TestSession(args.port)
    client.login()
    if args.diagnostics_only:
        args.output.write_text(json.dumps(compare_alert_queries(client),ensure_ascii=False,indent=2) + '\n',encoding='utf-8')
        return
    dev_scores = {}
    traces = []

    def run(samples, modes, layers=(None,), top_k=5):
        batch = []
        for mode in modes:
            for layer in layers:
                for case in samples:
                    effective = MODES[mode].get('category') or layer
                    case = {**case, 'judgments': {key: value for key,value in case['judgments'].items()
                             if not effective or cats.get(key) == effective}}
                    batch.append(search(client, case, mode, layer, top_k))
        traces.extend(batch)
        return batch

    selected = args.selected
    if not selected and not args.supplement:
        dev = run([item for item in cases if item['split'] == 'dev'], MODES)
        for name in MODES:
            dev_scores[name] = summarize([row for row in dev if row['strategy'] == name], 5)
        eligible = [name for name in ('B','C','D','E','F','F-K10','F-C40','F-T3','B-PROJECTED')]
        selected = max(eligible, key=lambda name: (.7 * dev_scores[name].get('hit',0) + .3 * dev_scores[name].get('abstention',0),
                                                    dev_scores[name].get('mrr',0)))
        print('Frozen development selection:', selected, dev_scores[selected], flush=True)
        # The selection above cannot depend on the following held-out requests.
    if args.supplement:
        selected = selected or 'F-C40'
        run(load(DATA / 'qa-001-supplement.json')['cases'], ('A', selected), top_k=10)
    else:
        held = [item for item in cases if item['split'] == 'heldout']
        compared = ('A','B','C','D','E','F') if args.corpus == 'original' else (selected,)
        run(historical, tuple(dict.fromkeys((*compared, selected))), LAYERS)
        run(held, tuple(dict.fromkeys((*compared, selected))), top_k=5)
        run(historical + held, tuple(dict.fromkeys(('A', selected))) if args.corpus == 'original' else (selected,), top_k=10)
    grouped = defaultdict(list)
    for row in traces:
        grouped[(row['split'],row['strategy'], row['layer'], row['language'], row['k'])].append(row)
    metrics = [{'split':key[0],'mode':key[1],'layer':key[2],'language':key[3],'requestedK':key[4],
                'metrics':{str(k): summarize(rows,k) for k in (1,3,5,10) if k <= key[4]}}
               for key,rows in grouped.items()]
    meta = {'corpus':args.corpus, 'manifestSha256':digest(manifest), 'heldoutSha256':digest(DATA / 'qa-001.json'),
            'historicalSha256':digest(DATA / 'queries.json'),
            'supplementSha256':digest(DATA / 'qa-001-supplement.json') if args.supplement else None, 'selection':selected, 'devScores':dev_scores,
            'strategyOptions':MODES, 'metrics':metrics}
    output = gzip.open(args.output, 'wt', encoding='utf-8') if args.output.suffix == '.gz' else args.output.open('w', encoding='utf-8')
    with output as out:
        out.write(json.dumps(meta,ensure_ascii=False,indent=2)[:-2] + ',\n  "traces": [\n')
        out.write(',\n'.join(json.dumps(row,ensure_ascii=False,separators=(',',':')) for row in traces))
        out.write('\n  ]\n}\n')
    print(f'{len(traces)} requests recorded in {args.output}', flush=True)


if __name__ == '__main__':
    main()
