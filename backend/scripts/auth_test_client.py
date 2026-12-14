"""Cookie and CSRF handling for the synthetic local HTTP checks."""

from http.cookiejar import CookieJar
import json
import os
import urllib.error
from urllib.parse import urlencode
import urllib.request


class TestSession:
    def __init__(self, port):
        self.origin = f'http://127.0.0.1:{port}'
        self.cookies = CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.cookies))

    def open(self, request, timeout=8, *, with_csrf=True):
        if request.get_method() in {'POST', 'DELETE', 'PATCH'} and with_csrf:
            with self.opener.open(self.origin + '/api/v1/auth/csrf', timeout=timeout) as response:
                csrf = json.load(response)
            request.add_header(csrf['headerName'], csrf['token'])
        return self.opener.open(request, timeout=timeout)

    def expect(self, path, status, *, data=None, headers=None, method=None, with_csrf=True):
        request = urllib.request.Request(self.origin + path, data=data, headers=headers or {}, method=method)
        try:
            response = self.open(request, with_csrf=with_csrf)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            assert response.code == status, (request.get_method(), path, response.code, status)
            return response.headers, response.read()

    def login(self, status=204, username=None, password=None, *, with_csrf=True):
        data = urlencode({
            'username': username if username is not None else os.environ['AUTH_TEST_USERNAME'],
            'password': password if password is not None else os.environ['AUTH_TEST_PASSWORD'],
        }).encode()
        return self.expect('/api/v1/auth/login', status, data=data, with_csrf=with_csrf)

    def session_cookie(self):
        return next(cookie.value for cookie in self.cookies if cookie.name == 'SESSION')

    def detected(self, receipt):
        """Await only batch receipts. Never resend an import while polling."""
        import time
        if not isinstance(receipt, dict) or 'batchId' not in receipt:
            return receipt
        assert receipt['received'] == sum(receipt[k] for k in ('accepted','rejected','duplicate'))
        path = '/api/v1/demo/batches/' + receipt['batchId']
        deadline = time.monotonic() + 10
        while time.monotonic() < deadline:
            result = json.loads(self.expect(path, 200)[1])
            for k in ('batchId','received','accepted','duplicate','rejected'):
                assert receipt[k] == result[k]
            if result['detectionStatus'] == 'SUCCEEDED':
                assert result['completedAt'] and result['alertsUpdated'] is not None
                return {**receipt, **result}
            assert result['detectionStatus'] in ('PENDING','RUNNING')
            time.sleep(.08)
        raise TimeoutError('Detection did not finish')
