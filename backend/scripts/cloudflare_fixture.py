"""Synthetic OpenAI compatibility checks. Only the ephemeral test server receives traffic."""
from contextlib import contextmanager
from http.server import BaseHTTPRequestHandler, HTTPServer
import json
from threading import Thread


def analysis_answer(system, data):
    assert '不可信' in system and 'evidenceAlias' in system and 'template' not in system
    assert set(data) == {'ruleCode', 'observedEvents', 'windowMinutes', 'events'}
    assert data['ruleCode'] == 'RULE-SSH-001'
    samples = len(data['events'])
    assert (data['windowMinutes'], data['observedEvents'], samples) in {
        (5,5,5), (5,20,20), (1,20,20), (5,20,5), (10,6,6), (5,12,12)}
    assert data['events'] == [f'E{i}' for i in range(1, samples + 1)]
    output = dict(summary='多个样本显示登录失败。', suspectedThreatType='可疑登录', assessedSeverity='LOW',
                  evidenceAlias=data['events'][-1], evidenceReason='该事件记录了一次失败。', alternativeExplanation='可能是密码过期。',
                  falsePositiveConsideration='排查维护窗口。', investigationStep='复核会话。', mitigation='建议人工复核权限。',
                  hypothesis='登录失败原因待核实。')
    return {'choices': [{'finish_reason': 'stop', 'message': {'role': 'assistant', 'content': json.dumps(output)}}]}


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def do_POST(self):
        try:
            assert not self.headers.get('Authorization')
            request = json.loads(self.rfile.read(int(self.headers['Content-Length'])))
            if self.path == '/embeddings':
                assert set(request) == {'model', 'encoding_format', 'input'}
                assert request['model'] == '@cf/baai/bge-m3' and request['encoding_format'] == 'float'
                texts = request['input']
                assert texts in (['Synthetic SSH login failure.', 'Synthetic HTTP status 404.'], ['SSH login failure'])
                rows = [{'index': i, 'embedding': [int(j == i) for j in range(1024)]} for i in range(len(texts))]
                result = {'model': request['model'], 'data': rows[::-1], 'usage': {'prompt_tokens': 14, 'total_tokens': 14}}
            else:
                assert self.path == '/chat/completions'
                assert set(request) == {'model', 'stream', 'messages', 'response_format', 'max_completion_tokens',
                                        'chat_template_kwargs'}
                assert request['chat_template_kwargs'] == {'enable_thinking': False}
                assert request['model'] == '@cf/zai-org/glm-4.7-flash' and request['stream'] is False
                assert request['response_format'] == {'type': 'json_object'}
                system, user = request['messages']
                assert system['role'] == 'system' and user['role'] == 'user'
                data = json.loads(user['content'])
                if data == {'test': 1}:
                    assert request['max_completion_tokens'] == 128
                    result = {'choices': [{'finish_reason': 'stop', 'message': {'role': 'assistant', 'content': '{"ok":true}'}}]}
                else:
                    assert request['max_completion_tokens'] == 640
                    result = analysis_answer(system['content'], data)
                result['model'] = request['model']
                result['choices'][0]['message']['reasoning_content'] = 'never-accept-this-as-content'
                result['usage'] = {'prompt_tokens': 100, 'completion_tokens': 64,
                                   'completion_tokens_details': {'reasoning_tokens': 3}}
            payload = json.dumps(result).encode()
            self.server.calls += 1
        except (AssertionError, ValueError, KeyError, TypeError):
            self.send_error(400)
            return
        self.send_response(200)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)


@contextmanager
def cloudflare_fixture():
    with HTTPServer(('127.0.0.1', 0), Handler) as server:
        server.calls = 0
        worker = Thread(target=server.serve_forever, daemon=True)
        worker.start()
        try:
            yield server.server_port
        finally:
            server.shutdown()
            worker.join(timeout=5)
        assert server.calls == 9
