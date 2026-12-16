package com.optionedge.pro;

import org.json.*;

final class Scenario {
  static double cdf(double x) {
    double z = Math.abs(x), t = 1 / (1 + .2316419 * z);
    double p =
        1
            - Math.exp(-z * z / 2)
                / Math.sqrt(2 * Math.PI)
                * t
                * (.319381530
                    + t * (-.356563782 + t * (1.781477937 + t * (-1.821255978 + t * 1.330274429))));
    return x < 0 ? 1 - p : p;
  }

  static double bs(double x, double k, double vol, double years, double r, int cp) {
    if (years <= 0) return Math.max(0, cp == 0 ? x - k : k - x);
    double d = (Math.log(x / k) + (r + vol * vol / 2) * years) / (vol * Math.sqrt(years)),
        d2 = d - vol * Math.sqrt(years);
    return cp == 0
        ? x * cdf(d) - k * Math.exp(-r * years) * cdf(d2)
        : k * Math.exp(-r * years) * cdf(-d2) - x * cdf(-d);
  }

  static double pnl(JSONArray legs, double spot, double iv, double days, double skew)
      throws JSONException {
    Book.check(
        ManagementRisk.finite(spot, iv, days, skew) && spot > 0 && iv > 0 && days >= 0,
        "Invalid scenario");
    double total = 0;
    for (int i = 0; i < legs.length(); i++) {
      JSONObject l = legs.getJSONObject(i);
      double k = Book.positive(l, "strike"), vol = iv + skew * (k / spot - 1);
      Book.check(vol > 0 && vol <= 5, "IV outside model range");
      total +=
          Book.units(l)
              * (bs(spot, k, vol, days / 365, .065, l.getString("type").equals("CE") ? 0 : 1)
                  - Book.positive(l, "premium"));
    }
    return total;
  }

  static JSONObject structure(JSONObject oc, double spot) throws JSONException {
    double support = 0, resistance = 0, puts = 0, calls = 0, po = 0, co = 0;
    java.util.Iterator<String> it = oc.keys();
    while (it.hasNext()) {
      String key = it.next();
      double k = Double.parseDouble(key);
      JSONObject line = oc.getJSONObject(key),
          pe = line.optJSONObject("pe"),
          ce = line.optJSONObject("ce");
      double p = pe == null ? 0 : Math.max(0, pe.optDouble("oi", 0)),
          c = ce == null ? 0 : Math.max(0, ce.optDouble("oi", 0));
      puts += p;
      calls += c;
      if (k <= spot && p > po) {
        support = k;
        po = p;
      }
      if (k >= spot && c > co) {
        resistance = k;
        co = c;
      }
    }
    JSONObject result = new JSONObject();
    if (calls > 0) result.put("pcr", puts / calls);
    if (support > 0) result.put("putWall", support);
    if (resistance > 0) result.put("callWall", resistance);
    return result;
  }

  static String compare(JSONObject s, double iv, double days, double skew) throws JSONException {
    double x = Book.positive(s, "spot"),
        offset = s.optDouble("realized", 0) - s.optDouble("costs", 0);
    JSONArray a = s.getJSONArray("legs"), b = null;
    double roll = 0, fee = s.optDouble("fee", 0);
    if (s.has("plan")) {
      JSONArray rules = s.getJSONObject("plan").getJSONArray("rules");
      if (s.getInt("step") < rules.length() && s.has("quotes")) {
        b = new JSONArray(rules.getJSONObject(s.getInt("step")).getJSONArray("legs").toString());
        Book.value(b, s.getJSONObject("quotes"), true);
        roll = s.getDouble("net") - 2 * b.length() * fee;
      }
    }
    StringBuilder out = new StringBuilder("INR • hold" + (b == null ? "" : " / roll now") + "\n");
    double[][] cases = {
      {1, 1, 1},
      {1.02, 1, 1},
      {.98, 1, 1},
      {1, 1, .5},
      {1, 1.4, 1},
      {.94, 1.4, .75},
      {1.06, .8, .75},
      {1, 1, 0}
    };
    String[] names = {
      "Base",
      "Bull +2%",
      "Bear −2%",
      "Sideways ½ time",
      "IV +40%",
      "Gap −6%, IV +40%",
      "Gap +6%, IV −20%",
      "Expiry"
    };
    for (int i = 0; i < cases.length; i++) {
      double y = x * cases[i][0], v = iv * cases[i][1], d = days * cases[i][2];
      out.append(
          String.format(
              java.util.Locale.US,
              "%s   %+.2f",
              names[i],
              offset - fee * a.length() + pnl(a, y, v, d, skew)));
      if (b != null)
        out.append(String.format(java.util.Locale.US, " / %+.2f", roll + pnl(b, y, v, d, skew)));
      out.append("\n");
    }
    out.append("Independent spot and IV shocks • time held fixed\n");
    for (boolean volatility : new boolean[] {false, true}) {
      double[] shocks = volatility ? new double[] {2, 5, 10} : new double[] {.25, .5, .75, 1, 1.5, 2, 3};
      for (double shock : shocks) {
        for (int sign : new int[] {-1, 1}) {
          double shift = sign * shock;
          double y = volatility ? x : x * (1 + shift / 100);
          double v = volatility ? iv + shift / 100 : iv;
          out.append(String.format(java.util.Locale.US, volatility ? "IV %+.0f pp" : "Spot %+.2f%%", shift));
          try {
            double hold = offset - fee * a.length() + pnl(a, y, v, days, skew);
            double rolled = b == null ? 0 : roll + pnl(b, y, v, days, skew);
            out.append(String.format(java.util.Locale.US, "   %+.2f", hold));
            if (b != null) out.append(String.format(java.util.Locale.US, " / %+.2f", rolled));
          } catch (IllegalArgumentException outsideModel) {
            out.append("   outside model range");
          }
          out.append("\n");
        }
      }
    }
    JSONObject levels = s.optJSONObject("structure");
    if (levels != null) {
      for (String k : new String[] {"putWall", "callWall"})
        if (levels.has(k)) {
          double wall = levels.getDouble(k), y = wall * (k.equals("putWall") ? .99 : 1.01);
          out.append(
              String.format(
                  java.util.Locale.US,
                  "%s %.0f breach 1%% • IV +20%%   %+.2f",
                  k,
                  wall,
                  offset - fee * a.length() + pnl(a, y, iv * 1.2, days * .75, skew)));
          if (b != null)
            out.append(
                String.format(
                    java.util.Locale.US, " / %+.2f", roll + pnl(b, y, iv * 1.2, days * .75, skew)));
          out.append("\n");
        }
    }
    return out.toString();
  }
}
