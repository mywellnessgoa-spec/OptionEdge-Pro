# V9 engineering handoff

Work continues on `v9-management-engine`. Do not deploy to production. No broker orders were submitted during verification.

## Branch inventory

- Main at 38abc2a contains the Java four-panel UI, drafts, analysis, sharing and earlier plan review. Version metadata is 2.0.
- Origin/v8-professional at bd4e1b0 has the Kotlin/Compose 8.0-dev application. Its instrument master, market analytics, streaming, report and strategy modules diverged at 84bac4c. They are absent from the Java branch. Catalog.java preserves all 93 scenario and adjustment identifiers from its MasterPlanProtocol. They are advisory labels.
- The starting V9 head 303760d already included the 28a3e80 compile fix, integrated ManagementRisk, paper management, foreground polling, SQLite and a separate sandbox journal. The original brief's blocked-paper baseline was stale. Retained this branch and its existing data model. Production submission stays disabled.

## Acceptance matrix

| Area | Evidence and remaining gaps |
| --- | --- |
| Home and Analysis | NIFTY chain, spot and OI tools retained. V8 breadth, multi-instrument metadata, technicals, calendar and authenticated signals still require integration. |
| Builder and Manager | Single-expiry legs, templates, graph and simulated premiums. Expiry risk checks all strikes and zero and tests the terminal call slope. JVM spread and uncovered-call tests passed. Device interaction pending. |
| Protocol | PlanProtocol validates the new request-bound subset before Book approval. V2 schema and both fixtures checked with Draft 2020-12. JVM tests reject mismatched identities, unknown rules, expired plans and downgrades. Ordered one-shot rules only. Nested predicates, approval lifecycle and complete V8 migration pending. |
| Paper ledger | Ledger serializes basket updates to SQLite. Book evaluates risk before one possible roll and records events. Decimal calculations use numeric JSON storage with round-trip checks. JVM coverage includes fees, restart via JSON, replacement, profit floors, reversal, stale data, duplicates, depth and roll spread. Android database recovery still needs emulator execution. |
| Pricing | European Black–Scholes with skew, expiry intrinsic, OI breaches and independent spot and IV grids. JVM fixtures passed. Full path replay, per-leg volatility and candidate ranking pending. |
| Monitoring | Foreground polling only. Device or network interruption can prevent exits. Top-of-book fill model uses simulated opening premiums. Verified contract master, trading calendar, latency, partial paper fills and account-wide limits pending. |
| Broker | Mock margin, rejection/reconciliation paths, trade times, partial fills and timeouts tested. No authenticated verification. Keep production locked pending official API, regulatory, security, permissions and end-to-end safety review. |
| Android | CI includes engine tests, lint, both APKs, API 35 recovery, navigation, logcat and screenshots. No local KVM device. No emulator run or screenshots verified here. Full UI flow, small screens, migrations and long-lived monitoring remain open. |

## Resume

1. Switch to v9-management-engine. Use JDK 17, Gradle 8.9, Android Platform 35 and Build Tools 34.0.0. Run `bash tests/run.sh` and `gradle :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug`. The standalone suite exercises domain code. The Gradle unit suite runs PreviewTest using Robolectric API 35.
2. Run the Build APK workflow on this branch. Inspect verification-reports, OptionEdge-Pro-APK and OptionEdge-Pro-Emulator. Extend RecoveryTest and tests/panels.py through import, deployment, roll, restart, replacement and exit. Keep tests on fixtures.
3. Port V8 InstrumentMaster behind an injected data source. Bind ID, segment, expiry, lot, tick and exchange session to each leg. Gate simulated automatic entry on verified depth and liquidity. Keep hypothetical editor premiums in an isolated manual mode.
4. Add migrations and partial-fill journal tests, daily limits and scenario ranking before extending automation. Verify official Dhan contracts and sandbox recovery independently before any live consideration.

## Local verification

Gradle 8.9 on Java 21 with SDK 35 assembled the debug and instrumentation APKs. After replacing numeric Android constants the final build reported BUILD SUCCESSFUL in 1m 23s, 67 actionable tasks. Lint reported 0 errors and 43 warnings. The standalone engine suite reported 11 PASS lines on JDK 17 and 21. The debug APK passed apksigner verification. No release signing or physical device testing was performed.

## Options Home update

Home now uses OptionSnapshot and OptionsHome for NIFTY chain metrics, OI comparison and a separate manual editor. The JDK 17 standalone suite reported 12 PASS groups. Gradle assembled both APKs with 0 lint errors and 47 warnings. A temporary Robolectric API 35 test rendered disconnected, fixture and OI-change states at 412 × 892 dp. No broker connection, device or exchange data was used. The app ships without demo quotes. Verify Dhan field units and timestamps with an authenticated read-only session before relying on the display. Historical IV, India VIX, technical indicators and breadth remain unavailable.

## Analysis and AI drafts

Analysis now supports Market Data and AI Strategy with full selected-expiry quote inspection, session comparisons and optional Dhan VIX and candle requests. StrategyResearch binds a proposal to a saved request and derives premiums locally. The nested plan uses V2 validation. Builder approval checks for changes to the proposal. Review schedules remain advisory. Historical IV rank, verified instrument lots and ticks, breadth, futures, trading events, cross-expiry surfaces and broker margin are still missing.

Local checks produced 14 PASS groups in the standalone suite on JDK 17. Gradle assembled both debug APKs, ran the API 35 Robolectric PreviewTest and completed lint with 0 errors and 53 warnings. PreviewTest uses simulated data and a seeded request. It opens a four-leg proposal through the confirmation dialog and verifies an empty paper ledger. Signed debug APK verified with apksigner. Authenticated data, external file handoff, hardware and emulator behavior are unverified. Next verify Android document export/import using a real provider, compare entitled Dhan responses with the field mappings and implement instrument-master preflight before broader paper automation. Keep live locked.

## Review-first Home dashboard

Home now ranks open paper baskets by review urgency, displays IST daily paper results and links to AI plan exchange and manual building. Review timing is advisory. The default interval is 60 minutes. Index quotes require Dhan access.

Local verification passed for debug APK assembly, Android test APK assembly, Robolectric API 35 rendering and navigation, and all 15 fixture groups including review triggers and day rollover. Lint reported 0 errors and 50 warnings. NormalHome and ReviewHome use fixture data. Device instrumentation, background notification delivery and authenticated Dhan quotes remain unverified for this change. Live execution stays disabled.

## Local monitoring, calendar and paper data

The foreground service reads an opt-in Android Keystore encrypted Dhan session, requests sticky recovery and respects explicit stop. Transient failures retry. HTTP 401/403 requires reconnecting. Home distinguishes chain snapshot age from timestamp-checked monitored leg quotes. Daily paper marks are retained on rollover. CSV, JSON and password-encrypted paper basket files are available through Android document intents. Archive restore is transactional into an empty ledger with open records paused.

Local Gradle debug and instrumentation assemblies passed. Robolectric API 35 passed rendering, calendar totals and navigation, restore rollback and paused restore, plus simulated offline, reconnect and access denial. All 16 JDK fixture groups passed including authenticated encryption tamper detection. Lint reported 0 errors and 54 warnings. APK signing is for debug testing. No KVM device or emulator is installed here. Android Keystore persistence, document providers, actual foreground service recovery, notifications under battery restrictions and Dhan access require device tests. No real orders were sent. No cloud service or live execution is enabled.

## Local settings, performance and account checks

The local paper build includes adaptive and fixed reviews, broker preference, read-only profile checks, entry limits, calendar filters, analytics, trade history, scheduled encrypted local copies and report exports. Analysis research and AI proposal history has a separate ZIP. Security and live order gates remain in force. Device monitoring can stop when Android limits data sync.

The API references consulted for profile requests were [Kite](https://kite.trade/docs/connect/v3/user/), [Upstox](https://upstox.com/developer/api-documentation/get-profile/), [FYERS](https://fyers.in/api-docs/v3/api/account/profile/), [Groww](https://groww.in/trade-api/docs/curl/user) and [Angel One SDK](https://github.com/angel-one/smartapi-python/blob/main/SmartApi/smartConnect.py). Profile checks use access tokens in HTTPS headers. The Angel SDK also accepts a refresh token parameter. The app does not send a refresh token in a URL. Compatibility is unverified. None of these profile checks constitutes an active execution connection.

Local Gradle debug and instrumentation APK assembly passed. API 35 Robolectric rendering, navigation, risk rejection, backup exclusion, session hint, time boundary and recovery assertions passed. All 19 JDK fixture groups passed including IV and delta timing, Excel XML checks, CSV date bounds, overnight P&L, fee reconciliation and archive authentication. Lint reported 0 errors and 58 warnings. APK signature matches the previous local debug build. KVM and the Android emulator are absent. No real account, live order or device test was run. Remaining checks include broker authorization, session expiry, actual Android file and notification providers, backup scheduling and power restrictions, offline recovery and manual inspection of PDF and workbook downloads. Automatic token renewal, live routing, broker-side protection and guaranteed unattended management are unavailable. No cloud deployment was made.

## Position tab

Renamed the visible Manager tab and related links to Position. Verified the Home shortcut, fourth navigation tab and screen heading with Robolectric API 35 and saved a fixture render. Both debug APK assemblies passed. Lint reported 0 errors and 58 warnings. Updated the device navigation test but did not run it locally. No change to execution or stored baskets.

## Interactive Position dashboard

Position now pins the local monitor and emergency stop above a scrollable daily result, basket filters and strategy cards. Review priority, freshness and risk values come from the existing paper ledger. Legs, Risk and History expand inline. Broker and journal tools remain accessible below the list.

The API 35 Robolectric test opened Position from Home and navigation, expanded a card, exercised the three sections, verified pause and resume in SQLite and checked the closed filter. Inspected the 412 dp overview and scrolled risk view and the 360 dp compact layout with fixture data. Both debug APK assemblies passed. Lint reported 0 errors and 58 warnings. No physical device or authenticated broker test was run. Live execution remains disabled.

## Position overview, review and detail

Position combines the portfolio with a conditional amber review prompt, recent activity and a five-tab basket detail view. The P&L dial uses zero at the midpoint and separate loss and profit scales. Scenarios uses saved spot and simulated premiums for expiry estimates. No order routing or trading rule changes.

The Android debug and instrumentation APKs built locally. The API 35 Robolectric test exercised review visibility, the review shortcut, basket selection, all five sections, back navigation, pause and resume, and closed-basket controls. Inspected fixture renders for the portfolio, alert and risk gauge. All 19 standalone fixture groups passed. Lint reported 0 errors and 57 warnings. No physical device, emulator instrumentation or authenticated broker test was run.

## Builder and Android file handoff

The Builder now displays a selected-expiry NIFTY chain, searchable templates, a custom entry point, and red/green payoff curves with modeled DTE P&L. The AI workflow attaches JSON to Android sharing, accepts a returned plan via the file picker or Android JSON sharing, and previews its rules before the existing ledger approval and paper deployment. Builder exports bind approval to the original legs, expiry, loss budget and fee. Calendar spreads appear as unavailable because the editor uses one basket expiry. The adjustment review uses the existing scenario comparison and validated management plan review.

This build also includes the self-hosted TradingView fill receiver and dark technicals view. The receiver was tested on loopback. Production TradingView delivery, external AI app attachment support, and authenticated Dhan sessions have not been verified. See receiver/README.md for setup.

## Home and Position update

Home removes redundant controls and strategy rows. Position shows the monitoring heartbeat, a basket-specific JSON export and import workflow, and a separate TradingView strategy and latest signal view. Approval still uses the existing immutable plan version and ledger validation. A matching, enabled Dhan session is resumed after approval if the service is down. Android foreground-service limitations still apply.

The receiver loopback test covers independent read/write credentials, bad and stale payloads, deduplication, ordering, long-to-flat changes and persistence. A production TradingView alert and authenticated Dhan session require deployment-specific credentials and were not exercised.

## V9.1 visual revision

The previous APK implemented the workflow with several controls still arranged in the older layout. V9.1 separates Build, Payoff and AI review visually, moves leg rows under the chain, folds the contract editor until needed, places Send to AI directly after the payoff controls, and breaks plan review into readable sections. Home and Position use clearer feed status cards. Preview tests render Android views with fixture data. These renders are the reference for the APK rather than the earlier concept art.

## V9.2 Builder and TradingView pairing

The Builder uses a compact contract header, hides the old tab bar, and pins the main Build and Payoff actions above global navigation. The strategies picker opens from the bottom. The TradingView screen imports phone-pairing.json or the earlier two-line pairing file. The relay still requires a reachable HTTPS endpoint controlled by the user. No live TradingView alert has been delivered in this workspace.

## Builder visual approval gate

Builder review and paper confirmation now use dedicated full-screen views and preserve ledger validation before any deployment. The review screen has working Assessment, Rules and Adjustments tabs. The capture test opens the template picker, switches plan tabs, approves the preview and confirms that opening paper preflight creates no basket. The output captures all six Builder states with test fixtures. The original early concept board is retained for visual comparison. No new APK is packaged before visual approval.

## AI Review import on local main

Local main was fast-forwarded from the older workspace UI to the published V9 application before the AI Review fix. This preserves the Builder, Dhan, position monitoring and prior handoff improvements. Android text shares, content attachments and file picker imports now use a common parser and router. Management plans use OptionEdge/2.0 identity/schema checks and dry-run ledger validation. Valid plans persist under the strategy ID and the selected review restores on app restart. Reopening a review revalidates its approval eligibility.

The Android unit test suite covers cold ACTION_SEND, warm ACTION_VIEW with a content URI, draft and active strategy lookup, identity mismatches, duplicate imports, an empty rules array, and restoring the review after activity recreation. APK, instrumentation APK, unit tests and lint built successfully. The engine suite and relay loopback suite passed. There was no attached Android device or installed emulator. The offline connected test command also stopped on a missing Android test-platform dependency. Live ChatGPT Android and Downloads testing and device screenshots remain unverified. The PNGs from this run are Robolectric renders.

## Market session guard

The shared execution boundary covers new V9 paper entries, existing-position marks and fills, automatic and manual exits, paper rolls, legacy snapshots and real sandbox submissions. The pure `Book.tick` remains usable by simulation and tests outside the app execution boundary. New entry fills use checked ask/bid and optional slippage. Ledger checks apply before committing fill state; market closure does not change stored balances, locks, positions or manual pauses. Slippage and fees are applied in the paper execution paths. Emergency stop persists independently and attempts cancellation of sandbox orders tracked by the app process.

The current tradable universe is NSE NIFTY derivatives. It combines the public NSE derivatives holiday calendar, HTTPS server time, current exchange status and actual option quote timestamps. The public API observed in development did not provide special-session windows, so the engine can model verified windows in tests but the production source blocks unverified windows. Production live order submission remains disabled. Live-style checks use a mock broker; real account reconciliation, live margin, and live partial fills were not exercised. A sandbox cancellation requires the retained authenticated sandbox session and is best effort.
