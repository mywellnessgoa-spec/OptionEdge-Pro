package com.optionedge.pro;

import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

final class Feed {
  static JSONObject load(String client, String token, String expiry, List<JSONObject> baskets)
      throws Exception {
    Book.check(!client.trim().isEmpty() && !token.trim().isEmpty(), "Connect Dhan first");
    return load((path, payload) -> post(client, token, path, payload), expiry, baskets);
  }

  interface Source {
    JSONObject get(String path, JSONObject request) throws Exception;
  }

  static JSONObject load(Source source, String expiry, List<JSONObject> baskets) throws Exception {
    long start = System.currentTimeMillis();
    JSONObject data =
        source.get(
            "optionchain",
            new JSONObject()
                .put("UnderlyingScrip", 13)
                .put("UnderlyingSeg", "IDX_I")
                .put("Expiry", expiry));
    JSONObject chain = data.getJSONObject("oc"), out = parse(data, expiry, start);
    Set<String> needed = new HashSet<>();
    for (JSONObject s : baskets) {
      add(needed, s.getJSONArray("legs"));
      JSONArray rules = s.getJSONObject("plan").getJSONArray("rules");
      int index = s.getInt("step");
      if (index < rules.length()) add(needed, rules.getJSONObject(index).getJSONArray("legs"));
    }
    JSONObject ids = new JSONObject(), metrics=new JSONObject();
    JSONArray securities = new JSONArray();
    for (Iterator<String> i = chain.keys(); i.hasNext(); ) {
      String k = i.next();
      double strike = Double.parseDouble(k);
      if (strike != Math.rint(strike)) continue;
      for (String type : new String[] {"ce", "pe"}) {
        String key = (long) strike + type.toUpperCase(Locale.US);
        if (!needed.contains(key)) continue;
        JSONObject opt = chain.getJSONObject(k).optJSONObject(type);
        if (opt == null) continue;
        long id = opt.optLong("security_id", 0);
        if (id > 0) {
          ids.put(key, id);
          JSONObject greek=opt.optJSONObject("greeks");
          if(greek!=null && greek.opt("delta") instanceof Number && opt.opt("implied_volatility") instanceof Number)
            metrics.put(key,new JSONObject().put("delta",greek.getDouble("delta")).put("iv",opt.getDouble("implied_volatility")));
          securities.put(id);
        }
      }
    }
    Book.check(
        securities.length() > 0 && securities.length() <= 1000,
        "No matching contracts or too many quotes");
    JSONObject rows =
        source
            .get("marketfeed/quote", new JSONObject().put("NSE_FNO", securities))
            .getJSONObject("NSE_FNO");
    return verified(out, ids, rows, System.currentTimeMillis()).put("contractMetrics",metrics);
  }

  static void add(Set<String> keys, JSONArray legs) throws JSONException {
    for (int j = 0; j < legs.length(); j++) keys.add(Book.key(legs.getJSONObject(j)));
  }

  static JSONObject verified(JSONObject source, JSONObject ids, JSONObject rows, long now)
      throws Exception {
    JSONObject out =
        new JSONObject()
            .put("time", source.getLong("time"))
            .put("spot", source.getDouble("spot"))
            .put("expiry", source.getString("expiry"))
            .put("structure", source.getJSONObject("structure"))
            .put("ids", ids);
    JSONObject times = new JSONObject(), depth = new JSONObject();
    java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US);
    f.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
    f.setLenient(false);
    for (Iterator<String> it = ids.keys(); it.hasNext(); ) {
      String key = it.next();
      JSONObject row = rows.optJSONObject(Long.toString(ids.getLong(key)));
      if (row == null) continue;
      String raw = row.optString("last_trade_time", "");
      Date when = f.parse(raw, new java.text.ParsePosition(0));
      if (when == null
          || !raw.equals(f.format(when))
          || when.getTime() > now
          || now - when.getTime() > 15000) continue;
      if (row.opt("last_price") instanceof Number && row.optDouble("last_price") > 0) {
        JSONObject book = row.optJSONObject("depth");
        if (book == null) continue;
        JSONArray buys = book.optJSONArray("buy"), sells = book.optJSONArray("sell");
        if (buys == null || sells == null) continue;
        JSONObject bid = buys.optJSONObject(0), ask = sells.optJSONObject(0);
        if (bid == null || ask == null) continue;
        try {
          if (Book.positive(bid, "price") > Book.positive(ask, "price")) continue;
          for (JSONObject side : new JSONObject[] {bid, ask}) {
            double qty = Book.positive(side, "quantity");
            Book.check(qty == Math.rint(qty), "Invalid depth");
          }
        } catch (JSONException | IllegalArgumentException invalid) {
          continue;
        }
        depth.put(key, new JSONObject().put("bid", bid).put("ask", ask));
        out.put(key, row.getDouble("last_price"));
        times.put(key, when.getTime());
      }
    }
    return out.put("times", times).put("depth", depth);
  }

  static final class AccessDenied extends IOException {}
  static String nearest(Source source)throws Exception{
    JSONArray dates=source.get("optionchain/expirylist",new JSONObject().put("UnderlyingScrip",13)
        .put("UnderlyingSeg","IDX_I")).getJSONArray("dates");
    String first=dates.getString(0);
    for(int i=1;i<dates.length();i++)if(dates.getString(i).compareTo(first)<0)first=dates.getString(i);
    return first;
  }

  static JSONObject post(String client, String token, String path, JSONObject payload)
      throws Exception {
    HttpURLConnection h =
        (HttpURLConnection) new URL("https://api.dhan.co/v2/" + path).openConnection();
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
        out.write(payload.toString().getBytes("UTF-8"));
      }
      int code = h.getResponseCode();
      if (code == 401 || code == 403) throw new AccessDenied();
      if (code != 200) throw new IOException("Dhan HTTP " + code);
      try (Scanner sc = new Scanner(h.getInputStream(), "UTF-8")) {
        JSONObject result = new JSONObject(sc.useDelimiter("\\A").next());
        if(path.equals("optionchain/expirylist"))return new JSONObject().put("dates",result.getJSONArray("data"));
        return path.equals("charts/intraday") ? result : result.getJSONObject("data");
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
