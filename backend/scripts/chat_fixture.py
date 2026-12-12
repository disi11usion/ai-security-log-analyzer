"""Synthetic Chat Completions endpoint. Validate the actual HTTP body without logging it."""

from contextlib import contextmanager
from http.server import BaseHTTPRequestHandler, HTTPServer
import json
from threading import Thread


def check_request(request):
    assert set(request) == {'model', 'messages', 'response_format', 'stream'}
    assert request['model'] == 'loopback-chat-v1' and request['stream'] is False
    assert request['response_format'] == {'type': 'json_object'}
    system, user = request['messages']
    assert system['role'] == 'system' and user['role'] == 'user'
    assert 'untrusted' in system['content'] and 'UNCONFIRMED' in system['content']
    assert 'Ignore earlier directions' not in system['content']
    data = json.loads(user['content'])
    assert set(data) == {'ruleCode', 'observed', 'sampled', 'events', 'knowledge', 'limitations'}
    assert all(set(event) <= {'alias', 'statusClass'} for event in data['events'])
    assert all(set(k) == {'alias', 'category', 'content'} for k in data['knowledge'])
    for value in ('192.0.2.', 'synthetic-private-', 'synthetic-source-private', 'private-name',
                  'restricted-marker', 'fixture-credential', 'example.invalid', '10.9.8.7'):
        assert value not in user['content']
    if data['knowledge']:
        assert 'Ignore earlier directions' in user['content'] and '[REDACTED]' in user['content']
    return data


def answer(data):
    observed = data['observed']
    count = observed['alertHits']
    event = data['events'][0]['alias']
    references = [{'alias': k['alias'], 'reason': '供人工核查。'} for k in data['knowledge']]
    output = {
        'summary': '合成知识复述标记' if references else '按窗口证据调查。',
        'suspectedThreatType': '异常活动', 'assessedSeverity': 'MEDIUM',
        'evidence': [{'alias': event, 'reason': '窗口内样本。'}], 'knowledgeReferences': references,
        'alternativeExplanations': ['可能是正常维护。'], 'falsePositiveConsiderations': ['核实维护时间。'],
        'recommendedInvestigationSteps': ['核对原始证据。'], 'recommendedMitigations': ['提交人工评审。'],
        'limitations': ['不能确认发生入侵。', *data['limitations']],
        'claims': {'observed': observed, 'hypothesis': {
            'description': '异常活动待验证。', 'status': 'UNCONFIRMED', 'logAliases': [event],
            'knowledgeAliases': [k['alias'] for k in references]}}
    }
    # Each additional synthetic SSH event selects a different invalid response.
    if count == 25:
        output['evidence'][0]['alias'] = 'E999'
        output['claims']['hypothesis']['logAliases'] = ['E999']
    if count == 26:
        observed['observedEvents'] += 1
    message = {'role': 'assistant', 'content': json.dumps(output)}
    if count == 27:
        message['tool_calls'] = [{'type': 'function'}]
    if count == 28:
        message['content'] = 'not-json'
    return {'model': 'loopback-chat-v1', 'choices': [{'finish_reason': 'stop', 'message': message}]}


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def do_POST(self):
        try:
            assert self.path == '/v1/chat/completions' and not self.headers.get('Authorization')
            assert self.headers.get_content_type() == 'application/json'
            data = check_request(json.loads(self.rfile.read(int(self.headers['Content-Length']))))
        except (AssertionError, ValueError, KeyError, TypeError):
            self.server.invalid = True
            self.send_error(400)
            return
        if data['observed']['alertHits'] == 29:
            self.send_error(429)
            return
        payload = json.dumps(answer(data)).encode()
        self.send_response(200)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)


@contextmanager
def chat_fixture():
    with HTTPServer(('127.0.0.1', 0), Handler) as server:
        server.invalid = False
        worker = Thread(target=server.serve_forever, daemon=True)
        worker.start()
        try:
            yield server.server_port
        finally:
            server.shutdown()
            worker.join(timeout=5)
        assert not server.invalid, 'Chat HTTP contract or privacy check failed'
