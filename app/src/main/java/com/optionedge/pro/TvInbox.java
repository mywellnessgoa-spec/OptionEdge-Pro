package com.optionedge.pro;

import android.content.*;
import android.util.Base64;
import java.io.*;
import java.net.URL;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class TvInbox {
  static final String KEY = "optionedge.tradingview";

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences(KEY, 0);
  }

  static boolean linked(Context c) {
    return prefs(c).contains("data");
  }

  private static long next, checked;
  private static boolean busy, failed;

  static synchronized void clear(Context c) {
    prefs(c).edit().clear().apply();
    checked = next = 0;
    failed = false;
  }

  static synchronized void pair(Context c, String config) throws Exception {
    JSONObject o = new JSONObject(config);
    Book.check(
        o.getString("url").matches("https://[A-Za-z0-9.-]+/signals")
            && o.getString("token").matches("[A-Za-z0-9_-]{43}"),
        "Invalid setup");
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.ENCRYPT_MODE, LocalSession.load(KEY, true));
    byte[] data = cipher.doFinal(config.getBytes("UTF-8"));
    clear(c);
    prefs(c)
        .edit()
        .putString("iv", Base64.encodeToString(cipher.getIV(), 2))
        .putString("data", Base64.encodeToString(data, 2))
        .apply();
    poll(c);
  }

  static JSONObject validate(JSONObject x) throws Exception {
    Book.check(
        x.length() == 6
            && "NSE:NIFTY".equals(x.get("symbol"))
            && x.getString("action").matches("buy|sell")
            && x.getString("position").matches("long|short|flat")
            && x.getString("interval").matches("[1-9][0-9]{0,3}|[DWM]")
            && x.get("price") instanceof Number
            && ManagementRisk.finite(x.getDouble("price"))
            && x.getDouble("price") > 0
            && x.getLong("time") > 0,
        "Invalid signal");
    return x;
  }

  static JSONObject latest(Context c) {
    try {
      return validate(new JSONObject(prefs(c).getString("last", "{}")));
    } catch (Exception e) {
      return null;
    }
  }

  static boolean fresh(JSONObject x) {
    long age = System.currentTimeMillis() - x.optLong("time");
    return age >= -5000 && age <= 120000;
  }

  static synchronized String status(Context c) {
    if (!linked(c)) return "Set up webhook";
    if (failed) return "Relay unreachable or invalid";
    if (checked == 0 || System.currentTimeMillis() - checked > 30000) return "Checking relay…";
    return latest(c) == null ? "Connected  ·  Waiting for first fill" : "Relay connected";
  }

  static synchronized void attach(Context c, JSONObject request) throws Exception {
    request.remove("tradingView");
    JSONObject x = latest(c);
    if (x != null
        && linked(c)
        && !failed
        && checked > 0
        && System.currentTimeMillis() - checked <= 30000
        && fresh(x)) request.put("tradingView", x);
  }

  static synchronized void poll(Context context) {
    Context c = context.getApplicationContext();
    long now = android.os.SystemClock.elapsedRealtime();
    if (!linked(c) || busy || now < next) return;
    busy = true;
    next = now + 8000;
    SharedPreferences p = prefs(c);
    String data = p.getString("data", ""), iv = p.getString("iv", "");
    new Thread(
            () -> {
              HttpsURLConnection h = null;
              try {
                Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    LocalSession.load(KEY, false),
                    new GCMParameterSpec(128, Base64.decode(iv, 2)));
                JSONObject config =
                    new JSONObject(new String(cipher.doFinal(Base64.decode(data, 2)), "UTF-8"));
                h = (HttpsURLConnection) new URL(config.getString("url")).openConnection();
                h.setInstanceFollowRedirects(false);
                h.setUseCaches(false);
                h.setConnectTimeout(4000);
                h.setReadTimeout(4000);
                h.setRequestProperty("Authorization", "Bearer " + config.getString("token"));
                Book.check(h.getResponseCode() == 200, "Relay failed");
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (InputStream input = h.getInputStream()) {
                  byte[] buf = new byte[512];
                  int n;
                  while ((n = input.read(buf)) != -1) {
                    Book.check(out.size() + n <= 2048, "Too large");
                    out.write(buf, 0, n);
                  }
                }
                JSONObject x = new JSONObject(out.toString("UTF-8"));
                synchronized (TvInbox.class) {
                  if (!data.equals(p.getString("data", ""))) return;
                  JSONObject old = latest(c);
                  if (x.length() > 0) {
                    validate(x);
                    // The receiver checks freshness on arrival. Fetch old fills for display after
                    // reconnect, with the two-minute window still enforced for AI exports.
                    if (x.getLong("time") <= System.currentTimeMillis()+5000
                        && (old == null || x.getLong("time") > old.getLong("time")))
                      p.edit().putString("last", x.toString()).apply();
                  }
                  checked = System.currentTimeMillis();
                  failed = false;
                }
              } catch (Exception e) {
                synchronized (TvInbox.class) {
                  if (data.equals(p.getString("data", ""))) failed = true;
                }
              } finally {
                if (h != null) h.disconnect();
                synchronized (TvInbox.class) {
                  busy = false;
                }
              }
            })
        .start();
  }
}
