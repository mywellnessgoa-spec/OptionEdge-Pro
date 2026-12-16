package com.optionedge.pro;

import org.json.*;

final class ReviewPolicy {
  final int minutes, min, max;
  final boolean adaptive, expiry, adjustment;
  final double sensitivity;

  ReviewPolicy(int base) {
    this(base, 15, base, true, true, true, 1);
  }

  ReviewPolicy(
      int base,
      int low,
      int high,
      boolean adaptive,
      boolean expiry,
      boolean adjustment,
      double sensitivity) {
    this.minutes = base;
    this.min = low;
    this.max = high;
    this.adaptive = adaptive;
    this.expiry = expiry;
    this.adjustment = adjustment;
    this.sensitivity = sensitivity;
  }

  static void observe(JSONObject s, JSONObject q) throws JSONException {
    JSONObject metrics = q.optJSONObject("contractMetrics");
    if (metrics == null) return;
    double iv = 0, delta = 0;
    JSONArray legs = s.getJSONArray("legs");
    int quantity = 0;
    for (int i = 0; i < legs.length(); i++) {
      JSONObject leg = legs.getJSONObject(i), m = metrics.optJSONObject(Book.key(leg));
      if (m == null) return;
      int units = Book.units(leg);
      double d = m.optDouble("delta"), v = m.optDouble("iv");
      if (!ManagementRisk.finite(d, v) || Math.abs(d) > 1 || v <= 0) return;
      iv += v * Math.abs(units);
      delta += d * units;
      quantity += Math.abs(units);
    }
    if (quantity == 0) return;
    iv /= quantity;
    delta /= quantity;
    if (s.optInt("metricVersion", -1) != s.getInt("version")
        || s.optInt("metricStep", -1) != s.getInt("step")) {
      s.put("metricVersion", s.getInt("version"))
          .put("metricStep", s.getInt("step"))
          .put("baseIV", iv)
          .put("baseDelta", delta);
    }
    s.put("ivChange", iv - s.getDouble("baseIV"))
        .put("deltaChange", delta - s.getDouble("baseDelta"))
        .put("metricTime", q.getLong("time"));
  }
}
