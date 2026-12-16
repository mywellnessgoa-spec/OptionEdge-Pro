package com.optionedge.pro;

import android.app.*;
import android.widget.*;
import java.net.*;
import java.util.*;
import org.json.*;

final class BrokerPanel {
  static final String[] names = {"Dhan", "Zerodha", "Upstox", "FYERS", "Groww", "Angel One"};
  static final String[] paths = {
    "",
    "https://api.kite.trade/user/profile",
    "https://api.upstox.com/v2/user/profile",
    "https://api-t1.fyers.in/api/v3/profile",
    "https://api.groww.in/v1/user/detail",
    "https://apiconnect.angelone.in/rest/secure/angelbroking/user/v1/getProfile"
  };

  static String selected(MainActivity a) {
    return a.getSharedPreferences("reviews", 0).getString("broker", "Dhan");
  }

  static void show(MainActivity a) {
    String[] rows = names.clone();
    for (int i = 0; i < rows.length; i++) {
      rows[i] +=
          (names[i].equals(selected(a)) ? "  ✓" : "")
              + "\n"
              + (i == 0
                  ? "Market data · " + (Monitor.running ? "monitor running" : "monitor off")
                  : a.brokerChecks.containsKey(i) ? a.brokerChecks.get(i) : "Profile not checked");
    }
    new AlertDialog.Builder(a)
        .setTitle("Broker accounts · paper only")
        .setItems(
            rows,
            (d, i) -> {
              new AlertDialog.Builder(a)
                  .setTitle(names[i])
                  .setMessage(
                      "Dhan supplies all market data. Your preferred broker is saved for planning."
                          + " Live routing is locked. Account checks use read-only profile requests"
                          + " and discard credentials after the check.")
                  .setPositiveButton(
                      "Set preferred",
                      (x, y) -> {
                        a.getSharedPreferences("reviews", 0)
                            .edit()
                            .putString("broker", names[i])
                            .apply();
                        show(a);
                      })
                  .setNeutralButton(
                      i == 0 ? "Dhan settings" : "Check profile",
                      (x, y) -> {
                        if (i == 0) a.show(3);
                        else check(a, i);
                      })
                  .setNegativeButton("Cancel", null)
                  .show();
            })
        .show();
  }

  static EditText field(MainActivity a, LinearLayout body, String name) {
    EditText e = new EditText(a);
    e.setHint(name);
    e.setSingleLine(true);
    e.setSaveEnabled(false);
    if (android.os.Build.VERSION.SDK_INT >= 26)
      e.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
    body.addView(e);
    return e;
  }

  static void check(MainActivity a, int i) {
    LinearLayout body = new LinearLayout(a);
    body.setOrientation(LinearLayout.VERTICAL);
    body.setPadding(a.dp(20), 0, a.dp(20), 0);
    ScrollView sc = new ScrollView(a);
    sc.addView(body);
    EditText key =
        i == 1 || i == 3 || i == 5 ? field(a, body, i == 3 ? "App ID" : "API key") : null;
    EditText token = field(a, body, "Access token");
    token.setInputType(129);
    EditText[] extra = new EditText[3];
    if (i == 5) {
      String[] labels = {"Client local IP", "Client public IP", "Client MAC address"};
      for (int j = 0; j < 3; j++) extra[j] = field(a, body, labels[j]);
    }
    new AlertDialog.Builder(a)
        .setTitle(names[i] + " · read only")
        .setView(sc)
        .setMessage(
            "Send these fields directly to "
                + URI.create(paths[i]).getHost()
                + " for one profile check. No password or PIN.")
        .setNegativeButton("Cancel", null)
        .setPositiveButton(
            "Check",
            (x, y) -> {
              String k = key == null ? "" : key.getText().toString().trim(),
                  t = token.getText().toString().trim();
              String[] values = new String[3];
              for (int j = 0; j < 3; j++)
                if (extra[j] != null) values[j] = extra[j].getText().toString().trim();
              if (t.isEmpty()
                  || key != null && k.isEmpty()
                  || i == 5 && Arrays.asList(values).contains("")) {
                a.warn(new Exception("Complete all fields"));
                return;
              }
              a.brokerChecks.put(i, "Checking…");
              new Thread(
                      () -> {
                        String message;
                        try {
                          profile(i, k, t, values);
                          message =
                              "Verified at "
                                  + android.text.format.DateFormat.getTimeFormat(a)
                                      .format(new Date());
                        } catch (Exception e) {
                          message = "Check failed · verify session or network";
                        }
                        String result = message;
                        a.runOnUiThread(
                            () -> {
                              if (!a.isDestroyed()) {
                                a.brokerChecks.put(i, result);
                                Toast.makeText(a, names[i] + " · " + result, Toast.LENGTH_LONG)
                                    .show();
                              }
                            });
                      })
                  .start();
            })
        .show();
  }

  static boolean accepted(int i, JSONObject response) {
    if (i == 5) return response.optBoolean("status") && response.optJSONObject("data") != null;
    if (i == 3)
      return "ok".equals(response.optString("s")) && response.optJSONObject("data") != null;
    return "success".equalsIgnoreCase(response.optString("status"))
        && response.optJSONObject(i == 4 ? "payload" : "data") != null;
  }

  private static void profile(int i, String k, String t, String[] v) throws Exception {
    URL url = new URL(paths[i]);
    HttpURLConnection h = (HttpURLConnection) url.openConnection();
    try {
      h.setInstanceFollowRedirects(false);
      h.setUseCaches(false);
      h.setConnectTimeout(6000);
      h.setReadTimeout(8000);
      h.setRequestProperty("Accept", "application/json");
      h.setRequestProperty("Content-Type", "application/json");
      h.setRequestProperty(
          "Authorization", i == 1 ? "token " + k + ":" + t : i == 3 ? k + ":" + t : "Bearer " + t);
      if (i == 1) h.setRequestProperty("X-Kite-Version", "3");
      if (i == 4) h.setRequestProperty("X-API-VERSION", "1.0");
      if (i == 5) {
        h.setRequestProperty("X-PrivateKey", k);
        h.setRequestProperty("X-UserType", "USER");
        h.setRequestProperty("X-SourceID", "WEB");
        h.setRequestProperty("X-ClientLocalIP", v[0]);
        h.setRequestProperty("X-ClientPublicIP", v[1]);
        h.setRequestProperty("X-MACAddress", v[2]);
      }
      Book.check(h.getResponseCode() == 200, "Access failed");
      try (Scanner in = new Scanner(h.getInputStream(), "UTF-8")) {
        Book.check(
            accepted(i, new JSONObject(in.useDelimiter("\\A").next())), "Profile unavailable");
      }
    } finally {
      h.disconnect();
    }
  }
}
