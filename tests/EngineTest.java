package com.optionedge.pro;

import java.io.*;
import org.json.*;

public class EngineTest {
  static void ok(boolean x) {
    if (!x) throw new AssertionError();
  }

  interface Task {
    void run() throws Exception;
  }

  static void reject(Task t) throws Exception {
    try {
      t.run();
      throw new AssertionError("Accepted invalid input");
    } catch (IllegalArgumentException | JSONException expected) {
    }
  }

  static JSONObject leg(String cp) throws Exception {
    return new JSONObject()
        .put("strike", 100)
        .put("type", cp)
        .put("quantity", 10)
        .put("side", "BUY");
  }

  static JSONObject quote(int t, double x, double c, double p) throws Exception {
    JSONObject oc =
        new JSONObject()
            .put(
                "100.000000",
                new JSONObject()
                    .put("ce", new JSONObject().put("last_price", c))
                    .put("pe", new JSONObject().put("last_price", p)));
    return Feed.parse(new JSONObject().put("last_price", x).put("oc", oc), "2030-10-10", t);
  }

  public static void main(String[] args) throws Exception {
    JSONObject chainHome = new JSONObject();
    for (int i = -1; i <= 1; i++) {
      JSONObject call = new JSONObject().put("oi", 20 + 10*i).put("previous_oi", 17)
          .put("last_price", 6 - i*2).put("implied_volatility", 18);
      JSONObject put = new JSONObject().put("oi", 30 - 10*i)
          .put("last_price", 5 + i*2).put("implied_volatility", 22);
      chainHome.put(Integer.toString(100+i*5),new JSONObject().put("ce",call).put("pe",put));
    }
    OptionSnapshot home = new OptionSnapshot(chainHome,101,"2030-10-10",10);
    ok(home.atm.k == 100 && home.straddle == 11 && home.iv == 20);
    ok(home.pcr == 1.5 && home.pain == 100 && home.support == 95 && home.resistance == 105);
    ok(home.atm.dc == 3 && Double.isNaN(home.atm.dp));
    chainHome.getJSONObject("100").getJSONObject("ce").put("token","NEVER_SHARE")
        .put("top_bid_price",5).put("top_ask_price",7).put("greeks",new JSONObject().put("delta",.52));
    JSONObject research=MarketResearch.market(home,chainHome);
    JSONObject ce=research.getJSONObject("contracts").getJSONObject("100CE");
    ok(ce.getDouble("spread")==2 && ce.getDouble("delta")==.52 && ce.getDouble("timeValue")==5);
    ok(!research.toString().contains("NEVER_SHARE") && research.isNull("putChange"));
    JSONObject export=StrategyResearch.request(research,null,2000,100,1,"Weekly","AI decides",11);
    JSONObject management=new JSONObject(java.nio.file.Files.readString(java.nio.file.Path.of("protocol/valid.json")))
        .put("snapshotId",export.getString("snapshotId")).put("strategyId",export.getString("id"))
        .put("requestId",export.getString("requestId")).put("createdAt",11);
    JSONObject proposal=new JSONObject().put("name","Long call").put("expiry",home.expiry)
        .put("reviewPolicy","After one hour").put("legs",new JSONArray().put(leg("CE"))).put("plan",management);
    JSONObject draft=StrategyResearch.draft(new JSONObject(export.toString()),proposal,12);
    ok(draft.getJSONArray("legs").getJSONObject(0).getDouble("premium")==6);
    StrategyResearch.unchanged(draft,draft,100,1);
    JSONObject edited=new JSONObject(draft.toString());
    edited.getJSONArray("legs").getJSONObject(0).put("quantity",20);
    reject(()->StrategyResearch.unchanged(draft,edited,100,1));
    reject(()->StrategyResearch.draft(export,new JSONObject(proposal.toString()).put("expiry","2030-10-12"),12));
    reject(()->StrategyResearch.draft(export,new JSONObject(proposal.toString()).put("legs",
        new JSONArray().put(leg("CE").put("strike",999))),12));
    reject(()->StrategyResearch.draft(export,proposal,1800012));
    management.put("snapshotId","mismatch");
    reject(()->StrategyResearch.draft(export,proposal,12));
    System.out.println("PASS research export allowlist, spread, Greeks, proposal binding, premiums and edit invalidation");
    JSONObject series=new JSONObject();
    for(int i=0;i<22;i++){
      series.append("timestamp",13500+i*300).append("open",100+i).append("close",101+i)
          .append("high",101+i).append("low",100+i);
    }
    JSONObject tech=MarketResearch.technicals(series,5,19900000);
    ok(tech.getDouble("close")==121 && tech.getDouble("EMA20")==111.5
        && tech.getDouble("RSI14")==100 && Math.abs(tech.getDouble("ATR14")-1)<.00001);
    series.getJSONArray("timestamp").put(21,45000);
    ok(MarketResearch.technicals(series,5,46000000).getDouble("close")==121);
    series.getJSONArray("timestamp").put(1,13500);
    reject(()->MarketResearch.technicals(series,5,19900000));
    JSONObject offline=MarketResearch.context((path,body)->{throw new IOException();},7300000);
    ok(offline.isNull("IndiaVIX") && offline.isNull("5m") && offline.isNull("15m"));
    System.out.println("PASS completed candle cutoff, EMA, RSI, ATR, duplicate rejection and offline context");
    chainHome.getJSONObject("100").getJSONObject("ce").remove("oi");
    chainHome.getJSONObject("100").getJSONObject("pe").put("last_price",0);
    OptionSnapshot partialHome = new OptionSnapshot(chainHome,101,"2030-10-10",10);
    ok(Double.isNaN(partialHome.pain) && Double.isNaN(partialHome.straddle) && Double.isNaN(partialHome.pcr));
    reject(() -> new OptionSnapshot(new JSONObject(),101,"2030-10-10",10));
    System.out.println("PASS Home ATM selection, premiums, IV, PCR, max pain, OI levels, OI changes and missing data");
    JSONObject req =
        new JSONObject()
            .put("id", "first")
            .put("expiry", "2030-10-10")
            .put("asOf", 1)
            .put("snapshotId", "A")
            .put("version", 0)
            .put("fee", 1)
            .put("maxCumulativeLoss", 60)
            .put("legs", new JSONArray().put(leg("CE").put("premium", 10)));
    JSONObject rule =
        new JSONObject()
            .put("when", "spotBelow")
            .put("level", 98)
            .put("maxDebit", 30)
            .put("legs", new JSONArray().put(leg("PE")));
    JSONObject plan =
        new JSONObject()
            .put("maxLoss", 60)
            .put("targetProfit", 90)
            .put("activation", 30)
            .put("drawdown", 15)
            .put("rules", new JSONArray().put(rule));
    JSONObject response = new JSONObject().put("snapshotId", "A").put("management", plan);
    JSONObject a = Book.approve(req, response, null, 2);
    JSONObject reviewState=new JSONObject(a.toString()).put("spot",100).put("net",12).put("last",10);
    ok(new PaperReview(reviewState,11,60).priority==0);
    JSONObject monitored=new JSONObject(reviewState.toString()).put("metricTime",10).put("metricVersion",reviewState.getInt("version")).put("deltaChange",0.2);
    ReviewPolicy dynamic=new ReviewPolicy(60,15,120,true,true,true,1);
    ok(new PaperReview(monitored,11,dynamic).due==900002);
    ok(new PaperReview(monitored,11,new ReviewPolicy(60,15,120,false,true,true,1)).due==3600002);
    monitored.put("deltaChange",0).put("ivChange",3);
    ok(new PaperReview(monitored,11,dynamic).due==1800002);
    System.out.println("PASS fixed versus adaptive IV and delta timing");
    ok(new PaperReview(reviewState,3600002,60).priority==2);
    reviewState.put("spot",98.2);
    ok(new PaperReview(reviewState,11,60).priority==3);
    ok(new PaperReview(reviewState,15011,60).priority==0);
    reviewState.put("net",-24);
    ok(new PaperReview(reviewState,11,60).priority==5);
    reviewState.put("paused",true);
    ok(new PaperReview(reviewState,11,60).priority==0);
    reviewState.put("paused",false).put("step",1).put("net",10);
    ok(new PaperReview(reviewState,11,60).priority==4);
    reviewState.put("planExpiresAt",100);
    ok(new PaperReview(reviewState,101,60).priority==6);
    long midnight=66600000L;
    java.util.List<JSONObject> one=java.util.Collections.singletonList(reviewState);
    ok(PaperReview.daily(one,midnight-1)==10);
    ok(Double.isNaN(PaperReview.daily(one,midnight)));
    PaperReview.recordDay(reviewState,midnight);
    reviewState.put("last",midnight).put("net",14);
    ok(PaperReview.daily(one,midnight)==4);
    PaperReview.recordDay(reviewState,midnight+1);
    reviewState.put("status","MANUAL").put("net",8);
    ok(PaperReview.daily(one,midnight+1)==-2);
    ok(PaperReview.daily(one,midnight+86400000)==0);
    System.out.println("PASS scheduled, paused, stale, proximity, loss, roll and expiry reviews plus IST day rollover");
    JSONObject request2 = new JSONObject(req.toString()).put("protocol", "OptionEdge/2.0")
        .put("requestId", "request-1");
    JSONObject good = new JSONObject(java.nio.file.Files.readString(
        java.nio.file.Path.of("protocol/valid.json")));
    JSONObject bad = new JSONObject(java.nio.file.Files.readString(
        java.nio.file.Path.of("protocol/invalid.json")));
    ok(Book.approve(request2, good, null, 2).getInt("version") == 1);
    reject(() -> Book.approve(request2, bad, null, 2));
    reject(() -> Book.approve(request2, response, null, 2));
    for (String field : new String[]{"requestId", "strategyId", "kind", "protocol", "fallback"})
      reject(() -> Book.approve(request2, new JSONObject(good.toString()).put(field, "wrong"), null, 2));
    good.put("expiresAt", 10).put("rules", new JSONArray().put(rule));
    JSONObject active = Book.approve(request2, good, null, 2);
    reject(() -> Book.approve(request2, good, null, 10));
    ok(Book.tick(active, quote(10, 95, 7, 10), 10, false).getInt("step") == 0);
    ok(Book.tick(active, quote(10, 95, 2, 10), 10, false).getString("status").equals("EXIT_LOSS"));
    System.out.println("PASS V2 fixtures, identity, downgrade rejection, expiry and protective exit");
    ok(ExpiryRisk.describe(a).contains("₹102") && ExpiryRisk.describe(a).contains("110.20"));
    JSONObject shortCall = leg("CE").put("side", "SELL").put("premium", 10);
    JSONObject naked = new JSONObject(req.toString()).put("legs", new JSONArray().put(shortCall));
    reject(() -> Book.approve(naked, response, null, 2));
    JSONObject spread = new JSONObject(naked.toString());
    spread.getJSONArray("legs").put(leg("CE").put("strike", 120).put("premium", 3));
    String risk = ExpiryRisk.describe(Book.approve(spread, response, null, 2));
    ok(risk.contains("₹134") && risk.contains("106.60"));
    JSONObject unsafe = new JSONObject(response.toString());
    unsafe.getJSONObject("management").getJSONArray("rules").getJSONObject(0)
        .put("legs", new JSONArray().put(leg("CE").put("side", "SELL")));
    reject(() -> Book.approve(req, unsafe, null, 2));
    reject(() -> Book.approve(req, new JSONObject(response.toString()).put("action", "BUY"), null, 2));
    ok(ExpiryRisk.beforeClose("1970-01-01", 35999999));
    ok(!ExpiryRisk.beforeClose("1970-01-01", 36000000));
    ok(!ExpiryRisk.beforeClose("2030-02-30", 0));
    System.out.println("PASS expiry cutoff, bounded spread, fees, breakevens, naked entry/roll and unknown action rejection");
    reject(() -> Book.approve(req, response, null, 1900000));
    reject(
        () ->
            Book.approve(req, new JSONObject(response.toString()).put("snapshotId", "B"), null, 2));
    reject(() -> Book.tick(a, quote(10, 95, 7, 10), 16000, false));
    reject(() -> Book.tick(a, quote(10, 95, 0, 10), 10, false));
    ok(Book.tick(a, quote(10, 95, 7, 12), 10, false).getInt("step") == 0);
    JSONObject rolled = Book.tick(a, quote(10, 95, 7, 10), 10, false);
    ok(
        rolled.getInt("step") == 1
            && rolled.getDouble("realized") == -30
            && rolled.getDouble("net") == -34);
    reject(() -> Book.tick(rolled, quote(10, 95, 7, 10), 11, false));
    File file = File.createTempFile("basket", "json");
    java.nio.file.Files.writeString(file.toPath(), rolled.toString());
    JSONObject restart = new JSONObject(java.nio.file.Files.readString(file.toPath()));
    file.delete();
    JSONObject updated = new JSONObject(restart.toString()).put("snapshotId", "B");
    plan.put("rules", new JSONArray()).put("maxLoss", 61);
    response.put("snapshotId", "B");
    reject(() -> Book.approve(updated, response, restart, 12));
    plan.put("maxLoss", 55);
    JSONObject v2 = Book.approve(updated, response, restart, 12);
    ok(
        v2.getJSONArray("events").length() == 1
            && v2.getJSONArray("versions").length() == 2
            && v2.getDouble("realized") == -30
            && v2.getDouble("maxCumulativeLoss") == 60);
    reject(() -> Book.approve(updated, response, v2, 13));
    JSONObject recovered = Book.tick(v2, quote(20, 90, 5, 17), 20, false);
    ok(recovered.getDouble("peak") == 36);
    ok(
        Book.tick(recovered, quote(21, 95, 7, 15), 21, false)
            .getString("status")
            .equals("EXIT_TRAILING"));
    ok(Book.tick(v2, quote(22, 110, 20, 1), 22, false).getString("status").equals("EXIT_LOSS"));
    ok(Book.tick(a, quote(20, 125, 26, 1), 20, false).getString("status").equals("EXIT_TARGET"));
    ok(Book.tick(a, quote(20, 100, 10, 10), 20, true).getString("status").equals("MANUAL"));
    System.out.println(
        "PASS plan import, restart, replacement, roll, debit, cost, recovery, reversal, exits,"
            + " stale and duplicate snapshots");
    ok(Book.sum(.1, .2, -.3) == 0 && Book.times(.07, 100) == 7);
    String grid = Scenario.compare(Book.tick(a, quote(8, 100, 10, 10), 8, false), .18, 7, -.2);
    ok(grid.contains("Spot -0.25%") && grid.contains("Spot +3.00%") && grid.contains("IV -10 pp"));
    System.out.println("PASS decimal arithmetic, percentage point IV and spot grid");
    JSONArray calls = a.getJSONArray("legs");
    ok(Scenario.pnl(calls, 120, .2, 0, 0) == 100 && Scenario.pnl(calls, 80, .2, 0, 0) == -100);
    ok(Scenario.pnl(calls, 100, .4, 30, 0) > Scenario.pnl(calls, 100, .2, 30, 0));
    ok(Scenario.bs(80, 100, .2, 0, 0, 1) == 20);
    ok(
        Scenario.compare(Book.tick(a, quote(8, 100, 10, 10), 8, false), .18, 7, -.2)
            .contains("roll now"));
    reject(() -> Scenario.pnl(calls, 100, 0, 7, 0));
    System.out.println(
        "PASS bull, bear, sideways, expiry, gap, skew, volatility and combined roll comparison");
    JSONObject chain =
        new JSONObject()
            .put("95", new JSONObject().put("pe", new JSONObject().put("oi", 800)))
            .put("105", new JSONObject().put("ce", new JSONObject().put("oi", 400)));
    JSONObject levels = Scenario.structure(chain, 100);
    ok(
        levels.getDouble("pcr") == 2
            && levels.getDouble("putWall") == 95
            && levels.getDouble("callWall") == 105);
    ok(
        Scenario.compare(
                new JSONObject().put("structure", levels).put("legs", calls).put("spot", 100),
                .2,
                5,
                -.1)
            .contains("callWall"));
    System.out.println("PASS OI structure, PCR and breach simulation");
    JSONObject ladder =
        new JSONObject()
            .put("maxLoss", 60)
            .put("targetProfit", 200)
            .put(
                "locks",
                new JSONArray()
                    .put(new JSONObject().put("at", 50).put("protect", 30))
                    .put(new JSONObject().put("at", 100).put("protect", 85)));
    ok(Book.decision(ladder, 101, 101, 0) == ManagementRisk.Action.HOLD);
    ok(Book.decision(ladder, 85, 101, 0) == ManagementRisk.Action.EXIT_TRAILING);
    ok(Book.decision(ladder, 90, 101, 0) == ManagementRisk.Action.HOLD);
    ok(Book.floor(ladder, 60) == 30);
    ladder.getJSONArray("locks").getJSONObject(1).put("protect", 105);
    reject(() -> Book.floor(ladder, 200));
    System.out.println("PASS profit locks, ratchet and invalid floors");
    long now = java.time.Instant.parse("2026-11-13T09:59:59Z").toEpochMilli();
    JSONObject source = quote(1, 101, 99, 50).put("time", now);
    JSONObject ids = new JSONObject().put("100CE", 42).put("100PE", 43);
    JSONObject rows =
        new JSONObject()
            .put(
                "42",
                new JSONObject()
                    .put("last_price", 12)
                    .put("depth", new JSONObject("{\"buy\":[{\"price\":11,\"quantity\":10}],\"sell\":[{\"price\":13,\"quantity\":10}]}"))
                    .put("last_trade_time", "13/11/2026 15:29:59"))
            .put(
                "43",
                new JSONObject()
                    .put("last_price", 40)
                    .put("last_trade_time", "13/11/2026 15:29:43"));
    JSONObject verified = Feed.verified(source, ids, rows, now);
    ok(verified.getDouble("100CE") == 12 && !verified.has("100PE"));
    JSONObject rollQuote = new JSONObject(verified.toString()).put("spot", 95).put("100PE", 9);
    rollQuote.getJSONObject("times").put("100PE", now);
    rollQuote.getJSONObject("depth").put("100PE", new JSONObject(
        "{\"bid\":{\"price\":8,\"quantity\":10},\"ask\":{\"price\":10,\"quantity\":10}}"));
    JSONObject depthRoll = Book.tick(a, rollQuote, now, false);
    ok(depthRoll.getInt("step") == 1 && depthRoll.getDouble("net") == -14);
    ok(depthRoll.getDouble("realized") == 10 && depthRoll.getDouble("costs") == 3);
    JSONObject current = Book.tick(a, verified, now, false);
    ok(current.getDouble("net") == 8);
    JSONArray buys = new JSONArray().put(leg("CE"));
    ok(Book.value(buys, verified, true) == 130);
    buys.put(leg("CE"));
    reject(() -> Book.value(buys, verified, true));
    JSONObject crossed = new JSONObject(rows.toString());
    crossed.getJSONObject("42").getJSONObject("depth").getJSONArray("buy")
        .getJSONObject(0).put("price", 14);
    ok(!Feed.verified(source, ids, crossed, now).has("100CE"));
    System.out.println("PASS bid liquidation, ask entry, aggregate depth cap and crossed market rejection");
    reject(() -> Book.tick(a, Feed.verified(source, ids, rows, now - 1000), now, false));
    reject(() -> Book.tick(a, Feed.verified(source, ids, rows, now + 16000), now + 16000, false));
    JSONArray batch = Orders.batch(current, "demo");
    ok(batch.toString().equals(Orders.batch(current.put("version", 7), "demo").toString()));
    JSONObject[] pending = {null};
    int[] posts = {0};
    Orders.Dhan simulated =
        new Orders.Dhan(
            (path, payload) -> {
              if (path.startsWith("orders/external/")) return pending[0];
              if ("margincalculator".equals(path)) {
                ok(
                    payload.getString("securityId").equals("42")
                        && payload.getDouble("price") == 10);
                return new JSONObject().put("totalMargin", 100);
              }
              if ("fundlimit".equals(path)) return new JSONObject().put("availabelBalance", 101);
              ok("orders".equals(path));
              posts[0]++;
              pending[0] =
                  new JSONObject(payload.toString())
                      .put("orderId", "server123")
                      .put("orderStatus", "PART_TRADED")
                      .put("filledQty", 5);
              return pending[0];
            });
    Mock journal = new Mock();
    ok(Orders.progress(batch, journal, simulated).contains("SUBMITTED"));
    ok(Orders.progress(batch, journal, simulated).contains("PARTIAL"));
    pending[0].put("orderStatus", "TRADED").put("filledQty", 10);
    ok(Orders.progress(batch, journal, simulated).contains("reconciled") && posts[0] == 1);
    System.out.println(
        "PASS Dhan time parsing, stale and future trade rejection, sandbox payload and"
            + " reconciliation");
    Mock broker = new Mock();
    JSONObject o =
        new JSONObject()
            .put("correlationId", "order1")
            .put("quantity", 10)
            .put("securityId", "13")
            .put("transactionType", "BUY")
            .put("exchangeSegment", "NSE_FNO")
            .put("productType", "INTRADAY")
            .put("dhanClientId", "mock");
    reject(() -> Orders.advance(o, broker, broker));
    broker.cash = 100;
    ok(Orders.advance(o, broker, broker).equals("RECONCILE"));
    ok(Orders.advance(o, broker, broker).equals("RECONCILE") && broker.count == 1);
    broker.row = new JSONObject(o.toString()).put("filledQty", 4).put("orderStatus", "PENDING");
    ok(Orders.advance(o, broker, broker).equals("PARTIAL"));
    broker.row.put("orderStatus", "CANCELLED");
    ok(Orders.advance(o, broker, broker).equals("PARTIAL_STOPPED"));
    broker.row.put("orderStatus", "TRADED").put("filledQty", 10);
    ok(Orders.advance(o, broker, broker).equals("FILLED") && broker.count == 1);
    System.out.println(
        "PASS mock margin, network timeout, duplicate suppression, partial fills and"
            + " reconciliation");
  }

  static class Mock implements Orders.Broker, Orders.Journal {
    JSONObject row;
    int count, cash;
    boolean reserved;

    public double margin(JSONObject o) {
      return 100;
    }

    public double available() {
      return cash;
    }

    public String place(JSONObject o) throws Exception {
      count++;
      throw new IOException("timeout after accept");
    }

    public JSONObject find(String id) {
      return row;
    }

    public boolean reserve(String id, String o) {
      if (reserved) return false;
      reserved = true;
      return true;
    }

    public void update(String id, String s, int filled) {}
  }
}
