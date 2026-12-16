# OptionEdge Pro V9

This Android build supports NIFTY paper baskets. It has no enabled production order route. A separate Dhan sandbox screen can rehearse entry orders. Use this build for evaluation.

## Install and connect

1. Install the signed debug APK from the matching GitHub Actions run on Android 6 or newer. A signing-key mismatch can prevent an in-place upgrade. Uninstalling clears local data, including baskets. Use a separate device or profile if needed.
2. In **Home → Connect Dhan**, enter a Dhan client ID and token, then tap **Connect & start local monitoring**. Allow notifications. The token and client ID are encrypted with a device Android Keystore key. Use **Stop and forget session** to remove the saved connection. Reconnect with a valid token after access rejection. Never share credentials with AI.
3. In **Analysis**, inspect the chain, PCR, max pain and payoff tools. Tap a strike and choose CE or PE to populate the editor. Verify expiry, side, price and units before adding a leg. Model and manual calculations work without a connection.

## Options Home

The Home dashboard uses the selected Dhan NIFTY chain. The displayed IST timestamp refers to the request. Snapshots older than 15 seconds are flagged stale. A recent snapshot cannot establish the age of every last trade. Home does not stream. Manual spot inputs affect the editor independently.

Home shows expiry, calendar days to expiry, ATM IV and open interest PCR. ATM uses the nearest listed strike and the lower strike on ties. A separate Dhan index request supplies India VIX and the previous NIFTY close for the percentage change. Missing data appears as a dash. Use Analysis for the detail and AI export.

Today's paper P&L includes baskets closed today and uses the last recorded mark before the IST day for carried positions. It can differ from a broker statement. Each basket card shows cumulative net P&L. Expand a basket to inspect the trigger and plan version. Use Review basket to export its state and import a replacement for validation and approval.

Home settings offers a review interval from 15 to 120 minutes, defaulting to 60 from the latest approval. Drawdown and expiry can shorten it. Proximity to a trigger, loss usage, adjustments and plan expiry can prompt immediate review. Pausing a basket suppresses reminders. Stale marks cannot trigger price alerts. Android reminders depend on notification permission and successful foreground monitor polls. Review prompts never execute trades.

## Local monitoring and data

The foreground service polls Dhan from this phone with a six-second delay between cycles. It rotates open, unpaused basket expiries first. Without an active basket it polls the selected expiry or requests the nearest one. While Home is visible it consumes matching snapshots. Refresh other expiries and Analysis manually. A fresh snapshot indicates a recent chain request only. Live quotes requires a successful monitored update for the selected expiry and recent contract trade timestamps. It does not certify the entire chain. Delayed, skipped and retrying states require attention. The notification shows the latest poll result. Tap View positions for Manager.

Network errors trigger retries. HTTP 401 or 403 disables automatic monitoring until reconnection. The app does not renew broker tokens. Keep the device online, grant notifications and check system battery settings. Force-stop, reboot, sleep, Android background limits or loss of connectivity can interrupt evaluation. Android 15 can limit background data-sync foreground services to six hours in 24 hours. Reopen the app and verify status after interruptions. No server or live execution is enabled.

**Home → Today’s P&L · Calendar** shows the last recorded mark per managed paper basket per IST day. Tap a date for the split. The monthly result uses available marks. A gap can shift several days of movement to the next available mark. Historical daily values cannot be reconstructed for days before tracking. Days with unknown opening marks display a question mark. Days with no recorded values are blank dashes. Weekend columns appear for months with weekend marks.

**Home settings → Data storage & backup** opens Android's file picker for daily CSV, basket JSON or password-protected .oep files. CSV and JSON are private plaintext. Encrypted archives use PBKDF2 and AES-GCM with a 32 MB limit. Save your password separately. A manual backup contains managed V9 paper baskets, their plan versions, events and recorded marks. It excludes credentials, app preferences, standalone drafts, legacy positions and the sandbox order journal. Restore only trusted files into an empty ledger. Open baskets return paused. Review each plan and connect Dhan before resuming. Save a backup outside app storage before clearing data or uninstalling.

## Analysis

**Market Data** uses the NIFTY snapshot from Home. Tap the expiry at the top to choose another date. Switch between five nearby strikes and the full chain. Tap a strike to compare prices, bid and ask sizes, spread, intrinsic and time value, volume and changes, OI, and available broker Greeks. The OI totals dialog shows the previous in-session snapshot for the same expiry when available. Buildup classifications are price/OI heuristics. Premiums also respond to time and volatility.

**Load VIX & bars** separately requests India VIX and up to ten days of NIFTY 5-minute and 15-minute candles. Check the bar timestamps, especially outside market hours. RSI and ATR use Wilder smoothing. EMA uses a simple initial average. Opening levels cover the first 15 minutes. The range estimate uses spot × ATM IV × square root of calendar DTE / 365 with IV converted to a fraction. It is not a probability guarantee. Failed data requests leave unavailable fields. These authenticated endpoints need verification with an entitled Dhan session.

**AI Strategy** takes capital and a loss limit in INR, holding period and strategy preference. Fees come from Builder → AI Plan. Refresh the chain before exporting. Review the disclosure and choose Save JSON, or Share text for smaller requests. Share only with a provider you trust. The export contains market data, your financial preferences, the request identifiers and instructions. It includes the full selected-expiry chain and up to 75 recent completed bars per loaded interval. The snapshot and draft are stored privately on the device. A new export replaces the previous research request.

Import a matching response as a file or pasted JSON within 30 minutes. See the [proposal example](protocol/strategy-example.json). Example identifiers, expiry, units, times and prices are test values. The nested plan uses the existing V2 schema. The AI should omit premiums. The app reconstructs them from the saved snapshot. If the AI recommends no trade, leave the editor unchanged. The app expects a valid strategy object for import.

Inspect expiry risk, entry conditions, scenarios and management before replacing the current editor with **Open in Builder**. Opening a draft sends no orders. Review in Builder → AI Plan before any paper approval. Changing the legs, premiums, expiry, fees or loss limit invalidates the saved proposal for approval. Request a fresh management plan after editing. Review intervals and narrative conditions are advisory. No scheduling service is enabled. The paper loss trigger cannot guarantee the requested loss limit. Check contract units, lot size, spreads and margin separately.

## Builder

- Use **Build** for templates or individual legs. Quantity is contract units. Tap a row to edit, hold it to remove. Save named portfolios under Drafts on Home.
- In **Payoff**, drag across the graph for expiry and theoretical P&L. Use the scenario comparison to vary time, IV and skew. It uses European Black–Scholes, a flat 6.5% rate and a linear IV skew. With chain data, the strongest put OI at or below spot and call OI at or above spot define two breach scenarios. These are stress assumptions.
- **AI Plan** has a separate advisory export for comprehensive analysis. PDF, Markdown and plain text reports are for reading. For automatic management, use **Export V9 management request** with the desired original maximum loss and per-leg cost. Check the basket and any financial information before sharing. The operating system opens a share sheet. No AI account connection runs in the background.
- Paste the returned JSON in **Manager → Import V9 plan** or upload a JSON file and tap **Review uploaded JSON**. Review every leg, rule and amount. Approval starts a paper basket at the exported premiums, which can be hypothetical. The device rejects unmatched, expired or already applied requests. Requests last 30 minutes. A new request for an existing basket supersedes its previous outstanding request.

## Management response

Use the [V2 schema](protocol/management-v2.schema.json) and [exit-only fixture](protocol/valid.json). The [rejection fixture](protocol/invalid.json) illustrates an unknown action. Fixture times and IDs belong to tests. For real paper review, echo protocol, requestId and snapshotId, use the request id as strategyId and increment version by one. Supply a unique planId. Times are UTC epoch milliseconds. Use asOf for createdAt and choose a future expiresAt. Review the plan within 30 minutes of export. Expiry pauses rolls while protective exits remain enabled on fresh data.

The 24,000-character response limit applies after serialization. Put limits and optional rising locks in riskLimits. An example lock is `{"at":1000,"protect":750}` with a target above 1000. All money is INR. Narrative arrays, including entryConditions and adjustments, are for human review only. Approving starts a simulated position immediately. V8 advisory messages cannot authorize V2 automation. Previously exported unversioned requests use the older management envelope.

For a conditional roll, a rules entry has this form.

```json
{"when":"spotBelow","level":24500,"maxDebit":500,"legs":[{"strike":24500,"type":"PE","side":"BUY","quantity":1}]}
```

Rules are ordered. The next rule alone is eligible on a snapshot. Triggers are inclusive and support spotAbove, spotBelow, netAbove and netBelow. Each rule describes the entire same-expiry replacement. A roll closes all old legs and opens all new legs in one simulated operation. Gross units cannot exceed original units. The debit is the new signed premium value minus the old signed value, before costs. Missing replacement marks or a debit above the cap defer the roll. Costs that would trip an exit cause a full exit instead.

## Manager and recovery

- Start Dhan monitoring and grant notifications. The foreground service rotates among expiries, waiting six seconds after each request cycle. Each cycle uses an option chain and full quotes for current and next legs. It rejects requests older than 15 seconds and missing, future or older-than-15-second option trades. The underlying spot comes from the chain. An illiquid contract, rate limit or connection failure may prevent any exit. Check the last update and skipped count. The phone clock must be accurate.
- Net P&L includes gross realized P&L across rolls plus open P&L minus paid and estimated closing costs. Peak net P&L begins at zero. Loss, target and trailing exits take precedence over adjustments. Once activated, the trailing floor rises with peak less drawdown. Each reached lock adds a minimum floor. Gaps can exceed limits. No guaranteed profit or recovery.
- **Stress test / compare next roll** compares holding with a hypothetical immediate roll using the latest stored prices, independent of trigger eligibility. **Reanalyse** shares current legs, costs, history, limits and marked results. Replacement retains prior P&L, original risk cap and fills. It cannot widen the current loss, loosen active trailing protection or lower the current exit floor. Review historical approvals under **Plan versions & fills**.
- Pause an individual basket or use **Emergency stop** to stop monitoring, pause all open baskets and disarm legacy rules. Stopping via notification only stops polling. Neither cancels broker orders. An explicit manual paper close still requires fresh quotes. A paused basket needs Resume. After a process restart, verify the recovered SQLite records and the latest successful update. The app requests a service restart for enabled sessions and retries on launch. Stopping manually disables automatic startup until you connect again. Android can terminate foreground services and limits background data sync on newer versions.
- Legacy single-position tools have separate storage, manual snapshots and before-cost P&L. They do not control V9 baskets.

## Broker verification

Production positions, orders and funds are read only. For an open, unpaused V9 basket with quotes, **Dhan sandbox** accepts separate Dhan Cloud sandbox credentials. Review the entry limits before advancing. Buy legs precede sell legs. Each advance checks correlation ID and reconciles prior fills before submitting at most one new sandbox leg. Use the same sandbox account throughout. Reopen the same control to reconcile. Unknown acknowledgements, partial fills or conflicting orders block further submission. Review those states in Dhan Cloud. Reservations survive restarts. Sandbox rehearsals are independent of paper exits and rolls. Never enter a production token on this screen.

## Scope and verification

Run `bash tests/run.sh` with JDK 17 and curl. The workflow builds the app and instrumentation APK with Gradle 8.9 and SDK 35. It exercises mocked data, two baskets, force-stop recovery and navigation on an API 35 emulator. Screenshots use test records.

Remaining verification includes authenticated Dhan sessions, real sandbox order lifecycle, actual exchange hours, endurance under device power restrictions and additional Android versions. Production execution remains locked. Initial premiums are manual simulations. Monitored paper exits and rolls require fresh trade times and two-sided top-of-book depth. Sales use bid and purchases use ask. Missing or crossed markets and insufficient size block the affected fill. This model omits queue priority, competition across baskets, deeper levels, partial execution, additional slippage, variable taxes, lot-size enforcement, exercise and settlement. The expiry check assumes 15:30 IST on the supplied date. It cannot verify holidays or special sessions. Close before expiry. The local database has no cloud backup. Use paper monitoring only while supervised.
