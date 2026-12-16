package com.optionedge.pro;

import java.util.*;
import org.json.*;

/** Advisory review timing only. Never submits orders or changes the risk engine. */
final class PaperReview {
  static long day(long time) {
    return (time + 19800000L) / 86400000L;
  }

  static long approved(JSONObject s, int version) throws JSONException {
    return s.getJSONArray("versions").getJSONObject(version - 1).getLong("approved");
  }

  static void recordDay(JSONObject s, long time) throws JSONException {
    if (s.optLong("markDay", -1) == day(time)) return;
    s.put("markDay", day(time));
    s.remove("openingNet");
    if (day(approved(s, 1)) == day(time)) s.put("openingNet", 0);
    else if (s.has("net") && s.optLong("last") > 0 && day(s.getLong("last")) < day(time))
      s.put("openingNet", s.getDouble("net"));
  }

  static double daily(List<JSONObject> states, long now) throws JSONException {
    double total = 0;
    for (JSONObject s : states) {
      if (day(s.optLong("last")) != day(now)) {
        if ("OPEN".equals(s.optString("status"))) return Double.NaN;
        continue;
      }
      double base = s.optDouble("openingNet", day(approved(s, 1)) == day(now) ? 0 : Double.NaN);
      double net = s.optDouble("net", Double.NaN);
      if (!ManagementRisk.finite(base, net)) return Double.NaN;
      total = Book.sum(total, net, -base);
    }
    return total;
  }

  final JSONObject state;
  final String id, name, trigger, reason;
  final long reviewed, due;
  final int priority;
  final boolean stale;

  PaperReview(JSONObject s, long now, int minutes) throws JSONException {
    this(s, now, new ReviewPolicy(minutes));
  }

  PaperReview(JSONObject s, long now, ReviewPolicy policy) throws JSONException {
    state = s;
    id = s.getString("id");
    name = s.optString("strategyName", "NIFTY · " + id.substring(0, Math.min(6, id.length())));
    reviewed = approved(s, s.getInt("version"));
    JSONObject plan = s.getJSONObject("plan");
    JSONObject next = plan.getJSONArray("rules").optJSONObject(s.getInt("step"));
    double net = s.optDouble("net", Double.NaN), limit = plan.getDouble("maxLoss");
    long last = s.optLong("last"), end = s.optLong("planExpiresAt", Long.MAX_VALUE);
    stale = last <= 0 || last > now || now - last > 15000;
    boolean near = false;
    if (next != null) {
      String when = next.getString("when");
      boolean spot = when.startsWith("spot"), above = when.endsWith("Above");
      double level = next.getDouble("level"), value = spot ? s.optDouble("spot", Double.NaN) : net;
      trigger =
          (spot ? "Spot " : "Net ₹ ")
              + (above ? "≥ " : "≤ ")
              + String.format(Locale.US, "%,.2f", level);
      near =
          (above ? level - value : value - level)
              <= (spot ? level * .0025 : limit * .05) * policy.sensitivity;
    } else
      trigger =
          "Net ₹ ≤ "
              + Book.floor(plan, s.getDouble("peak"))
              + " or ≥ "
              + plan.getDouble("targetProfit");
    int interval = policy.minutes;
    String schedule = "Scheduled review";
    if (policy.adaptive) {
      boolean metrics =
          !stale
              && last == s.optLong("metricTime")
              && s.optInt("metricVersion") == s.getInt("version");
      double iv = metrics ? s.optDouble("ivChange", 0) : 0;
      double delta = metrics ? Math.abs(s.optDouble("deltaChange", 0)) : 0;
      double drawdown = s.getDouble("peak") - net;
      if (metrics
          && net > 0
          && drawdown < limit * .05
          && Math.abs(iv) < .5
          && delta < .025
          && !near) interval = policy.max;
      if (!stale && (net <= -limit * .2 || drawdown >= limit * .2))
        interval = Math.min(interval, 30);
      if (iv * policy.sensitivity >= 2) {
        interval = Math.min(interval, 30);
        schedule = "IV increased";
      }
      if (delta * policy.sensitivity >= .1) {
        interval = Math.min(interval, 15);
        schedule = "Delta changed";
      }
      interval = Math.max(policy.min, Math.min(policy.max, interval));
      if (policy.expiry && PaperArchive.iso(day(now)).equals(s.getString("expiry")))
        interval = Math.min(interval, 15);
    }
    due = Math.min(reviewed + interval * 60000L, end - 300000L);
    String why = "";
    int rank = 0;
    if (!s.optBoolean("paused")) {
      if (now >= end) {
        rank = 6;
        why = "Plan expired · rolls paused";
      } else if (!stale && net <= -limit * .4) {
        rank = 5;
        why = "At least 40% of loss budget used";
      } else if (policy.adjustment && s.getInt("step") > 0) {
        rank = 4;
        why = "Adjustment completed";
      } else if (!stale && near) {
        rank = 3;
        why = "Near trigger · " + trigger;
      } else if (now >= due) {
        rank = 2;
        why = end - now <= 300000 ? "Plan expires soon" : schedule;
      }
    }
    reason = why;
    priority = rank;
  }

  static List<PaperReview> open(List<JSONObject> states, long now, ReviewPolicy interval)
      throws JSONException {
    List<PaperReview> list = new ArrayList<>();
    for (JSONObject s : states)
      if ("OPEN".equals(s.optString("status"))) list.add(new PaperReview(s, now, interval));
    Collections.sort(
        list,
        (a, b) -> a.priority != b.priority ? b.priority - a.priority : Long.compare(a.due, b.due));
    return list;
  }
}
