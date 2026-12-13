"""Loopback-only synthetic Workers AI contract for AI-002A. No API credentials."""

from contextlib import contextmanager
from http.server import BaseHTTPRequestHandler, HTTPServer
import json
from threading import Thread
from time import sleep


class FixtureHandler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def do_POST(self):
        if self.path.endswith('?redirected'):
            self.server.followed_redirect = True
        if (self.path != '/ai/v1/embeddings' or self.headers.get('Authorization') or
                self.headers.get_content_type() != 'application/json'):
            self.send_error(400)
            return
        body = json.loads(self.rfile.read(int(self.headers['Content-Length'])))
        if (set(body) != {'model', 'input', 'encoding_format'} or body['model'] != '@cf/baai/bge-m3'
                or body['encoding_format'] != 'float' or not isinstance(body['input'], list)):
            self.send_error(400)
            return
        rows = []
        for index, text in enumerate(body['input']):
            if 'fixture-timeout' in text:
                sleep(3.3)
                return
            if 'fixture-safe-retry' in text:
                self.send_response(429)
                self.send_header('Retry-After', '0')
                self.send_header('X-Fixture-Not-Processed', 'true')
                self.end_headers()
                return
            if 'fixture-unavailable' in text:
                self.send_error(429)
                return
            if 'fixture-redirect' in text:
                self.send_response(307)
                self.send_header('Location', '/ai/v1/embeddings?redirected')
                self.end_headers()
                return
            vector = [0] * (256 if 'fixture-wrong-dimension' in text else 1024)
            vector[int('timeline' in text)] = 1
            rows.append({'index': index, 'embedding': vector})
        payload = json.dumps({'model': body['model'], 'data': rows[::-1]}).encode()
        self.send_response(200)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Content-Length', str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)


@contextmanager
def bge_fixture():
    with HTTPServer(('127.0.0.1', 0), FixtureHandler) as server:
        server.followed_redirect = False
        worker = Thread(target=server.serve_forever, daemon=True)
        worker.start()
        try:
            yield server.server_port
        finally:
            server.shutdown()
            worker.join(timeout=5)
        assert not server.followed_redirect, "Embedding client followed a redirect"
