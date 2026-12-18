package com.optionedge.pro;

import java.util.*;
import java.math.BigDecimal;
import org.json.*;

/** One serialized, transactionally committed state per independent paper basket. */
final class Book {
  static void check(boolean ok, String why) {
    if (!ok) throw new IllegalArgumentException(why);
  }

  static double number(JSONObject o, String k) throws JSONException {
    Object v = o.get(k);
    check(v instanceof Number && ManagementRisk.finite(((Number) v).doubleValue()), "Invalid " + k);
    return ((Number) v).doubleValue();
  }

  static double positive(JSONObject o, String k) throws JSONException {
    double x = number(o, k);
    check(x > 0 && x <= 1e9, "Out of bounds: " + k);
    return x;
  }

  static void keys(JSONObject o, String allowed) {
    Iterator<String> it = o.keys();
    while (it.hasNext()) {
      String k = it.next();
      check(Arrays.asList(allowed.split(" ")).contains(k), "Unknown field: " + k);
    }
  }

  static String key(JSONObject l) throws JSONException {
    double k = positive(l, "strike");
    check(
        k == Math.rint(k) && Arrays.asList("CE", "PE").contains(l.getString("type")),
        "Invalid strike/type");
    return (long) k + l.getString("type");
  }

  static int units(JSONObject l) throws JSONException {
    double q = positive(l, "quantity");
    String s = l.getString("side");
    check(
        q <= 100000 && q == Math.rint(q) && (s.equals("BUY") || s.equals("SELL")),
        "Invalid units/side");
    return (int) q * (s.equals("BUY") ? 1 : -1);
  }

  static int validate(JSONArray legs, boolean entry) throws JSONException {
    check(legs.length() > 0 && legs.length() <= 20, "Require 1–20 legs");
    int size = 0;
    for (int i = 0; i < legs.length(); i++) {
      JSONObject l = legs.getJSONObject(i);
      keys(l, "strike type quantity side" + (entry ? " premium" : ""));
      key(l);
      size += Math.abs(units(l));
      if (entry) positive(l, "premium");
    }
    return size;
  }

  static ManagementRisk.Limits limits(JSONObject p) throws JSONException {
    double loss = positive(p, "maxLoss"), target = positive(p, "targetProfit");
    return p.has("activation") || p.has("drawdown")
        ? new ManagementRisk.Limits(
            loss, target, positive(p, "activation"), positive(p, "drawdown"))
        : new ManagementRisk.Limits(loss, target);
  }

  // Optional rising profit floors allow a winner to run to the final target.
  static double floor(JSONObject plan, double peak) throws JSONException {
    ManagementRisk.Limits l = limits(plan);
    double result = l.activation > 0 && peak >= l.activation ? peak - l.drawdown : -l.loss;
    if (!plan.has("locks")) return result;
    JSONArray locks = plan.getJSONArray("locks");
    check(locks.length() <= 12, "Too many profit locks");
    double previous = 0, last = 0;
    for (int i = 0; i < locks.length(); i++) {
      JSONObject lock = locks.getJSONObject(i);
      keys(lock, "at protect");
      double at = positive(lock, "at"), protect = positive(lock, "protect");
      check(
          at > previous && at < l.target && protect > last && protect < at, "Invalid profit lock");
      if (peak >= at) result = Math.max(result, protect);
      previous = at;
      last = protect;
    }
    return result;
  }

  static ManagementRisk.Action decision(JSONObject plan, double net, double peak, long age)
      throws JSONException {
    ManagementRisk.Action action = ManagementRisk.evaluate(limits(plan), net, peak, age, 15000);
    if (action == ManagementRisk.Action.HOLD && net <= floor(plan, peak))
      return ManagementRisk.Action.EXIT_TRAILING;
    return action;
  }

  static JSONObject approve(JSONObject request, JSONObject response, JSONObject old, long now)
      throws JSONException {
    check(
        request.getString("snapshotId").equals(response.getString("snapshotId"))
            && now >= request.getLong("asOf")
            && now - request.getLong("asOf") <= 1800000,
        "Expired or unrelated request");
    check(response.toString().length() <= 24000, "V9 response exceeds 24,000 characters");
    response = new JSONObject(response.toString());
    check(response.get("snapshotId") instanceof String
        && (!response.has("rationale") || response.get("rationale") instanceof String),
        "Invalid response identity or rationale");
    check(ExpiryRisk.beforeClose(request.getString("expiry"), now), "Invalid or expired contract");
    JSONObject p = PlanProtocol.parse(request, response, now);
    keys(p, "maxLoss targetProfit activation drawdown locks rules");
    ManagementRisk.Limits lim = limits(p);
    floor(p, 0);
    check(lim.loss <= positive(request, "maxCumulativeLoss"), "Loss exceeds original cap");
    JSONObject s;
    if (old == null) {
      check(request.getInt("version") == 0, "Missing position");
      s = new JSONObject(request.toString());
      s.put("peak", 0)
          .put("realized", 0)
          .put("costs", 0)
          .put("last", 0)
          .put("step", 0)
          .put("events", new JSONArray())
          .put("versions", new JSONArray())
          .put("status", "OPEN");
      s.put("capacity", validate(s.getJSONArray("legs"), true));
      check(number(s, "fee") >= 0, "Invalid cost");
      s.put("costs", times(number(s, "fee"), s.getJSONArray("legs").length()));
    } else {
      s = new JSONObject(old.toString());
      check(
          "OPEN".equals(s.getString("status"))
              && s.getString("id").equals(request.getString("id"))
              && s.getInt("version") == request.getInt("version")
              && s.getInt("step") == request.getInt("step")
              && ManagementRisk.permitsReplacement(limits(s.getJSONObject("plan")), lim),
          "Basket changed or loss widened");
      ManagementRisk.Limits prior = limits(s.getJSONObject("plan"));
      double peak = number(s, "peak");
      check(
          floor(p, peak) >= floor(s.getJSONObject("plan"), peak),
          "Cannot reduce active profit floor");
      if (prior.activation > 0 && peak >= prior.activation)
        check(
            lim.activation > 0 && lim.activation <= peak && lim.drawdown <= prior.drawdown,
            "Cannot remove or loosen active trailing protection");
    }
    check(ExpiryRisk.tail(s.getJSONArray("legs")) >= 0, "Unbounded short call exposure");
    JSONArray rules = p.getJSONArray("rules");
    check(rules.length() <= 12, "Too many steps");
    for (int i = 0; i < rules.length(); i++) {
      JSONObject r = rules.getJSONObject(i);
      keys(r, "when level legs maxDebit");
      check(
          Arrays.asList("spotAbove", "spotBelow", "netAbove", "netBelow")
              .contains(r.getString("when")),
          "Unknown trigger");
      if (r.getString("when").startsWith("spot")) positive(r, "level");
      else number(r, "level");
      number(r, "maxDebit");
      check(
          validate(r.getJSONArray("legs"), false) <= s.getInt("capacity"), "Increased gross units");
      check(ExpiryRisk.tail(r.getJSONArray("legs")) >= 0, "Unbounded roll exposure");
    }
    check(
        s.getJSONArray("versions").toString().length() + response.toString().length() < 200000,
        "Plan archive full");
    if (response.has("planId")) {
      JSONArray history = s.getJSONArray("versions");
      for (int i = 0; i < history.length(); i++)
        check(!response.getString("planId").equals(history.getJSONObject(i)
            .getJSONObject("response").optString("planId")), "Reused plan ID");
      s.put("planExpiresAt", response.getLong("expiresAt"));
    }
    s.getJSONArray("versions").put(new JSONObject().put("approved", now).put("response", response));
    return s.put("version", s.getInt("version") + 1).put("plan", p).put("step", 0);
  }

  // Decimal arithmetic at ledger boundaries. Reject amounts that cannot round-trip
  // through Android JSONObject's numeric representation.
  static double money(BigDecimal amount) {
    double result = amount.doubleValue();
    check(ManagementRisk.finite(result) && BigDecimal.valueOf(result).compareTo(amount) == 0,
        "Amount exceeds ledger precision");
    return result;
  }

  static double sum(double... amounts) {
    BigDecimal result = BigDecimal.ZERO;
    for (double amount : amounts) result = result.add(BigDecimal.valueOf(amount));
    return money(result);
  }

  static double times(double amount, int units) {
    return money(BigDecimal.valueOf(amount).multiply(BigDecimal.valueOf(units)));
  }

  static double value(JSONArray legs, JSONObject quotes, boolean fill) throws JSONException {
    return value(legs, quotes, fill, new HashMap<>());
  }

  private static double value(JSONArray legs, JSONObject quotes, boolean fill,
      Map<String, Integer> consumed) throws JSONException {
    double total = 0;
    for (int i = 0; i < legs.length(); i++) {
      JSONObject l = legs.getJSONObject(i);
      double price = positive(quotes, key(l));
      if (quotes.has("times")) {
        String side = (units(l) > 0) == fill ? "ask" : "bid";
        JSONObject level = quotes.getJSONObject("depth").getJSONObject(key(l)).getJSONObject(side);
        String bucket = key(l) + side;
        int used = (consumed.containsKey(bucket) ? consumed.get(bucket) : 0) + Math.abs(units(l));
        check(used <= positive(level, "quantity"), "Insufficient " + side + " depth for " + key(l));
        consumed.put(bucket, used);
        price = positive(level, "price");
        if(quotes.optBoolean("executionVerified")){
          double slip=quotes.optDouble("slippage",0);
          price=sum(price,side.equals("ask")?slip:-slip);
          check(price>0,"Slippage exceeds executable price");
        }
      }
      if (fill) l.put("premium", price);
      total = sum(total, times(price, units(l)));
    }
    return total;
  }

  static double basis(JSONArray legs) throws JSONException {
    double total = 0;
    for (int i = 0; i < legs.length(); i++) {
      JSONObject l = legs.getJSONObject(i);
      total = sum(total, times(positive(l, "premium"), units(l)));
    }
    return total;
  }

  interface AdjustmentCheck { void validate(JSONArray legs); }

  static JSONObject tick(JSONObject original, JSONObject q, long now, boolean emergency)
      throws JSONException {
    return tick(original,q,now,emergency,null);
  }

  static JSONObject tick(JSONObject original, JSONObject q, long now, boolean emergency,
      AdjustmentCheck adjustment) throws JSONException {
    JSONObject s = new JSONObject(original.toString()), p = s.getJSONObject("plan");
    long t = q.getLong("time");
    check(
        "OPEN".equals(s.getString("status"))
            && s.getString("expiry").equals(q.getString("expiry"))
            && t > s.getLong("last")
            && t >= now - 15000
            && t <= now,
        "Stale, duplicate or mismatched snapshot");
    if (q.has("times")) {
      JSONObject times = q.getJSONObject("times");
      for (Iterator<String> it = times.keys(); it.hasNext(); ) {
        String name = it.next();
        long age = now - times.getLong(name);
        if (age < 0 || age > 15000) {
          q = new JSONObject(q.toString());
          q.remove(name);
        }
      }
    }
    JSONArray legs = s.getJSONArray("legs");
    double spot = positive(q, "spot");
    Map<String, Integer> consumed = new HashMap<>();
    double mark = value(legs, q, false, consumed),
        floating = sum(mark, -basis(legs)),
        real = number(s, "realized"),
        fee = number(s, "fee");
    double cost = sum(number(s, "costs"), times(fee, legs.length()));
    double net = sum(real, floating, -cost), peak = Math.max(net, number(s, "peak"));
    if (q.has("structure")) s.put("structure", q.getJSONObject("structure"));
    s.remove("notice");
    PaperReview.recordDay(s,t);
    s.put("last", t).put("spot", spot).put("net", net).put("peak", peak).put("quotes", q);
    ManagementRisk.Action action = decision(p, net, peak, now - t);
    String reason = emergency ? "MANUAL" : action.name();
    JSONObject event =
        new JSONObject()
            .put("time", t)
            .put("version", s.getInt("version"))
            .put("before", legs)
            .put("net", net)
            .put("spot", spot);
    if (reason.equals("HOLD")) {
      if (now >= s.optLong("planExpiresAt", Long.MAX_VALUE))
        return s.put("notice", "Plan expired • rolls paused, protective exits retained");
      int i = s.getInt("step");
      JSONArray rules = p.getJSONArray("rules");
      if (i >= rules.length()) return s;
      JSONObject rule = rules.getJSONObject(i);
      String when = rule.getString("when");
      double x = when.startsWith("spot") ? spot : net, level = number(rule, "level");
      if (when.endsWith("Above") ? x < level : x > level) return s;
      JSONArray next = new JSONArray(rule.getJSONArray("legs").toString());
      if(adjustment!=null){
        try{adjustment.validate(next);}
        catch(ExecutionGuard.Rejected rejected){return s.put("notice",rejected.getMessage());}
      }
      if (!ExpiryRisk.beforeClose(s.getString("expiry"), now) || ExpiryRisk.tail(next) < 0)
        return s.put("notice", "Roll blocked: expired or unbounded");
      for (int j = 0; j < next.length(); j++)
        if (!q.has(key(next.getJSONObject(j))))
          return s.put("notice", "Roll waiting for fresh replacement prices");
      double debit;
      try {
        debit = sum(value(next, q, true, consumed), -mark);
      } catch (IllegalArgumentException | JSONException unavailable) {
        return s.put("notice", "Roll waiting for executable depth");
      }
      if (debit > number(rule, "maxDebit")) return s.put("notice", "Debit cap blocked adjustment");
      double after;
      try {
        after = sum(net, value(next, q, false), -basis(next), -times(fee, 2 * next.length()));
      } catch (IllegalArgumentException | JSONException unavailable) {
        return s.put("notice", "Roll blocked: insufficient liquidation depth");
      }
      if(q.optBoolean("executionVerified")){
        double carry=sum(real,floating,-cost,-times(fee,2*next.length()));
        if(ExpiryRisk.maxLoss(next,carry)>positive(s,"maxCumulativeLoss"))
          return s.put("notice","Adjustment blocked by cumulative risk budget")
              .put("executionRejected",ExecutionGuard.Code.RISK_LIMIT_EXCEEDED.name());
      }
      if (decision(p, after, peak, 0) == ManagementRisk.Action.HOLD) {
        reason = "ROLL";
        cost = sum(cost, times(fee, next.length()));
        s.put("step", i + 1).put("legs", next).put("net", after);
        event.put("after", next).put("debit", debit);
      } else reason = "EXIT_COST_GUARD";
    }
    if (!reason.equals("ROLL")) s.put("status", reason);
    s.put("realized", sum(real, floating)).put("costs", cost).put("notice", reason);
    s.getJSONArray("events").put(event.put("action", reason).put("costs", cost));
    return s;
  }
}
