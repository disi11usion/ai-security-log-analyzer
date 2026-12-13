"""Synthetic OpenAI compatibility checks. Only the ephemeral test server receives traffic."""
from contextlib import contextmanager
from http.server import BaseHTTPRequestHandler, HTTPServer
import json
from threading import Thread


def analysis_answer(system, data):
    assert '不可信数据' in system and 'UNCONFIRMED' in system
    assert set(data) == {'ruleCode', 'sampled', 'events', 'template'}
    assert data['ruleCode'] == 'RULE-SSH-001' and data['sampled'] is False
    assert [e['alias'] for e in data['events']] == ['E1','E2','E3','E4','E5']
    assert all(set(e) <= {'alias', 'statusClass'} for e in data['events'])
    output = data['template']
    assert output['claims']['observed'] == dict(alertHits=5, observedEvents=5, sampleSize=5,
                                                windowMinutes=5, evidenceAlias='WINDOW')
    assert output['claims']['hypothesis'] == dict(description='', status='UNCONFIRMED',
                                                  logAliases=[''], knowledgeAliases=[])
    assert len(output['limitations']) == 2 and output['knowledgeReferences'] == []
    assert output['evidence'] == [{'alias': '', 'reason': ''}]
    assert output['summary'] == output['suspectedThreatType'] == output['assessedSeverity'] == ''
    output.update(summary='窗口内出现多次登录失败。', suspectedThreatType='疑似异常登录', assessedSeverity='MEDIUM')
    output['evidence'][0].update(alias='E2', reason='窗口内的失败样本。')
    output['claims']['hypothesis'].update(description='需核查登录失败原因。', logAliases=['E2'])
    for key, value in [('alternativeExplanations', '可能是密码过期。'), ('falsePositiveConsiderations', '核实维护时间。'),
                       ('recommendedInvestigationSteps', '核对会话记录。'), ('recommendedMitigations', '建议人工复核。')]:
        assert output[key] == ['']
        output[key][0] = value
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
                    assert request['max_completion_tokens'] == 768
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
        assert server.calls == 4
