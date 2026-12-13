import os, json, sqlite3, time, hmac, math
from flask import Flask, request, jsonify
app=Flask(__name__)
app.config["MAX_CONTENT_LENGTH"]=16384
DB=os.environ.get("SIGNAL_DB","signals.sqlite")
SECRET=os.environ["WEBHOOK_SECRET"]
KEY=os.environ["FEED_KEY"]
def db():
    c=sqlite3.connect(DB,timeout=10)
    c.execute("CREATE TABLE IF NOT EXISTS signals (id TEXT PRIMARY KEY, symbol TEXT, strategy TEXT, timestamp INTEGER, payload TEXT)")
    return c
@app.post("/webhook")
def webhook():
    j=request.get_json(silent=True)
    if not isinstance(j,dict) or not hmac.compare_digest(str(j.get("secret","")),SECRET): return jsonify(error="unauthorized"),401
    try:
        symbol=str(j["symbol"]); strategy=str(j["strategy"]); side=j["side"]; entry=float(j["entry"]); ts=int(j["timestamp"])
        assert 0<len(symbol)<=100 and 0<len(strategy)<=100 and side in ("LONG","SHORT") and math.isfinite(entry) and entry>0 and abs(int(time.time()*1000)-ts)<300000
    except (KeyError,ValueError,TypeError,AssertionError,OverflowError): return jsonify(error="invalid signal"),400
    payload=dict(symbol=symbol,strategy=strategy,side=side,entry=entry,timestamp=ts)
    ident=f"{symbol}|{strategy}|{side}|{ts}"
    with db() as c: c.execute("INSERT OR IGNORE INTO signals VALUES(?,?,?,?,?)",(ident,symbol,strategy,ts,json.dumps(payload)))
    return jsonify(ok=True)
@app.get("/latest")
def latest():
    if not hmac.compare_digest(request.headers.get("Authorization",""),"Bearer "+KEY): return jsonify(error="unauthorized"),401
    with db() as c: row=c.execute("SELECT payload FROM signals WHERE symbol=? AND strategy=? ORDER BY timestamp DESC LIMIT 1",(request.args.get("symbol",""),request.args.get("strategy",""))).fetchone()
    return (json.loads(row[0]) if row else (jsonify(error="no signal"),404))
@app.get("/history")
def history():
    if not hmac.compare_digest(request.headers.get("Authorization",""),"Bearer "+KEY): return jsonify(error="unauthorized"),401
    with db() as c: rows=c.execute("SELECT payload FROM signals ORDER BY timestamp DESC LIMIT 200").fetchall()
    return jsonify([json.loads(r[0]) for r in rows])
