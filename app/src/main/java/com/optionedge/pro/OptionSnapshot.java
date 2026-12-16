package com.optionedge.pro;

import java.util.*;
import org.json.*;

/** One immutable set of inputs from the selected chain, independent of editor overrides. */
final class OptionSnapshot {
  static final class Strike {
    final double k, call, put, co, po, dc, dp, civ, piv;
    Strike(double strike, JSONObject row) {
      k = strike;
      JSONObject c = row.optJSONObject("ce"), p = row.optJSONObject("pe");
      call = positive(c, "last_price");
      put = positive(p, "last_price");
      civ = positive(c, "implied_volatility");
      piv = positive(p, "implied_volatility");
      co = read(c, "oi");
      po = read(p, "oi");
      dc = co - read(c, "previous_oi");
      dp = po - read(p, "previous_oi");
    }
    static double read(JSONObject o, String key) {
      double v = o == null ? Double.NaN : o.optDouble(key);
      return ManagementRisk.finite(v) && v >= 0 ? v : Double.NaN;
    }
    static double positive(JSONObject o, String key) {
      double v = read(o, key);
      return v > 0 ? v : Double.NaN;
    }
  }

  final ArrayList<Strike> rows = new ArrayList<>();
  final double spot, pcr, pain, straddle, iv, support, resistance;
  final Strike atm;
  final String expiry;
  final long fetched;
  OptionSnapshot(JSONObject chain, double price, String date, long time) throws JSONException {
    Book.check(ManagementRisk.finite(price) && price > 0, "Missing spot");
    spot = price;
    expiry = date;
    fetched = time;
    for (Iterator<String> it = chain.keys(); it.hasNext();) {
      String key = it.next();
      double k = Double.parseDouble(key);
      Book.check(k > 0 && ManagementRisk.finite(k), "Invalid strike");
      rows.add(new Strike(k, chain.getJSONObject(key)));
    }
    Book.check(!rows.isEmpty(), "Empty chain");
    Collections.sort(rows, (a,b) -> Double.compare(a.k,b.k));
    Strike near = rows.get(0);
    double calls = 0, puts = 0, payout = 0, highC = 0, highP = 0;
    double floor = Double.NaN, ceiling = Double.NaN;
    for (Strike r : rows) {
      if (Math.abs(r.k - price) < Math.abs(near.k - price)) near = r;
      calls += r.co;
      puts += r.po;
      payout += (r.k - rows.get(0).k) * r.po;
      if (r.k <= price && r.po > highP) { floor = r.k; highP = r.po; }
      if (r.k >= price && r.co > highC) { ceiling = r.k; highC = r.co; }
    }
    atm = near;
    straddle = atm.call + atm.put;
    iv = (atm.civ + atm.piv) / 2;
    support = floor;
    resistance = ceiling;
    pcr = calls > 0 ? puts / calls : Double.NaN;
    // Between strikes the change in aggregate intrinsic value is linear.
    double best = Double.POSITIVE_INFINITY, min = Double.NaN, slope = -puts, prev = rows.get(0).k;
    if (calls + puts > 0) for (Strike r : rows) {
      payout += slope * (r.k - prev);
      if (payout < best) { min = r.k; best = payout; }
      slope += r.co + r.po;
      prev = r.k;
    }
    pain = min;
  }
}
