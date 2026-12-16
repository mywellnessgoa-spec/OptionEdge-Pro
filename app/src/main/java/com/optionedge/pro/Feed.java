package com.optionedge.pro;

import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

final class Feed {
  static JSONObject load(String client, String token, String expiry) throws Exception {
    Book.check(!client.trim().isEmpty() && !token.trim().isEmpty(), "Connect Dhan first");
    long start = System.currentTimeMillis();
    HttpURLConnection h =
        (HttpURLConnection) new URL("https://api.dhan.co/v2/optionchain").openConnection();
    try {
      h.setRequestMethod("POST");
      h.setDoOutput(true);
      h.setInstanceFollowRedirects(false);
      h.setConnectTimeout(5000);
      h.setReadTimeout(8000);
      h.setRequestProperty("client-id", client);
      h.setRequestProperty("access-token", token);
      h.setRequestProperty("Content-Type", "application/json");
      try (OutputStream out = h.getOutputStream()) {
        out.write(
            new JSONObject()
                .put("UnderlyingScrip", 13)
                .put("UnderlyingSeg", "IDX_I")
                .put("Expiry", expiry)
                .toString()
                .getBytes("UTF-8"));
      }
      int code = h.getResponseCode();
      if (code != 200) throw new IOException("Dhan HTTP " + code);
      try (Scanner sc = new Scanner(h.getInputStream(), "UTF-8")) {
        return parse(
            new JSONObject(sc.useDelimiter("\\A").next()).getJSONObject("data"), expiry, start);
      }
    } finally {
      h.disconnect();
    }
  }

  static JSONObject parse(JSONObject data, String expiry, long start) throws JSONException {
    JSONObject out =
        new JSONObject()
            .put("time", start)
            .put("spot", Book.positive(data, "last_price"))
            .put("expiry", expiry);
    JSONObject chain = data.getJSONObject("oc");
    Iterator<String> keys = chain.keys();
    while (keys.hasNext()) {
      String k = keys.next();
      double strike = Double.parseDouble(k);
      if (strike != Math.rint(strike)) continue;
      for (String cp : new String[] {"ce", "pe"}) {
        JSONObject opt = chain.getJSONObject(k).optJSONObject(cp);
        if (opt != null
            && opt.opt("last_price") instanceof Number
            && opt.optDouble("last_price") > 0)
          out.put((long) strike + cp.toUpperCase(Locale.US), opt.getDouble("last_price"));
      }
    }
    return out.put("structure", Scenario.structure(chain, out.getDouble("spot")));
  }
}
