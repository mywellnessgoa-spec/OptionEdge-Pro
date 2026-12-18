package com.optionedge.pro;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import org.json.*;

/** Same-underlying, single-expiry options. Spot cannot be negative. */
final class ExpiryRisk {
  static int tail(JSONArray legs) throws JSONException {
    int slope = 0;
    for (int i = 0; i < legs.length(); i++) {
      JSONObject l = legs.getJSONObject(i);
      if ("CE".equals(l.getString("type"))) slope += Book.units(l);
    }
    return slope;
  }

  static boolean beforeClose(String date, long now) {
    java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
    f.setLenient(false);
    f.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
    Date d = f.parse(date, new java.text.ParsePosition(0));
    return d != null && date.equals(f.format(d)) && now < d.getTime() + 55800000L;
  }

  static BigDecimal amount(JSONObject o, String name) throws JSONException {
    Book.number(o, name);
    return new BigDecimal(o.get(name).toString());
  }

  static BigDecimal payoff(JSONArray legs, long spot, BigDecimal carry) throws JSONException {
    BigDecimal result = carry;
    for (int i = 0; i < legs.length(); i++) {
      JSONObject l = legs.getJSONObject(i);
      long diff = spot - l.getLong("strike");
      long intrinsic = Math.max(0, "CE".equals(l.getString("type")) ? diff : -diff);
      result = result.add(BigDecimal.valueOf(intrinsic).subtract(amount(l, "premium"))
          .multiply(BigDecimal.valueOf(Book.units(l))));
    }
    return result;
  }

  static double maxLoss(JSONArray legs,double carry) throws JSONException {
    if(tail(legs)<0)return Double.POSITIVE_INFINITY;
    BigDecimal cash=BigDecimal.valueOf(carry);
    BigDecimal low=payoff(legs,0,cash);
    for(int i=0;i<legs.length();i++)
      low=low.min(payoff(legs,legs.getJSONObject(i).getLong("strike"),cash));
    return Math.max(0,low.negate().doubleValue());
  }

  // Between consecutive strikes the payoff is linear. Check every kink and the final ray.
  static String describe(JSONObject s) throws JSONException {
    JSONArray legs = s.getJSONArray("legs");
    int slope = tail(legs);
    BigDecimal carry = amount(s, "realized").subtract(amount(s, "costs"))
        .subtract(amount(s, "fee").multiply(BigDecimal.valueOf(legs.length())));
    TreeSet<Long> knots = new TreeSet<>();
    knots.add(0L);
    for (int i = 0; i < legs.length(); i++) knots.add(legs.getJSONObject(i).getLong("strike"));
    BigDecimal low = null, prior = null;
    long x = 0;
    List<String> roots = new ArrayList<>();
    for (long k : knots) {
      BigDecimal y = payoff(legs, k, carry);
      low = low == null ? y : low.min(y);
      if (prior != null && prior.signum() * y.signum() < 0)
        roots.add(BigDecimal.valueOf(x).subtract(prior.multiply(BigDecimal.valueOf(k - x))
            .divide(y.subtract(prior), 2, RoundingMode.HALF_UP)).toPlainString());
      if (y.signum() == 0) {
        if (prior != null && prior.signum() == 0) roots.add(x + "–" + k);
        else roots.add(Long.toString(k));
      }
      prior = y;
      x = k;
    }
    if (slope == 0 && prior.signum() == 0) roots.add(x + "+");
    if (prior.signum() * slope < 0)
      roots.add(BigDecimal.valueOf(x).subtract(prior.divide(BigDecimal.valueOf(slope),
          2, RoundingMode.HALF_UP)).toPlainString());
    return "Hold to expiry • cumulative loss potential "
        + (slope < 0 ? "unbounded" : "₹" + low.negate().max(BigDecimal.ZERO).toPlainString())
        + " incl. estimated exit fees\nBreakeven spot ≈ " + (roots.isEmpty() ? "none" : roots);
  }
}
