"""Single-strategy TradingView relay. Run behind a private HTTPS reverse proxy."""
import datetime as dt
import hmac
import json
import math
import os
from pathlib import Path
import re
import secrets
import sys
import time
from http.server import BaseHTTPRequestHandler, HTTPServer


def validate(data, now):
    if set(data) != {'symbol', 'action', 'position', 'price', 'time', 'interval'}:
        raise ValueError()
    if (data['symbol'] != 'NSE:NIFTY' or data['action'] not in ('buy', 'sell')
            or data['position'] not in ('long', 'short', 'flat')
            or not re.fullmatch(r'[1-9][0-9]{0,3}|[DWM]', data['interval'])
            or type(data['price']) not in (int, float)
            or not math.isfinite(data['price']) or data['price'] <= 0):
        raise ValueError()
    stamp = dt.datetime.strptime(data['time'], '%Y-%m-%dT%H:%M:%SZ')
    epoch = int(stamp.replace(tzinfo=dt.timezone.utc).timestamp()) * 1000
    if not -5000 <= now - epoch <= 120000:
        raise ValueError()
    return dict(data, time=epoch)


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def setup(self):
        super().setup()
        self.connection.settimeout(2)

    def respond(self, status, payload=b''):
        self.send_response(status)
        self.send_header('Content-Type', 'application/json')
        self.send_header('Cache-Control', 'no-store')
        self.send_header('Content-Length', str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    def do_GET(self):
        auth = self.headers.get('Authorization', '').encode()
        if self.path != '/signals' or not hmac.compare_digest(auth, self.server.auth):
            return self.respond(403)
        file = self.server.file
        self.respond(200, file.read_bytes() if file.exists() else b'{}')

    def do_POST(self):
        if not hmac.compare_digest(self.path.encode(), self.server.hook):
            return self.respond(403)
        try:
            size = int(self.headers['Content-Length'])
            if not 0 < size <= 2048 or self.headers.get_content_type() != 'application/json':
                return self.respond(400)
            event = validate(json.loads(self.rfile.read(size)), int(time.time()*1000))
        except (ValueError, TypeError, OverflowError, RecursionError):
            return self.respond(400)
        file = self.server.file
        if file.exists() and event['time'] <= json.loads(file.read_bytes())['time']:
            return self.respond(409)
        tmp = file.with_suffix('.tmp')
        tmp.write_text(json.dumps(event))
        tmp.replace(file)
        self.respond(204)


def server(port, folder, hook, token):
    # Serialize compare-and-replace. Proxy must buffer requests and limit traffic.
    srv = HTTPServer(('127.0.0.1', port), Handler)
    srv.file = folder / 'latest.json'
    srv.hook = ('/hook/' + hook).encode()
    srv.auth = ('Bearer ' + token).encode()
    return srv


if __name__ == '__main__':
    if len(sys.argv) != 2 or not re.fullmatch(r'https://[a-zA-Z0-9.-]+', sys.argv[1]):
        sys.exit('Usage: python3 receiver.py https://your-domain.example')
    os.umask(0o077)
    folder = Path.home() / '.optionedge-relay'
    folder.mkdir(exist_ok=True, mode=0o700)
    keys = folder / 'keys.json'
    if not keys.exists():
        with keys.open('x') as f:
            json.dump([secrets.token_urlsafe(32) for _ in range(2)], f)
    hook, token = json.loads(keys.read_text())
    with server(8787, folder, hook, token) as srv:
        with (folder / 'pairing.txt').open('w') as f:
            print(sys.argv[1] + '/hook/' + hook, file=f)
            print(json.dumps(dict(url=sys.argv[1] + '/signals', token=token)), file=f)
        with (folder / 'phone-pairing.json').open('w') as f:
            json.dump(dict(url=sys.argv[1] + '/signals', token=token), f)
        print('Private setup saved in ~/.optionedge-relay/pairing.txt and phone-pairing.json')
        srv.serve_forever()
