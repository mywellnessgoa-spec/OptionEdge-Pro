package com.optionedge.pro;

import android.app.*;
import android.os.*;
import org.json.*;

/** Run twice from adb so the second pass reads a newly started app process. */
public class RecoveryTest extends Instrumentation {
  private String phase;

  private static JSONObject executable(long time,double bid,double ask) throws Exception {
    return new JSONObject().put("expiry","2099-12-31").put("time",time)
        .put("spot",25100).put("25000CE",bid)
        .put("ids",new JSONObject().put("25000CE",12))
        .put("times",new JSONObject().put("25000CE",time))
        .put("depth",new JSONObject().put("25000CE",new JSONObject()
            .put("bid",new JSONObject().put("price",bid).put("quantity",20))
            .put("ask",new JSONObject().put("price",ask).put("quantity",20))));
  }

  @Override
  public void onCreate(Bundle args) {
    phase = args.getString("phase");
    start();
  }

  @Override
  public void onStart() {
    Bundle out = new Bundle();
    try {
      MarketSessionManager sessions=new MarketSessionManager(new MarketSessionManager.Clock(){
        public long wall(){return System.currentTimeMillis();}
        public long elapsed(){return SystemClock.elapsedRealtime();}
      },(exchange,date)->new MarketSessionManager.Day(false,true,0,1440));
      sessions.verify(System.currentTimeMillis(),ExecutionGuard.NSE,true);
      Ledger db=new Ledger(getTargetContext(),new ExecutionGuard(sessions,
          (id,expiry,key)->10,(time,id,mode,action,status,quote,reason)->{}));
      long now = System.currentTimeMillis();
      if ("write".equals(phase)) {
        JSONObject leg =
            new JSONObject()
                .put("strike", 25000)
                .put("premium", 100)
                .put("quantity", 10)
                .put("type", "CE")
                .put("side", "BUY");
        JSONObject req =
            new JSONObject()
                .put("version", 0)
                .put("snapshotId", "test")
                .put("asOf", now)
                .put("maxCumulativeLoss", 1500)
                .put("fee", 1)
                .put("expiry", "2099-12-31")
                .put("legs", new JSONArray().put(leg));
        JSONObject p =
            new JSONObject()
                .put("snapshotId", "test")
                .put(
                    "management",
                    new JSONObject()
                        .put("maxLoss", 900)
                        .put("targetProfit", 500)
                        .put("activation", 200)
                        .put("drawdown", 100)
                        .put("rules", new JSONArray()));
        JSONObject a = db.deploy(req.put("id", "basket-A"), p, executable(now,100,100));
        db.deploy(req.put("id", "basket-B"), p, executable(now,100,100));
        Book.check(db.reserve("test-order", "fixture"), "Reserve failed");
        db.update("test-order", "PARTIAL", 3);
        db.pause("basket-B", true);
        try {
          Feed.load(
              (path, body) -> {
                throw new java.io.IOException("offline");
              },
              "2099-12-31",
              db.list());
          throw new AssertionError("offline accepted");
        } catch (java.io.IOException expected) {
          Book.check(db.read("basket-A").getLong("last") == 0, "Mutated offline");
        }
        java.text.SimpleDateFormat f =
            new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", java.util.Locale.US);
        f.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Kolkata"));
        JSONObject q =
            Feed.load(
                (path, body) -> {
                  if (path.equals("optionchain")) {
                    JSONObject contract =
                        new JSONObject().put("security_id", 12).put("last_price", 129);
                    return new JSONObject()
                        .put("last_price", 25200)
                        .put(
                            "oc",
                            new JSONObject()
                                .put("25000.000000", new JSONObject().put("ce", contract)));
                  }
                  Book.check(
                      path.equals("marketfeed/quote")
                          && body.getJSONArray("NSE_FNO").getInt(0) == 12,
                      "Quote request");
                  JSONObject quote =
                      new JSONObject()
                          .put("last_price", 130)
                          .put("depth", new JSONObject("{\"buy\":[{\"price\":130,\"quantity\":10}],\"sell\":[{\"price\":132,\"quantity\":10}]}"))
                    .put("last_trade_time", f.format(new java.util.Date()));
                  return new JSONObject().put("NSE_FNO", new JSONObject().put("12", quote));
                },
                "2099-12-31",
                db.list());
        db.tick(a, q, false);
        try {
          db.tick(a, q, false);
          throw new AssertionError("replayed");
        } catch (IllegalArgumentException expected) {
        }
      } else {
        Book.check(!db.reserve("test-order", "fixture"), "Duplicate after restart");
        JSONObject a = db.read("basket-A");
        Book.check(
            a.getDouble("peak") == 298 && db.read("basket-B").getBoolean("paused"), "lost state");
        JSONObject q=executable(now,115,116);
        try {
          db.tick(db.read("basket-B"), q, false);
          throw new AssertionError("paused tick");
        } catch (IllegalArgumentException expected) {
        }
        sessions.verify(System.currentTimeMillis(),ExecutionGuard.NSE,false);
        try{
          db.tick(a,q,false);
          throw new AssertionError("Closed market allowed a paper trailing exit");
        }catch(ExecutionGuard.Rejected expected){
          Book.check(expected.code==ExecutionGuard.Code.MARKET_CLOSED,"Unexpected session rejection");
        }
        Book.check(a.toString().equals(db.read("basket-A").toString()),"Closed session mutated the basket");
        sessions.verify(System.currentTimeMillis(),ExecutionGuard.NSE,true);
        Book.check(
            "EXIT_TRAILING".equals(db.tick(a, q, false).getString("status")),
            "Missing trailing exit");
      }
      out.putString("recovery", "PASS-" + phase);
      finish(Activity.RESULT_OK, out);
    } catch (Throwable e) {
      out.putString("error", android.util.Log.getStackTraceString(e));
      finish(Activity.RESULT_CANCELED, out);
    }
  }
}
