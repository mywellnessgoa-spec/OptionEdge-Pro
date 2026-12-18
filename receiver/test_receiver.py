import datetime as dt
import http.client
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import threading
import receiver

with TemporaryDirectory() as tmp, receiver.server(0, Path(tmp), 'write', 'read') as srv:
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    def request(path, expected, token='', seconds=0, **change):
        stamp = dt.datetime.now(dt.timezone.utc)+dt.timedelta(seconds=seconds)
        event = dict(symbol='NSE:NIFTY', action='sell', position='flat', price=24000,
                     interval='5', time=stamp.strftime('%Y-%m-%dT%H:%M:%SZ'))
        conn = http.client.HTTPConnection(*srv.server_address)
        conn.request('GET' if path=='/signals' else 'POST', path, json.dumps(dict(event, **change)),
                     {'Authorization':'Bearer '+token,'Content-Type':'application/json'})
        res = conn.getresponse()
        assert res.status == expected, (res.status,expected)
        return res.read()
    request('/hook/read',403)
    request('/signals',403,'write')
    assert request('/signals',200,'read') == b'{}'
    request('/hook/write',400,seconds=-125)
    request('/hook/write',400,seconds=10)
    request('/hook/write',400,symbol='OTHER')
    request('/hook/write',400,price=-1)
    start = dt.datetime.now(dt.timezone.utc) - dt.timedelta(seconds=5)
    opened = start.strftime('%Y-%m-%dT%H:%M:%SZ')
    closed = (start + dt.timedelta(seconds=1)).strftime('%Y-%m-%dT%H:%M:%SZ')
    request('/hook/write',204,action='buy',position='long',time=opened)
    assert json.loads(request('/signals',200,'read'))['position']=='long'
    request('/hook/write',409,action='buy',position='long',time=opened)
    request('/hook/write',204,time=closed)
    request('/hook/write',409,time=opened)
    assert json.loads(request('/signals',200,'read'))['position']=='flat'
    assert json.loads((Path(tmp) / 'latest.json').read_bytes())['position']=='flat'
    srv.shutdown()
    print('PASS loopback authentication, empty state, freshness, schema, deduplication, ordering, entry/exit and persistence')
