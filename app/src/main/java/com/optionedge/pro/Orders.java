package com.optionedge.pro;

import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

/** No UI enables submission. Each call advances at most one order. */
final class Orders {
  interface Journal {
    boolean reserve(String id, String payload) throws Exception;

    void update(String id, String state, int filled) throws Exception;
  }

  interface Broker {
    double available() throws Exception;

    double margin(JSONObject order) throws Exception;

    String place(JSONObject order) throws Exception;

    JSONObject find(String id) throws Exception;
  }

  static String advance(JSONObject o, Journal log, Broker broker) throws Exception {
    String id = o.getString("correlationId");
    int qty = o.getInt("quantity");
    Book.check(
        id.matches("[A-Za-z0-9_-]{1,30}") && qty > 0 && qty == Book.positive(o, "quantity"),
        "Invalid order");
    JSONObject row = broker.find(id);
    if (row == null) {
      double margin = broker.margin(o), balance = broker.available();
      boolean sufficient=ManagementRisk.finite(margin,balance)&&margin>=0&&balance>=margin;
      if(broker instanceof Dhan)((Dhan)broker).verify.verify(o,sufficient);
      Book.check(sufficient,"Insufficient margin");
      if (!log.reserve(id, o.toString())) return "RECONCILE";
      try {
        String ref = broker.place(o);
        Book.check(ref != null && !ref.isEmpty(), "Missing order id");
        log.update(id, "SUBMITTED", 0);
      } catch (Exception ambiguous) {
        log.update(id, "UNKNOWN", 0);
        return "RECONCILE";
      }
      return "SUBMITTED";
    }
    for (String k :
        new String[] {
          "correlationId",
          "securityId",
          "transactionType",
          "exchangeSegment",
          "productType",
          "quantity",
          "dhanClientId"
        }) Book.check(row.get(k).toString().equals(o.get(k).toString()), "Order mismatch: " + k);
    int filled = row.getInt("filledQty");
    Book.check(
        filled >= 0 && filled <= qty && filled == Book.number(row, "filledQty"), "Invalid fill");
    String status = row.getString("orderStatus");
    String state;
    if ("TRADED".equals(status) && filled == qty) state = "FILLED";
    else if (Arrays.asList("CANCELLED", "REJECTED", "EXPIRED").contains(status))
      state = filled == 0 ? "STOPPED" : "PARTIAL_STOPPED";
    else if (filled > 0 && filled < qty) state = "PARTIAL";
    else state = "RECONCILE";
    log.reserve(id, o.toString());
    log.update(id, state, filled);
    return state;
  }

  // One immutable sandbox rehearsal per basket position, independent of plan version.
  static JSONArray batch(JSONObject basket, String client) throws Exception {
    Book.check(
        "OPEN".equals(basket.getString("status")) && !client.trim().isEmpty(),
        "Check sandbox client and open basket");
    JSONArray legs = basket.getJSONArray("legs"), orders = new JSONArray();
    JSONObject ids = basket.getJSONObject("quotes").getJSONObject("ids");
    for (String side : new String[] {"BUY", "SELL"})
      for (int i = 0; i < legs.length(); i++) {
        JSONObject leg = legs.getJSONObject(i);
        if (!side.equals(leg.getString("side"))) continue;
        String seed =
            client
                + "-"
                + basket.getString("id")
                + "-"
                + basket.getJSONArray("events").length()
                + "-"
                + i;
        String id =
            UUID.nameUUIDFromBytes(seed.getBytes("UTF-8"))
                .toString()
                .replace("-", "")
                .substring(0, 30);
        orders.put(
            new JSONObject()
                .put("dhanClientId", client)
                .put("correlationId", id)
                .put("transactionType", side)
                .put("exchangeSegment", "NSE_FNO")
                .put("productType", "INTRADAY")
                .put("orderType", "LIMIT")
                .put("validity", "DAY")
                .put("securityId", Long.toString(ids.getLong(Book.key(leg))))
                .put("quantity", Math.abs(Book.units(leg)))
                .put("price", Book.positive(leg, "premium"))
                .put("triggerPrice", 0));
      }
    return orders;
  }

  static String progress(JSONArray batch, Journal journal, Broker broker) throws Exception {
    for (int i = 0; i < batch.length(); i++) {
      String state = advance(batch.getJSONObject(i), journal, broker);
      if (!"FILLED".equals(state)) return "Leg " + (i + 1) + " / " + batch.length() + " • " + state;
    }
    return "All " + batch.length() + " fills reconciled";
  }

  interface Transport {
    JSONObject call(String path, JSONObject body) throws Exception;
  }

  interface SubmissionCheck { void verify(JSONObject order,boolean margin) throws Exception; }

  static final class Dhan implements Broker {
    final Transport transport;
    private final SubmissionCheck verify;

    Dhan(String token,SubmissionCheck verify) {
      this(new Sandbox(token),verify);
    }

    Dhan(Transport t) {
      this(t,(order,margin)->{});
    }

    Dhan(Transport t,SubmissionCheck verify) {
      transport=t;
      this.verify=java.util.Objects.requireNonNull(verify);
    }

    JSONObject call(String path, JSONObject body) throws Exception {
      return transport.call(path, body);
    }

    private static final class Sandbox implements Transport {
      final String token;

      Sandbox(String token) {
        this.token = token;
      }

      public JSONObject call(String path, JSONObject body) throws Exception {
        HttpURLConnection h =
            (HttpURLConnection) new URL("https://sandbox.dhan.co/v2/" + (path.startsWith("cancel/")?"orders/"+path.substring(7):path)).openConnection();
        try {
          h.setConnectTimeout(5000);
          h.setReadTimeout(8000);
          h.setInstanceFollowRedirects(false);
          h.setRequestProperty("access-token", token);
          h.setRequestProperty("Content-Type", "application/json");
          if (body != null) {
            byte[] bytes = body.toString().getBytes("UTF-8");
            h.setRequestMethod("POST");
            h.setDoOutput(true);
            h.setFixedLengthStreamingMode(bytes.length);
            try (OutputStream os = h.getOutputStream()) {
              os.write(bytes);
            }
          }
          if(body==null&&path.startsWith("cancel/"))h.setRequestMethod("DELETE");
          int status = h.getResponseCode();
          if (status == 404 && path.startsWith("orders/external/")) return null;
          if (status < 200 || status >= 300) throw new IOException("Broker HTTP " + status);
          try (Scanner sc = new Scanner(h.getInputStream(), "UTF-8")) {
            return new JSONObject(sc.useDelimiter("\\A").next());
          }
        } finally {
          h.disconnect();
        }
      }
    }

    public JSONObject find(String id) throws Exception {
      return call("orders/external/" + id, null);
    }

    public double available() throws Exception {
      return Book.number(call("fundlimit", null), "availabelBalance");
    }

    public double margin(JSONObject o) throws Exception {
      JSONObject m = new JSONObject();
      for (String k :
          new String[] {
            "dhanClientId",
            "exchangeSegment",
            "transactionType",
            "quantity",
            "productType",
            "securityId",
            "price",
            "triggerPrice"
          }) m.put(k, o.get(k));
      return Book.number(call("margincalculator", m), "totalMargin");
    }

    void cancelOutstanding(JSONArray owned) throws Exception {
      Exception failure=null;
      for(int i=0;i<owned.length();i++){
        try{
          JSONObject expected=owned.getJSONObject(i);
          JSONObject order=find(expected.getString("correlationId"));
          if(order==null)continue;
          String id=order.optString("orderId");
          String status=order.optString("orderStatus");
          if(id.matches("[A-Za-z0-9_-]{1,40}") &&
              Arrays.asList("TRANSIT","PENDING","PART_TRADED","PARTIAL").contains(status))
            call("cancel/"+id,null);
        }catch(Exception error){failure=error;}
      }
      if(failure!=null)throw failure;
    }

    public String place(JSONObject o) throws Exception {
      verify.verify(o,true);
      return call("orders", o).getString("orderId");
    }
  }
}
