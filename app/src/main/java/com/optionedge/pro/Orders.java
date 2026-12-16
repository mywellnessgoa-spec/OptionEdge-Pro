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
      Book.check(
          ManagementRisk.finite(margin, balance) && margin >= 0 && balance >= margin,
          "Insufficient margin");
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

  static final class Dhan implements Broker {
    final String token;

    Dhan(String token) {
      this.token = token;
    }

    JSONObject call(String path, JSONObject body) throws Exception {
      HttpURLConnection h =
          (HttpURLConnection) new URL("https://api.dhan.co/v2/" + path).openConnection();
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

    public String place(JSONObject o) throws Exception {
      throw new SecurityException("Unverified broker submission disabled");
    }
  }
}
