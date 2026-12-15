"""Rebuild the sanitized public log samples and the synthetic gap-filling sample.

Usage (from the repository root, after downloading the pinned upstream files):

    python3 -I datasets/logs/tools/build_samples.py \
        --openssh /path/to/OpenSSH_2k.log --nginx /path/to/nginx_logs

The script refuses input whose SHA-256 differs from the pinned upstream bytes, so the
output is reproducible. It only uses the standard library and never touches the network.
"""

import argparse
import hashlib
import ipaddress
import json
import random
import re
from datetime import datetime, timedelta, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

OPENSSH_SHA256 = '1e4912727fa88245113d41b16a0cd25ceadba7f931e1c406542885b91254264f'
NGINX_SHA256 = '526832433ab552466dc8623390fd92dc052b4f301b2eec94836a5c42a46937df'
# 0-based, end-exclusive slice of the 51,462-line Elastic file.
NGINX_SLICE = (36000, 37200)

IPV4 = re.compile(r'(?<![0-9.])(?:[0-9]{1,3}\.){3}[0-9]{1,3}(?![0-9.])')
# Reverse-DNS names in the OpenSSH sample embed the client address, so replace them as a whole.
SSH_HOST_CONTEXTS = [
    re.compile(r'(getaddrinfo for )(\S+)( \[)'),
    re.compile(r'(rhost=)(?!(?:[0-9]{1,3}\.){3}[0-9]{1,3}(?:\s|$))(\S+)'),
]
LAB_ACCOUNT = re.compile(r'\bfztu\b')


class Pseudonymizer:
    """Maps each distinct public address to a stable RFC 5737 documentation address."""

    def __init__(self):
        self.pool = [f'{net}.{host}' for net in ('203.0.113', '198.51.100', '192.0.2') for host in range(1, 255)]
        self.addresses = {}
        self.hosts = {}

    def address(self, match):
        original = match.group(0)
        try:
            ipaddress.IPv4Address(original)
        except ValueError:
            return original  # e.g. version strings; leave non-addresses untouched
        if original not in self.addresses:
            if len(self.addresses) == len(self.pool):
                raise SystemExit('documentation address pool exhausted')
            self.addresses[original] = self.pool[len(self.addresses)]
        return self.addresses[original]

    def host(self, name):
        if name not in self.hosts:
            self.hosts[name] = f'host-{len(self.hosts) + 1}.example.invalid'
        return self.hosts[name]


def verified_lines(path, expected):
    data = Path(path).read_bytes()
    actual = hashlib.sha256(data).hexdigest()
    if actual != expected:
        raise SystemExit(f'{path}: SHA-256 {actual} does not match pinned {expected}')
    return data.decode('utf-8').splitlines()


def sanitize_openssh(lines):
    names = Pseudonymizer()
    out = []
    for line in lines:
        for pattern in SSH_HOST_CONTEXTS:
            line = pattern.sub(lambda m: m.group(1) + names.host(m.group(2)) + (m.group(3) if m.lastindex == 3 else ''),
                               line)
        line = IPV4.sub(names.address, line)
        out.append(LAB_ACCOUNT.sub('labuser', line))
    return out, names


def sanitize_nginx(lines):
    names = Pseudonymizer()
    return [IPV4.sub(names.address, line) for line in lines[slice(*NGINX_SLICE)]], names


def synthetic_flood():
    """RULE-HTTP-001 is never reached by the public sample, so generate a minimal, labeled scenario."""
    rng = random.Random(20261214)
    start = datetime(2026, 12, 10, 8, 0, tzinfo=timezone.utc)
    agents = ['python-requests/2.32.3', 'Go-http-client/1.1', 'curl/8.11.1']
    routes = ['/api/v1/orders', '/api/v1/users', '/search', '/health']
    events = []

    def add(ip, count, first, last, statuses):
        span = (last - first).total_seconds()
        for i in range(count):
            at = first + timedelta(seconds=span * i / max(count - 1, 1))
            route = rng.choice(routes)
            target = route + (f'/{rng.randint(1000, 9999)}' if route.startswith('/api') else '?q=test')
            events.append((at, ip, target, rng.choice(statuses), rng.choice(agents)))

    # Flood: 150 requests inside one aligned 1-minute window -> one RULE-HTTP-001 alert.
    add('192.0.2.10', 150, start, start + timedelta(seconds=59), [200, 200, 200, 304])
    # Boundary negative: 119 requests in one window stays one below the threshold.
    add('192.0.2.20', 119, start, start + timedelta(seconds=59), [200, 304])
    # Fixed-window limitation: 140 requests in 20 seconds split 70/70 across a minute boundary -> no alert.
    add('192.0.2.30', 70, start + timedelta(minutes=1, seconds=50), start + timedelta(minutes=1, seconds=59), [200])
    add('192.0.2.30', 70, start + timedelta(minutes=2), start + timedelta(minutes=2, seconds=9), [200])
    events.sort(key=lambda e: (e[0], e[1]))
    return [f'{ip} - - [{at.strftime("%d/%b/%Y:%H:%M:%S +0000")}] "GET {target} HTTP/1.1" {status} 512 "-" "{agent}"'
            for at, ip, target, status, agent in events]


def write(relative, lines):
    path = ROOT / relative
    path.parent.mkdir(parents=True, exist_ok=True)
    data = ('\n'.join(lines) + '\n').encode('utf-8')
    path.write_bytes(data)
    return {'path': relative, 'lines': len(lines), 'bytes': len(data), 'sha256': hashlib.sha256(data).hexdigest()}


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument('--openssh', required=True)
    parser.add_argument('--nginx', required=True)
    args = parser.parse_args()

    ssh, ssh_names = sanitize_openssh(verified_lines(args.openssh, OPENSSH_SHA256))
    nginx, nginx_names = sanitize_nginx(verified_lines(args.nginx, NGINX_SHA256))
    outputs = [
        write('loghub-openssh/openssh-2k.sanitized.log', ssh),
        write('elastic-nginx/nginx-access-1200.sanitized.log', nginx),
        write('synthetic/nginx-request-flood.log', synthetic_flood()),
    ]
    stats = {
        'openssh': {'addresses': len(ssh_names.addresses), 'hostnames': len(ssh_names.hosts)},
        'nginx': {'addresses': len(nginx_names.addresses)},
    }
    print(json.dumps({'outputs': outputs, 'pseudonyms': stats}, indent=2))


if __name__ == '__main__':
    main()
