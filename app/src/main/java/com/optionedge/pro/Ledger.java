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

  private Ledger(Context c) {
    super(c, "management.db", null, 1);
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
    JSONObject s = Book.approve(req, res, read(req.getString("id")), System.currentTimeMillis());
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

  synchronized JSONObject tick(JSONObject prior, JSONObject q, boolean close) throws JSONException {
    JSONObject s = read(prior.getString("id"));
    Book.check(
        (close || !s.optBoolean("paused"))
            && s.getInt("version") == prior.getInt("version")
            && s.optLong("changed") == prior.optLong("changed")
            && s.getInt("step") == prior.getInt("step"),
        "Basket changed");
    JSONObject next = Book.tick(s, q, System.currentTimeMillis(), close);
    if(s.optLong("last")>0 && PaperReview.day(s.getLong("last"))!=PaperReview.day(next.getLong("last")))
      next.put("dailyMarks",PaperArchive.marks(s));
    save(next);
    return next;
  }

  synchronized void restore(JSONArray rows)throws JSONException {
    SQLiteDatabase db=getWritableDatabase();
    db.beginTransaction();
    try{
      Book.check(list().isEmpty(),"Restore requires an empty paper ledger");
      for(int i=0;i<rows.length();i++){
        JSONObject state=rows.getJSONObject(i);
        String id=state.getString("id");
        Book.check(id.length()>=6 && read(id)==null,"Invalid or duplicate basket");
        Book.check(Arrays.asList("OPEN","MANUAL","EXIT_LOSS","EXIT_TARGET","EXIT_TRAILING","EXIT_COST_GUARD").contains(state.getString("status")),"Invalid status");
        Book.check(state.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length<1000000,"Basket too large");
        state.getJSONArray("events");state.getJSONArray("legs");state.getJSONObject("plan");
        PaperReview.approved(state,state.getInt("version"));
        if("OPEN".equals(state.getString("status"))){
          state.put("paused",true).put("changed",System.currentTimeMillis());
          new PaperReview(state,System.currentTimeMillis(),60);
        }
        save(state);
      }
      PaperArchive.days(list());
      db.setTransactionSuccessful();
    }finally{db.endTransaction();}
  }
}
