# TradingView strategy fills for OptionEdge

The phone keeps Dhan quotes, portfolios and plans local. TradingView needs a reachable HTTPS endpoint to deliver an alert. Use a computer you control with Python 3.9+ and a public HTTPS domain. This relay retains just the latest fill for one NIFTY strategy. It has no broker access.

1. Run `python3 receiver.py https://signals.example.com` with your own hostname as an unprivileged user. Keep it running. Point an HTTPS reverse proxy on port 443 at 127.0.0.1:8787. Use a valid public certificate, preserve the path and Authorization header, disable logging of paths, headers and bodies, buffer requests, limit traffic and synchronize both clocks. Keep the proxy on the same machine. Restrict writes to TradingView's current published webhook source addresses where possible.
2. Read `~/.optionedge-relay/pairing.txt` privately. From Settings → TradingView signals, tap Pair receiver. Transfer the private phone-pairing.json securely to the phone and choose Import setup file. You can also use line 2 of pairing.txt in the pairing dialog. Check for Connected. Clear the clipboard. The phone encrypts its reader configuration with Android Keystore.
3. In TradingView enable two-factor authentication and use an account with webhook access. Add your strategy to standard NSE:NIFTY candles, create an alert for strategy order fills only, enable Webhook URL and paste line 1 there. Paste the following as the entire message, also available under Copy alert message in the app.

```json
{"symbol":"{{exchange}}:{{ticker}}","action":"{{strategy.order.action}}","position":"{{strategy.market_position}}","price":{{strategy.order.price}},"time":"{{timenow}}","interval":"{{interval}}"}
```

4. Check the TradingView alert log on the next strategy fill, then check the phone for its action, resulting strategy position, price and IST time. Buy can close a short. These are simulated strategy fills. They do not establish broker fills or override Dhan quotes. Review in Analysis → AI strategy. A fresh fill is included as tradingView in new research JSON. Time is UTC epoch milliseconds.

The webhook URL is a write credential. Anyone holding it can submit signals. It does not cryptographically verify origin. Never include broker secrets. Disconnect clears this phone only. To revoke both credentials, stop the relay, move the private .optionedge-relay directory into secure storage, restart, pair again and update the alert. Protect the directory and avoid third-party logs.

Only positive numeric prices, buy/sell, long/short/flat and minute or D/W/M intervals are supported. POST returns 204 on acceptance, 403 for authorization failure, 400 for invalid, over 120 seconds old or over 5 seconds future, 409 for an equal or older second. Only one fill per second is accepted. The phone polls approximately every 8–12 seconds while active or during local monitoring. Intermediate fills can be missed. A disconnected or stopped device may miss all alerts. This is a latest-state display for review. No execution, guaranteed delivery or complete trade history.

For a loopback smoke test use `python3 -B test_receiver.py`. It uses temporary credentials and storage.
