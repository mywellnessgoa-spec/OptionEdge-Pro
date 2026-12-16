package com.optionedge.pro;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import java.util.*;
import org.json.*;

final class Ledger extends SQLiteOpenHelper {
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
    save(next);
    return next;
  }
}
