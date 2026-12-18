package com.optionedge.pro;

import android.content.SharedPreferences;
import org.json.JSONObject;

final class AiReviewRepository {
  private static final String PREFIX = "validated-review-";
  private static final String SELECTED = "selected-ai-review";
  private final SharedPreferences storage;
  private final Ledger ledger;

  AiReviewRepository(SharedPreferences storage, Ledger ledger) {
    this.storage = storage;
    this.ledger = ledger;
  }

  static final class Review {
    final JSONObject request, plan, preview;
    final boolean duplicate;
    Review(JSONObject request, JSONObject plan, JSONObject preview, boolean duplicate) {
      this.request = request;
      this.plan = plan;
      this.preview = preview;
      this.duplicate = duplicate;
    }
    String strategyId() { return request.optString("id"); }
    String snapshotKey() { return "request-" + request.optString("snapshotId"); }
  }

  Review importPlan(JSONObject plan, String expectedBasket) throws Exception {
    Book.check("OptionEdge/2.0".equals(plan.optString("protocol")), "Expected protocol OptionEdge/2.0");
    Book.check("STRATEGY_MANAGEMENT".equals(plan.optString("kind")), "Expected kind STRATEGY_MANAGEMENT");
    String snapshot = plan.getString("snapshotId");
    String raw = storage.getString("request-" + snapshot, "");
    Book.check(!raw.isEmpty(), "No saved request matches snapshotId " + snapshot);
    JSONObject request = new JSONObject(raw);
    String id = request.getString("id");
    Book.check(id.equals(plan.getString("strategyId")), "strategyId does not match the saved strategy");
    Book.check(request.getString("requestId").equals(plan.getString("requestId")),
        "requestId does not match the saved request");
    Book.check(request.getString("snapshotId").equals(snapshot), "snapshotId does not match the saved request");
    Book.check(expectedBasket.isEmpty() || (expectedBasket.equals(id) && request.getInt("version") > 0),
        "Plan belongs to a different basket");
    JSONObject preview = ledger.approve(request, plan, false);
    String key = PREFIX + id;
    String old = storage.getString(key, "");
    boolean duplicate = false;
    if (!old.isEmpty()) {
      JSONObject previous = new JSONObject(old).getJSONObject("plan");
      if (previous.getString("planId").equals(plan.getString("planId"))) {
        Book.check(previous.toString().equals(plan.toString()), "The same planId contains changed content");
        duplicate = true;
      }
    }
    JSONObject stored = new JSONObject().put("request", request).put("plan", plan).put("preview", preview);
    Book.check(storage.edit().putString(key, stored.toString()).putString(SELECTED, id).commit(),
        "Could not save the imported AI review");
    return new Review(request, plan, preview, duplicate);
  }

  Review load(String id) throws Exception {
    String raw=storage.getString(PREFIX+id,"");
    if(raw.isEmpty())return null;
    JSONObject stored=new JSONObject(raw);
    return new Review(stored.getJSONObject("request"),stored.getJSONObject("plan"),
        stored.getJSONObject("preview"),false);
  }

  Review selected() throws Exception {
    return load(storage.getString(SELECTED,""));
  }

  void complete(String id) {
    SharedPreferences.Editor edit=storage.edit().remove(PREFIX+id);
    if(id.equals(storage.getString(SELECTED,"")))edit.remove(SELECTED);
    edit.apply();
  }
}
