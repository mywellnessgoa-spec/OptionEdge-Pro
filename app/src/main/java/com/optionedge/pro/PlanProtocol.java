package com.optionedge.pro;

import org.json.*;

/** V2 accepts declarative paper rolls only. Narrative fields never become commands. */
final class PlanProtocol {
  private static final String LISTS =
      "assumptions missingData entryConditions scenarios adjustments exitRules";

  static void text(Object value) {
    Book.check(value instanceof String && !((String) value).trim().isEmpty()
        && ((String) value).length() <= 2000, "Invalid plan text");
  }

  static long integer(JSONObject o, String key) throws JSONException {
    double n = Book.number(o, key);
    Book.check(n >= 1 && n <= 9007199254740991L && Math.rint(n) == n, "Invalid " + key);
    return (long) n;
  }

  static JSONObject parse(JSONObject req, JSONObject res, long now) throws JSONException {
    if (!req.has("protocol")) {
      Book.keys(res, "snapshotId rationale management");
      return res.getJSONObject("management");
    }
    Book.keys(res, LISTS + " protocol kind requestId strategyId snapshotId planId version createdAt"
        + " expiresAt objective rationale fallback riskLimits rules");
    for (String key : "requestId strategyId snapshotId planId objective rationale".split(" "))
      text(res.get(key));
    Book.check("OptionEdge/2.0".equals(req.get("protocol"))
        && req.get("protocol").equals(res.get("protocol"))
        && "STRATEGY_MANAGEMENT".equals(res.get("kind"))
        && "PAUSE".equals(res.get("fallback"))
        && req.get("id").equals(res.get("strategyId"))
        && req.get("requestId").equals(res.get("requestId"))
        && integer(res, "version") == req.getInt("version") + 1L, "Plan identity mismatch");
    long created = integer(res, "createdAt"), expires = integer(res, "expiresAt");
    Book.check(created >= req.getLong("asOf") && created <= now && expires > now,
        "Expired or future plan");
    for (String k : LISTS.split(" ")) {
      JSONArray a = res.getJSONArray(k);
      Book.check(a.length() <= 32, "Too many entries in " + k);
      for (int i = 0; i < a.length(); i++) text(a.get(i));
    }
    JSONObject limits = new JSONObject(res.getJSONObject("riskLimits").toString());
    Book.keys(limits, "maxLoss targetProfit activation drawdown locks");
    return limits.put("rules", res.getJSONArray("rules"));
  }
}
