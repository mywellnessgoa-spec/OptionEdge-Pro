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
