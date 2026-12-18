# OptionEdge Pro V9

This Android build supports NIFTY paper baskets. It has no enabled production order route. A separate Dhan sandbox screen can rehearse entry orders. Use this build for evaluation.

## Install and connect

1. Install the signed debug APK from the matching GitHub Actions run on Android 6 or newer. A signing-key mismatch can prevent an in-place upgrade. Uninstalling clears local data, including baskets. Use a separate device or profile if needed.
2. In **Home → Connect Dhan**, enter a Dhan client ID and token, then tap **Connect & start local monitoring**. Allow notifications. The token and client ID are encrypted with a device Android Keystore key. Use **Stop and forget session** to remove the saved connection. Reconnect with a valid token after access rejection. Never share credentials with AI.
3. In **Analysis**, inspect the chain, PCR, max pain and payoff tools. Tap a strike and choose CE or PE to populate the editor. Verify expiry, side, price and units before adding a leg. Model and manual calculations work without a connection.

## Options Home

The Home dashboard uses the selected Dhan NIFTY chain. The displayed IST timestamp refers to the request. Snapshots older than 15 seconds are flagged stale. A recent snapshot cannot establish the age of every last trade. Home does not stream. Use Dhan expiry selection and refresh for spot. Settings → TradingView signals accepts strategy fills via the [self-hosted webhook receiver](receiver/README.md). Only fresh signals are included in new AI research exports. The custom options Builder remains available.

Home shows expiry, calendar days to expiry, ATM IV and open interest PCR. ATM uses the nearest listed strike and the lower strike on ties. A separate Dhan index request supplies India VIX and the previous NIFTY close for the percentage change. Missing data appears as a dash. Use Analysis for the detail and AI export.

Today's paper P&L includes baskets closed today and uses the last recorded mark before the IST day for carried positions. It can differ from a broker statement. Each basket card shows cumulative net P&L. Expand a basket to inspect the trigger and plan version. Use Review basket to export its state and import a replacement for validation and approval.

## Home settings

- **Broker connections** stores a preferred broker for planning. Dhan supplies NIFTY data. The optional Zerodha, Upstox, FYERS, Groww and Angel One profile checks make a single HTTPS GET to the indicated broker. Check status is historical, scoped to the activity and discarded on recreation. No execution credentials are retained. No broker routing or live trading is enabled.
- **Paper risk & capital** sets a return denominator, new basket loss budget, new entry daily cutoff, combined open budgets and adjustment limit. The daily cutoff blocks entries if current open marks are missing or stale. Settings do not force-close positions. Approved loss rules, adjustments and protective exits keep operating. Recheck all budgets after a restore.
- **Reviews** offers fixed or intelligent adaptive timing. The default normal interval is 60 minutes with a range of 15–120. A stable profitable basket can extend to the maximum when IV and delta are available. At balanced sensitivity a two percentage point rise in quantity-weighted mean IV shortens the interval to 30 minutes. A 0.10 change in signed delta per gross unit shortens it to 15 minutes. The baseline is the first measured snapshot of the current plan and roll step. Missing metrics cannot signal stability. Drawdown and expiry can accelerate reviews. Urgent loss, trigger proximity and plan expiry warnings work in both modes. Paused baskets suppress reviews. Review prompts never place trades.
- **Notifications** controls reviews, fills, network interruptions and expiry hints. A readable token expiry claim is used only as a warning within 30 minutes. Dhan decides whether a session is usable. **Display & privacy** adjusts Home row density and contrast, and can hide the daily result from the ongoing notification.
- **AI strategy preferences** opens Analysis. Save or share a research request to record it locally. The matching imported proposal is also retained in the research archive.

## Local monitoring and data

The foreground service polls Dhan from this phone with a six-second delay between cycles. It rotates open, unpaused basket expiries first. Without an active basket it polls the selected expiry or requests the nearest one. While Home is visible it consumes matching snapshots. Refresh other expiries and Analysis manually. A fresh snapshot indicates a recent chain request only. Live quotes requires a successful monitored update for the selected expiry and recent contract trade timestamps. It does not certify the entire chain. Delayed, skipped and retrying states require attention. The notification shows the latest poll result. Tap View positions for Position.

Network errors trigger retries. HTTP 401 or 403 disables automatic monitoring until reconnection. The app does not renew broker tokens. Keep the device online, grant notifications and check system battery settings. Force-stop, reboot, sleep, Android background limits or loss of connectivity can interrupt evaluation. Android 15 can limit background data-sync foreground services to six hours in 24 hours. Reopen the app and verify status after interruptions. No server or live execution is enabled.

**Home → Today’s P&L · Calendar** shows the last recorded mark per managed paper basket per IST day. Tap a date for the split. The monthly result uses available marks. A gap can shift several days of movement to the next available mark. Historical daily values cannot be reconstructed for days before tracking. Days with unknown opening marks display a question mark. Days with no recorded values are blank dashes. Weekend columns appear for months with weekend marks.

Performance has Calendar, Analytics and Trades tabs. Select manual or AI origin, a basket, a month, a year or a date range. The daily measure can be net, gross or realized gross. Select a day and open Day activity for realized gross, change in open P&L, estimated costs, peak, low and drawdown. These details accumulate after upgrade. The net result includes accrued costs and estimated closing costs. Returns divide recorded results by configured paper capital. Weekly and monthly summaries use only recorded days. Drawdown in Analytics is based on daily marks. Trades lists plan approvals, simulated events and up to 200 recorded review transitions per basket. Use Export to save a filtered spreadsheet, CSV, PNG or PDF of the view, or full selected basket histories in JSON for AI. Very tall views require a shorter date range. Report files are unencrypted.

**Home settings → Data storage & backup** offers CSV, JSON and encrypted .oep archives. Backups include managed baskets, versions, events, marks, named drafts and preferences. Restore requires a trusted file and an empty ledger. Open baskets return paused. Missing named drafts and review, broker preference and display settings are restored. Risk limits and notification permission must be checked separately. Credentials, legacy positions and sandbox order journals are excluded. Password-protected archives use PBKDF2 and AES-GCM with a 32 MB limit. Keep the password separately.

Under **Storage, daily backups & research files → Manage**, enable daily local copies with a password protected by Android Keystore. The app keeps 30 copies in private storage. A new cycle begins at 16:00 IST. A copy runs when the app or service is active, with catch-up on next use. Use Download a backup to save a copy outside the app before uninstalling or clearing data. No cloud or off-device backup runs automatically. Research history is separate. Download it as a private unencrypted ZIP of exported research requests, imported proposals and five-minute market summaries per polled expiry. Summary retention defaults to 90 days. Pruning runs on resume and when you choose a retention period. Full option chains are retained in saved research requests only.

## Analysis

**Market Data** uses the NIFTY snapshot from Home. Tap the expiry at the top to choose another date. Switch between five nearby strikes and the full chain. Tap a strike to compare prices, bid and ask sizes, spread, intrinsic and time value, volume and changes, OI, and available broker Greeks. The OI totals dialog shows the previous in-session snapshot for the same expiry when available. Buildup classifications are price/OI heuristics. Premiums also respond to time and volatility.

**Load VIX & bars** separately requests India VIX and up to ten days of NIFTY 5-minute and 15-minute candles. Check the bar timestamps, especially outside market hours. RSI and ATR use Wilder smoothing. EMA uses a simple initial average. Opening levels cover the first 15 minutes. The range estimate uses spot × ATM IV × square root of calendar DTE / 365 with IV converted to a fraction. It is not a probability guarantee. Failed data requests leave unavailable fields. These authenticated endpoints need verification with an entitled Dhan session.

**AI Strategy** takes capital and a loss limit in INR, holding period and strategy preference. Fees come from Builder → AI Plan. Refresh the chain before exporting. Review the disclosure and choose Save JSON or Share JSON. Share only with a provider you trust. The export contains market data, your financial preferences, the request identifiers and instructions. It includes the full selected-expiry chain and up to 75 recent completed bars per loaded interval. The snapshot and draft are stored privately on the device. A new export replaces the previous research request.

Import a matching response as a file or pasted JSON within 30 minutes. See the [proposal example](protocol/strategy-example.json). Example identifiers, expiry, units, times and prices are test values. The nested plan uses the existing V2 schema. The AI should omit premiums. The app reconstructs them from the saved snapshot. If the AI recommends no trade, leave the editor unchanged. The app expects a valid strategy object for import.

Inspect expiry risk, entry conditions, scenarios and management before replacing the current editor with **Open in Builder**. Opening a draft sends no orders. Review in Builder → AI Plan before any paper approval. Changing the legs, premiums, expiry, fees or loss limit invalidates the saved proposal for approval. Request a fresh management plan after editing. Review intervals and narrative conditions are advisory. No scheduling service is enabled. The paper loss trigger cannot guarantee the requested loss limit. Check contract units, lot size, spreads and margin separately.

## Builder

- Use **Build** for templates or individual legs. Quantity is contract units. Tap a row to edit, hold it to remove. Save named portfolios under Drafts on Home.
- In **Payoff**, drag across the graph for expiry and theoretical P&L. Use the scenario comparison to vary time, IV and skew. It uses European Black–Scholes, a flat 6.5% rate and a linear IV skew. With chain data, the strongest put OI at or below spot and call OI at or above spot define two breach scenarios. These are stress assumptions.
- **AI Plan** has a separate advisory export for comprehensive analysis. PDF, Markdown and plain text reports are for reading. For automatic management, use **Export V9 management request** with the desired original maximum loss and per-leg cost. Check the basket and any financial information before sharing. The operating system opens a share sheet. No AI account connection runs in the background.
- Paste the returned JSON in **Position → Import AI plan → Paste V9 plan** or upload a JSON file and tap **Review uploaded JSON**. Review every leg, rule and amount. Approval starts a paper basket at the exported premiums, which can be hypothetical. The device rejects unmatched, expired or already applied requests. Requests last 30 minutes. A new request for an existing basket supersedes its previous outstanding request.

## Management response

Use the [V2 schema](protocol/management-v2.schema.json) and [exit-only fixture](protocol/valid.json). The [rejection fixture](protocol/invalid.json) illustrates an unknown action. Fixture times and IDs belong to tests. For real paper review, echo protocol, requestId and snapshotId, use the request id as strategyId and increment version by one. Supply a unique planId. Times are UTC epoch milliseconds. Use asOf for createdAt and choose a future expiresAt. Review the plan within 30 minutes of export. Expiry pauses rolls while protective exits remain enabled on fresh data.

The 24,000-character response limit applies after serialization. Put limits and optional rising locks in riskLimits. An example lock is `{"at":1000,"protect":750}` with a target above 1000. All money is INR. Narrative arrays, including entryConditions and adjustments, are for human review only. Approving starts a simulated position immediately. V8 advisory messages cannot authorize V2 automation. Previously exported unversioned requests use the older management envelope.

For a conditional roll, a rules entry has this form.

```json
{"when":"spotBelow","level":24500,"maxDebit":500,"legs":[{"strike":24500,"type":"PE","side":"BUY","quantity":1}]}
```

Rules are ordered. The next rule alone is eligible on a snapshot. Triggers are inclusive and support spotAbove, spotBelow, netAbove and netBelow. Each rule describes the entire same-expiry replacement. A roll closes all old legs and opens all new legs in one simulated operation. Gross units cannot exceed original units. The debit is the new signed premium value minus the old signed value, before costs. Missing replacement marks or a debit above the cap defer the roll. Costs that would trip an exit cause a full exit instead.

## Position and recovery

Open **Position** from the bottom navigation or the Paper portfolio shortcut on Home. Tap today's paper P&L to open Calendar. Open lists unpaused baskets, with urgent reviews first. Paused and Closed have separate filters. The amber **Review basket** prompt opens Management for the highest-priority review. The activity list opens the relevant basket history.

Tap a card to open **Risk**. The gauge shows cumulative basket P&L. Zero sits at the top, with the planned loss on the left and target on the right. The two halves use separate scales. A dot stops at the endpoint if the value goes beyond a limit. The amount shows the full value. The overview bar uses a linear scale with a white tick at zero. Missing marks do not receive a marker.

- **Legs** lists contracts, sides, quantities and simulated entry premiums.
- **Risk** shows the exit floor, drawdown, trigger and loss budget.
- **Scenarios** estimates expiry outcomes at five price levels around the saved spot. These estimates assume unchanged legs and include realized results and estimated costs. Stress test opens the separate time and volatility model.
- **Management** shows the approved protection rules, roll progress and review schedule. Import and approve the matching AI response here.
- **History** lists approvals, recorded events and review reasons. **Switch basket** changes the selection. **All baskets** returns to the overview.

Use **AI review → Share position** for an updated AI request. Expand **Broker & journal tools** for read-only Dhan positions, orders and funds.

- Tap **Start monitoring** and grant notifications. Tap the pinned status to see the last polling result. The foreground service rotates among expiries, waiting six seconds after each request cycle. Each cycle uses an option chain and full quotes for current and next legs. It rejects requests older than 15 seconds and missing, future or older-than-15-second option trades. The underlying spot comes from the chain. An illiquid contract, rate limit or connection failure may prevent any exit. Check the last update and skipped count. The phone clock must be accurate.
- Net P&L includes gross realized P&L across rolls plus open P&L minus paid and estimated closing costs. Peak net P&L begins at zero. Loss, target and trailing exits take precedence over adjustments. Once activated, the trailing floor rises with peak less drawdown. Each reached lock adds a minimum floor. Gaps can exceed limits. No guaranteed profit or recovery.
- **Stress test** compares holding with a hypothetical immediate roll using the latest stored prices, independent of trigger eligibility. **AI review → Share position** shares current legs, costs, history, limits and marked results. Replacement retains prior P&L, original risk cap and fills. It cannot widen the current loss, loosen active trailing protection or lower the current exit floor. Review historical approvals under **History → All plan versions & fills**.
- Pause an individual basket or use **Emergency stop** to stop monitoring, pause all open baskets and disarm legacy rules. Stopping via notification only stops polling. Neither cancels broker orders. An explicit manual paper close still requires fresh quotes. A paused basket needs Resume. After a process restart, verify the recovered SQLite records and the latest successful update. The app requests a service restart for enabled sessions and retries on launch. Stopping manually disables automatic startup until you connect again. Android can terminate foreground services and limits background data sync on newer versions.
- Legacy single-position tools have separate storage, manual snapshots and before-cost P&L. They do not control V9 baskets.

## Broker verification

Production positions, orders and funds are read only. For an open, unpaused V9 basket with quotes, **Dhan sandbox** accepts separate Dhan Cloud sandbox credentials. Review the entry limits before advancing. Buy legs precede sell legs. Each advance checks correlation ID and reconciles prior fills before submitting at most one new sandbox leg. Use the same sandbox account throughout. Reopen the same control to reconcile. Unknown acknowledgements, partial fills or conflicting orders block further submission. Review those states in Dhan Cloud. Reservations survive restarts. Sandbox rehearsals are independent of paper exits and rolls. Never enter a production token on this screen.

## Scope and verification

Run `bash tests/run.sh` with JDK 17 and curl. The workflow builds the app and instrumentation APK with Gradle 8.9 and SDK 35. It exercises mocked data, two baskets, force-stop recovery and navigation on an API 35 emulator. Screenshots use test records.

Remaining verification includes authenticated Dhan sessions, real sandbox order lifecycle, actual exchange hours, endurance under device power restrictions and additional Android versions. Production execution remains locked. Initial premiums are manual simulations. Monitored paper exits and rolls require fresh trade times and two-sided top-of-book depth. Sales use bid and purchases use ask. Missing or crossed markets and insufficient size block the affected fill. This model omits queue priority, competition across baskets, deeper levels, partial execution, additional slippage, variable taxes, lot-size enforcement, exercise and settlement. The expiry check assumes 15:30 IST on the supplied date. It cannot verify holidays or special sessions. Close before expiry. The local database has no cloud backup. Use paper monitoring only while supervised.

## Builder and AI files

Choose a Dhan expiry and browse the inline NIFTY chain in Builder. Tap a put or call quote to fill the leg editor, or choose a searchable template. Calendar spreads require multi-expiry support and are currently unavailable. In Payoff, inspect the green profit and red loss curves and vary days to expiry, spot and model IV. Estimates are before costs.

In **AI Plan**, use **Share strategy file with AI** to send the JSON attachment through Android. After the AI returns its plan JSON, use **Import AI review file** or share the JSON to OptionEdge. Review the assessment, rules and adjustments through **Review plan and deploy paper**. The app checks the matching request and asks for explicit approval before paper deployment. A compatible AI app is needed for direct sharing.

## Position monitoring and revisions

Home shows a market and portfolio summary. Use the bottom tabs for Analysis, Builder and Position. Settings contains TradingView pairing. On Position, each open basket has a Review plan action. Share its current snapshot with AI, then choose Import revised JSON from the same basket. The app checks the plan against this basket and its saved request before showing the active plan and proposed revision for approval.

The existing local foreground service checks portfolios in the background while Dhan is connected. The display shows the last check and quote freshness. Android can stop the service, and an expired token or missing network can interrupt monitoring. Emergency stop still pauses baskets and stops the service.

Position shows the latest TradingView fill and the position reported by the strategy in a separate panel. This data is advisory and separate from basket accounting. A recovered older signal is labeled historical. The receiver tracks one strategy's latest fill and requires a publicly reachable HTTPS endpoint with the supplied relay running.

### Share directly between apps

From Builder, Analysis, or a Position review, open **Share with AI**. Choose **Share directly as text** to open Android's share sheet for apps that accept plain text. Large requests go as a text attachment to stay within Android's transfer limit. **Share JSON attachment** sends the original structured file.

If the AI app offers Android sharing for its reply, share the JSON reply to **OptionEdge Pro**. A single fenced JSON block is also accepted. The app checks the response against the saved request and keeps approval separate. For AI apps that only let you download the response, use the existing JSON file picker.

### Install updates without losing local data

Use the same trusted distribution channel to update in place. Android requires the same package name and a compatible signing certificate. Settings → App update shows the installed version. OptionEdge does not install APKs itself. If Play Protect blocks an APK, keep Play Protect enabled and do not install the blocked file.

Keep distributing through one signing channel. Workspace APKs signed by the same retained key can upgrade each other as the version code increases. Standard GitHub Actions debug artifacts can be signed by a different runner key. For in-place updates from CI, configure a persistent signing key through secure CI storage before distributing those builds. Never put the key or its password in GitHub source files.

### Exchange execution restrictions

Paper entries and exits require a verified NSE derivatives session, a matching expiry, current option quotes with executable depth, and valid Dhan contract lot sizes. The app refreshes public exchange status and the derivatives holiday calendar independently of the broker session. If verification is unavailable, execution stays blocked. Builder analysis and draft saving remain available after hours. Settings → Paper risk & capital includes optional per-unit paper slippage, applied to executable bids and asks.

The session engine accepts special session windows from a verified schedule. The current public NSE holiday feed does not publish those windows, so this build blocks special sessions whose timing it cannot verify. Production broker submission remains disabled. The sandbox validates session, quotes, lot size and margin. Emergency stop remains available outside market hours and attempts cancellation for sandbox orders with a retained authenticated sandbox session.
