package com.optionedge.pro;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import java.util.*;
import org.json.*;

final class Ledger extends SQLiteOpenHelper implements Orders.Journal {
  private static Ledger instance;

  static synchronized Ledger get(Context c) {
    if (instance == null) instance = new Ledger(c.getApplicationContext());
    return instance;
  }

  private final Context context;
  private final ExecutionGuard execution;

  private Ledger(Context c) { this(c,MarketExecution.guard(c)); }

  Ledger(Context c,ExecutionGuard execution) {
    super(c, "management.db", null, 1);
    context = c;
    this.execution=execution;
  }

  public void onCreate(SQLiteDatabase db) {
    db.execSQL("CREATE TABLE baskets(id TEXT PRIMARY KEY, state TEXT NOT NULL)");
  }

  public void onOpen(SQLiteDatabase db) {
    super.onOpen(db);
    db.execSQL(
        "CREATE TABLE IF NOT EXISTS orders(id TEXT PRIMARY KEY,payload TEXT,state TEXT,filled"
            + " INTEGER)");
  }

  public synchronized boolean reserve(String id, String payload) {
    SQLiteDatabase db = getWritableDatabase();
    try (Cursor c = db.rawQuery("SELECT payload FROM orders WHERE id=?", new String[] {id})) {
      if (c.moveToFirst()) {
        Book.check(payload.equals(c.getString(0)), "Correlation ID reused for different order");
        return false;
      }
    }
    db.execSQL("INSERT INTO orders VALUES(?,?,'RESERVED',0)", new Object[] {id, payload});
    return true;
  }

  public synchronized void update(String id, String status, int filled) {
    ContentValues values = new ContentValues();
    values.put("state", status);
    values.put("filled", filled);
    Book.check(
        getWritableDatabase()
                .update(
                    "orders",
                    values,
                    "id=? AND filled<=? AND (state NOT IN ('FILLED','STOPPED','PARTIAL_STOPPED') OR"
                        + " state=?)",
                    new String[] {id, Integer.toString(filled), status})
            == 1,
        "Regressive broker state");
  }

  public void onUpgrade(SQLiteDatabase db, int a, int b) {
    throw new IllegalStateException("Unsupported migration");
  }

  synchronized List<JSONObject> list() throws JSONException {
    List<JSONObject> all = new ArrayList<>();
    try (Cursor c =
        getReadableDatabase().rawQuery("SELECT state FROM baskets ORDER BY rowid DESC", null)) {
      while (c.moveToNext()) all.add(new JSONObject(c.getString(0)));
    }
    return all;
  }

  synchronized JSONObject read(String id) throws JSONException {
    try (Cursor c =
        getReadableDatabase().rawQuery("SELECT state FROM baskets WHERE id=?", new String[] {id})) {
      return c.moveToFirst() ? new JSONObject(c.getString(0)) : null;
    }
  }

  private void save(JSONObject s) throws JSONException {
    getWritableDatabase()
        .execSQL(
            "INSERT OR REPLACE INTO baskets VALUES(?,?)",
            new Object[] {s.getString("id"), s.toString()});
  }

  synchronized JSONObject approve(JSONObject req, JSONObject res, boolean commit)
      throws JSONException {
    return approve(req,res,commit,null);
  }

  synchronized JSONObject deploy(JSONObject req,JSONObject res,JSONObject quotes) throws JSONException {
    return approve(req,res,true,quotes);
  }

  private JSONObject approve(JSONObject req,JSONObject res,boolean commit,JSONObject quotes)
      throws JSONException {
    JSONObject old=read(req.getString("id"));
    JSONObject s = Book.approve(req, res, old, System.currentTimeMillis());
    int used = 0;
    JSONArray history = s.getJSONArray("events");
    for (int i = 0; i < history.length(); i++)
      if ("ROLL".equals(history.getJSONObject(i).optString("action"))) used++;
    int planned = s.getJSONObject("plan").getJSONArray("rules").length();
    double cap = PreferencesPanel.limit(context, "adjustments", Double.POSITIVE_INFINITY);
    Book.check(planned == 0 || planned + used <= cap, "Adjustment limit exceeded");
    if (s.getInt("version") == 1) {
      List<JSONObject> states = list();
      double loss = s.getJSONObject("plan").getDouble("maxLoss");
      Book.check(
          loss <= PreferencesPanel.limit(context, "basket", Double.POSITIVE_INFINITY),
          "Basket risk limit exceeded");
      for (JSONObject prior : states)
        if ("OPEN".equals(prior.optString("status")))
          loss = Book.sum(loss, prior.getJSONObject("plan").getDouble("maxLoss"));
      Book.check(
          loss <= PreferencesPanel.limit(context, "total", Double.POSITIVE_INFINITY),
          "Combined loss budgets exceeded");
      double daily = PreferencesPanel.limit(context, "daily", Double.POSITIVE_INFINITY);
      if (ManagementRisk.finite(daily)) {
        long now = System.currentTimeMillis();
        for (JSONObject prior : states)
          if ("OPEN".equals(prior.optString("status"))) {
            long age = now - prior.optLong("last");
            Book.check(age >= 0 && age <= 15000, "Fresh marks required for the daily entry limit");
          }
        Book.check(
            PaperReview.daily(states, now) > -daily,
            "Daily loss limit reached or incomplete marks");
      }
    }
    if(commit&&old==null){
      ExecutionGuard guard=execution;
      JSONArray legs=s.getJSONArray("legs");
      long now=guard.require(req,quotes,legs,"PAPER","ENTRY",MarketExecution.stopped(context),true,true);
      JSONObject verified=executionQuotes(quotes);
      Book.value(legs,verified,true);
      double carry=-Book.times(s.getDouble("fee"),2*legs.length());
      boolean within=ExpiryRisk.maxLoss(legs,carry)<=s.getDouble("maxCumulativeLoss");
      guard.require(req,verified,legs,"PAPER","ENTRY",MarketExecution.stopped(context),within,true);
      s.put("quotes",verified).put("entryFillAt",now);
    }
    if (commit) save(s);
    return s;
  }

  synchronized void pauseAll() throws JSONException {
    SQLiteDatabase db = getWritableDatabase();
    db.beginTransaction();
    try {
      for (JSONObject s : list())
        if ("OPEN".equals(s.getString("status"))) pause(s.getString("id"), true);
      db.setTransactionSuccessful();
    } finally {
      db.endTransaction();
    }
  }

  synchronized void pause(String id, boolean pause) throws JSONException {
    JSONObject s = read(id);
    s.put("paused", pause).put("changed", System.currentTimeMillis());
    save(s);
  }

  private JSONObject executionQuotes(JSONObject quotes) throws JSONException {
    double slippage=PreferencesPanel.limit(context,"slippage",0);
    return new JSONObject(quotes.toString()).put("executionVerified",true).put("slippage",slippage);
  }

  synchronized JSONObject tick(JSONObject prior, JSONObject q, boolean close) throws JSONException {
    JSONObject s = read(prior.getString("id"));
    Book.check(
        (close || !s.optBoolean("paused"))
            && s.getInt("version") == prior.getInt("version")
            && s.optLong("changed") == prior.optLong("changed")
            && s.getInt("step") == prior.getInt("step"),
        "Basket changed");
    ExecutionGuard guard=execution;
    String requested=close?"MANUAL_CLOSE":"MONITOR";
    guard.require(s,q,s.getJSONArray("legs"),"PAPER",requested,
        !close&&MarketExecution.stopped(context),true,true);
    if(!close&&System.currentTimeMillis()>=s.optLong("planExpiresAt",Long.MAX_VALUE))
      guard.reject(ExecutionGuard.Code.PLAN_EXPIRED,"AI plan expired. Review the plan before resuming.",s,q,"PAPER",requested);
    JSONObject quotes=executionQuotes(q);
    JSONObject next = Book.tick(s, quotes, System.currentTimeMillis(), close,
        nextLegs->guard.require(s,quotes,nextLegs,"PAPER","ADJUSTMENT",MarketExecution.stopped(context),true,true));
    if(next.has("executionRejected")){
      next.remove("executionRejected");
      try{guard.reject(ExecutionGuard.Code.RISK_LIMIT_EXCEEDED,next.optString("notice"),s,q,"PAPER","ADJUSTMENT");}
      catch(ExecutionGuard.Rejected recorded){}
    }
    if(next.getJSONArray("events").length()>s.getJSONArray("events").length()){
      String action=next.getJSONArray("events").getJSONObject(s.getJSONArray("events").length()).optString("action",requested);
      guard.require(s,q,s.getJSONArray("legs"),"PAPER",action,
          !close&&MarketExecution.stopped(context),true,true);
    }
    try {
      PaperArchive.record(s, next);
      ReviewPolicy.observe(next, q);
      if (s.optLong("last") > 0
          && PaperReview.day(s.getLong("last")) != PaperReview.day(next.getLong("last")))
        next.put("dailyMarks", PaperArchive.marks(s));
      if (next.getJSONArray("events").length() > s.getJSONArray("events").length()) {
        JSONObject action =
            next.getJSONArray("events").getJSONObject(s.getJSONArray("events").length());
        action
            .put("contractMetrics", q.optJSONObject("contractMetrics"))
            .put("structure", q.optJSONObject("structure"));
      }
      if ("OPEN".equals(next.getString("status"))) {
        PaperReview review =
            new PaperReview(next, System.currentTimeMillis(), LocalSession.policy(context));
        String code = next.getInt("version") + "-" + review.priority;
        if (review.priority > 0 && !code.equals(s.optString("reviewCode"))) {
          JSONArray history = next.optJSONArray("reviewHistory");
          if (history == null) history = new JSONArray();
          if (history.length() >= 200) history.remove(0);
          history.put(
              new JSONObject()
                  .put("time", next.getLong("last"))
                  .put("reason", review.reason)
                  .put("version", next.getInt("version")));
          next.put("reviewHistory", history);
        }
        next.put("reviewCode", code);
      }
    } catch (JSONException | RuntimeException unavailable) {
      next.put("statisticsIncomplete", true);
    }
    save(next);
    return next;
  }

  synchronized void restore(JSONArray rows) throws JSONException {
    SQLiteDatabase db = getWritableDatabase();
    db.beginTransaction();
    try {
      Book.check(list().isEmpty(), "Restore requires an empty paper ledger");
      for (int i = 0; i < rows.length(); i++) {
        JSONObject state = rows.getJSONObject(i);
        String id = state.getString("id");
        Book.check(id.length() >= 6 && read(id) == null, "Invalid or duplicate basket");
        Book.check(
            Arrays.asList(
                    "OPEN",
                    "MANUAL",
                    "EXIT_LOSS",
                    "EXIT_TARGET",
                    "EXIT_TRAILING",
                    "EXIT_COST_GUARD")
                .contains(state.getString("status")),
            "Invalid status");
        Book.check(
            state.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length < 1000000,
            "Basket too large");
        state.getJSONArray("events");
        state.getJSONArray("legs");
        state.getJSONObject("plan");
        PaperReview.approved(state, state.getInt("version"));
        if ("OPEN".equals(state.getString("status"))) {
          state.put("paused", true).put("changed", System.currentTimeMillis());
          new PaperReview(state, System.currentTimeMillis(), 60);
        }
        save(state);
      }
      PaperArchive.days(list());
      db.setTransactionSuccessful();
    } finally {
      db.endTransaction();
    }
  }
}
