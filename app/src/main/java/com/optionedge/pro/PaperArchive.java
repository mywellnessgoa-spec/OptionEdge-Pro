package com.optionedge.pro;

import java.io.*;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.*;

final class PaperArchive {
  static final int LIMIT = 32 * 1024 * 1024;

  static byte[] crypt(byte[] input, char[] password, boolean encrypt) throws Exception {
    try {
      Book.check(password.length >= 10, "Use at least 10 characters");
      byte[] salt = new byte[16], nonce = new byte[12];
      if (encrypt) {
        SecureRandom rand = new SecureRandom();
        rand.nextBytes(salt);
        rand.nextBytes(nonce);
      } else {
        Book.check(input.length >= 44, "Invalid backup");
        System.arraycopy(input, 0, salt, 0, 16);
        System.arraycopy(input, 16, nonce, 0, 12);
      }
      PBEKeySpec spec = new PBEKeySpec(password, salt, 600000, 256);
      byte[] key =
          SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
      spec.clearPassword();
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(
          encrypt ? Cipher.ENCRYPT_MODE : Cipher.DECRYPT_MODE,
          new SecretKeySpec(key, "AES"),
          new GCMParameterSpec(128, nonce));
      Arrays.fill(key, (byte) 0);
      if (!encrypt) return cipher.doFinal(input, 28, input.length - 28);
      Book.check(input.length <= LIMIT - 44, "Backup exceeds 32 MB");
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      out.write(salt);
      out.write(nonce);
      out.write(cipher.doFinal(input));
      return out.toByteArray();
    } finally {
      Arrays.fill(password, '\0');
    }
  }

  static double charges(JSONObject state) throws JSONException {
    return Book.sum(
        state.getDouble("costs"),
        "OPEN".equals(state.getString("status"))
            ? Book.times(state.getDouble("fee"), state.getJSONArray("legs").length())
            : 0);
  }

  static void record(JSONObject prior, JSONObject next) throws JSONException {
    long day = PaperReview.day(next.getLong("last"));
    String key = Long.toString(day);
    JSONObject history = next.optJSONObject("performance");
    if (history == null) {
      history = new JSONObject();
      next.put("performance", history);
    }
    JSONObject row = history.optJSONObject(key);
    if (row == null) {
      boolean entry = PaperReview.day(PaperReview.approved(next, 1)) == day;
      if (!entry && (prior.optLong("last") == 0 || PaperReview.day(prior.getLong("last")) >= day))
        return;
      row =
          new JSONObject()
              .put("baseCharges", entry ? 0 : charges(prior))
              .put("baseRealized", entry ? 0 : prior.getDouble("realized"));
      history.put(key, row);
    }
    if (!next.has("openingNet")) return;
    double net = Book.sum(next.getDouble("net"), -next.getDouble("openingNet"));
    double costs = Book.sum(charges(next), -row.getDouble("baseCharges"));
    double gross = Book.sum(net, costs),
        real = Book.sum(next.getDouble("realized"), -row.getDouble("baseRealized"));
    double peak = Math.max(net, row.optDouble("peak", 0));
    row.put("peak", peak)
        .put("low", Math.min(net, row.optDouble("low", 0)))
        .put("drawdown", Math.max(row.optDouble("drawdown", 0), Book.sum(peak, -net)))
        .put("gross", gross)
        .put("realized", real)
        .put("openChange", Book.sum(gross, -real))
        .put("costs", costs)
        .put("net", net)
        .put("last", next.getLong("last"));
  }

  static JSONObject metrics(JSONObject state, String key) {
    JSONObject h = state.optJSONObject("performance");
    return h == null ? null : h.optJSONObject(key);
  }

  static JSONObject marks(JSONObject s) throws JSONException {
    JSONObject result = new JSONObject(s.optString("dailyMarks", "{}"));
    long last = s.optLong("last");
    if (last > 0) {
      long day = PaperReview.day(last);
      double base =
          s.optDouble(
              "openingNet", PaperReview.day(PaperReview.approved(s, 1)) == day ? 0 : Double.NaN);
      double net = s.optDouble("net", Double.NaN);
      result.put(
          "" + day, ManagementRisk.finite(base, net) ? Book.sum(net, -base) : JSONObject.NULL);
    }
    return result;
  }

  static String iso(long day) {
    java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
    f.setTimeZone(TimeZone.getTimeZone("UTC"));
    return f.format(new Date(day * 86400000L));
  }

  static final class Day {
    double net;
    boolean incomplete;
    String details = "";

    void add(String name, double value) {
      if (ManagementRisk.finite(value)) net = Book.sum(net, value);
      else incomplete = true;
      details += name + "    " + money(value) + "\n";
    }

    String amount() {
      return incomplete ? "Incomplete" : money(net);
    }
  }

  static String money(double n) {
    return ManagementRisk.finite(n) ? String.format(Locale.US, "₹%+,.2f", n) : "—";
  }

  static Map<Long, Day> days(List<JSONObject> states) throws JSONException {
    return days(states, "net");
  }

  static Map<Long, Day> days(List<JSONObject> states, String metric) throws JSONException {
    Map<Long, Day> rows = new TreeMap<>();
    for (JSONObject s : states) {
      JSONObject marks = marks(s);
      for (Iterator<String> it = marks.keys(); it.hasNext(); ) {
        String key = it.next();
        long day = Long.parseLong(key);
        if (!rows.containsKey(day)) rows.put(day, new Day());
        JSONObject m = metrics(s, key);
        double value =
            "net".equals(metric)
                ? marks.optDouble(key, Double.NaN)
                : m == null ? Double.NaN : m.optDouble(metric, Double.NaN);
        rows.get(day).add(s.optString("strategyName", s.getString("id")), value);
      }
    }
    return rows;
  }

  static String csv(List<JSONObject> states) throws JSONException {
    return csv(states, Long.MIN_VALUE, Long.MAX_VALUE);
  }

  static void excel(List<JSONObject> states, long from, long to, OutputStream stream)
      throws Exception {
    java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(stream);
    String root = "http://schemas.openxmlformats.org/";
    String office = root + "officeDocument/2006/relationships";
    String sheet = root + "spreadsheetml/2006/main";
    String rel =
        "<Relationships xmlns='"
            + root
            + "package/2006/relationships'><Relationship Id='rId1' Type='"
            + office
            + "/";
    add(
        zip,
        "[Content_Types].xml",
        "<Types xmlns='"
            + root
            + "package/2006/content-types'><Default Extension='rels'"
            + " ContentType='application/vnd.openxmlformats-package.relationships+xml'/><Override"
            + " PartName='/xl/workbook.xml'"
            + " ContentType='application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml'/><Override"
            + " PartName='/xl/worksheets/sheet1.xml'"
            + " ContentType='application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml'/></Types>");
    add(zip, "_rels/.rels", rel + "officeDocument' Target='xl/workbook.xml'/></Relationships>");
    add(
        zip,
        "xl/workbook.xml",
        "<workbook xmlns='"
            + sheet
            + "' xmlns:r='"
            + office
            + "'><sheets><sheet name='Paper results' sheetId='1'"
            + " r:id='rId1'/></sheets></workbook>");
    add(
        zip,
        "xl/_rels/workbook.xml.rels",
        rel + "worksheet' Target='worksheets/sheet1.xml'/></Relationships>");
    StringBuilder xml =
        new StringBuilder(
            "<worksheet xmlns='"
                + sheet
                + "'><cols><col min='1' max='4' width='26'"
                + " customWidth='1'/></cols><sheetData><row>");
    for (String x :
        new String[] {
          "Date IST",
          "Basket ID",
          "Strategy",
          "Net INR",
          "Gross INR",
          "Realized gross",
          "Open change",
          "Costs",
          "Peak",
          "Low",
          "Drawdown"
        }) xml.append(cell(x));
    xml.append("</row>");
    for (JSONObject s : states) {
      JSONObject values = marks(s);
      for (Iterator<String> it = values.keys(); it.hasNext(); ) {
        String k = it.next();
        long day = Long.parseLong(k);
        if (day < from || day > to) continue;
        xml.append("<row>")
            .append(cell(iso(day)))
            .append(cell(s.getString("id")))
            .append(cell(s.optString("strategyName", "NIFTY")));
        if (!values.isNull(k)) xml.append("<c><v>").append(values.getDouble(k)).append("</v></c>");
        else xml.append("<c/>");
        JSONObject item = metrics(s, k);
        if (item != null)
          for (String metric : "gross realized openChange costs peak low drawdown".split(" "))
            xml.append("<c><v>").append(item.getDouble(metric)).append("</v></c>");
        xml.append("</row>");
      }
    }
    add(zip, "xl/worksheets/sheet1.xml", xml.append("</sheetData></worksheet>").toString());
    zip.finish();
    zip.flush();
  }

  private static String cell(String s) {
    return "<c t='inlineStr'><is><t>"
        + s.replaceAll("[\\p{Cntrl}]", " ")
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        + "</t></is></c>";
  }

  private static void add(java.util.zip.ZipOutputStream zip, String path, String content)
      throws IOException {
    zip.putNextEntry(new java.util.zip.ZipEntry(path));
    zip.write(content.getBytes("UTF-8"));
    zip.closeEntry();
  }

  static String csv(List<JSONObject> states, long from, long to) throws JSONException {
    StringBuilder out =
        new StringBuilder(
            "date_ist,mode,basket_id,strategy,net_inr,gross_inr,realized_gross,open_change,costs,peak,low,drawdown\r\n");
    for (JSONObject s : states) {
      JSONObject marks = marks(s);
      for (Iterator<String> it = marks.keys(); it.hasNext(); ) {
        String key = it.next();
        if (Long.parseLong(key) < from || Long.parseLong(key) > to) continue;
        out.append(iso(Long.parseLong(key)))
            .append(",Paper,")
            .append(field(s.getString("id")))
            .append(",")
            .append(field(s.optString("strategyName", "NIFTY")))
            .append(",")
            .append(marks.isNull(key) ? "" : String.valueOf(marks.getDouble(key)));
        JSONObject item = metrics(s, key);
        for (String metric : "gross realized openChange costs peak low drawdown".split(" "))
          out.append(",").append(item == null ? "" : item.optString(metric, ""));
        out.append("\r\n");
      }
    }
    return out.toString();
  }

  private static String field(String x) {
    String v = x.replaceAll("[\\p{Cntrl}]", " ").trim();
    if (v.matches("^[=+@-].*")) v = "'" + v;
    return "\"" + v.replace("\"", "\"\"") + "\"";
  }
}
