package com.optionedge.pro;

import java.util.*;
import org.json.*;

public class ArchiveTest {
  public static void main(String[] args) throws Exception {
    JSONObject state =
        new JSONObject()
            .put("id", "test-basket")
            .put("strategyName", "=bad,formula")
            .put("last", 66599999)
            .put("net", 100)
            .put("versions", new JSONArray().put(new JSONObject().put("approved", 1)));
    state.put("dailyMarks", PaperArchive.marks(state));
    PaperReview.recordDay(state, 66600000);
    state.put("last", 66600000).put("net", 60);
    Map<Long, PaperArchive.Day> days = PaperArchive.days(Collections.singletonList(state));
    assert days.size() == 2 && days.get(0L).net == 100 && days.get(1L).net == -40;
    assert PaperArchive.csv(Collections.singletonList(state)).contains("'=bad,formula");
    java.io.ByteArrayOutputStream xlsx = new java.io.ByteArrayOutputStream();
    PaperArchive.excel(Collections.singletonList(state), 1, 1, xlsx);
    try (java.util.zip.ZipInputStream zip =
        new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(xlsx.toByteArray()))) {
      int count = 0;
      for (java.util.zip.ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
        byte[] xml = zip.readAllBytes();
        javax.xml.parsers.DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(new java.io.ByteArrayInputStream(xml));
        if (entry.getName().endsWith("sheet1.xml")) {
          String text = new String(xml, "UTF-8");
          assert text.contains("-40.0") && !text.contains("1970-01-01") && !text.contains("<f>");
        }
        count++;
      }
      assert count == 5;
    }
    assert !PaperArchive.csv(Collections.singletonList(state), 1, 1).contains("1970-01-01");
    System.out.println("PASS filtered spreadsheet XML and CSV");
    JSONObject start =
        new JSONObject()
            .put("fee", 2)
            .put("costs", 2)
            .put("status", "OPEN")
            .put("legs", new JSONArray().put(1))
            .put("realized", 0)
            .put("versions", state.getJSONArray("versions"))
            .put("last", 100)
            .put("net", 10)
            .put("openingNet", 0);
    PaperArchive.record(start, start);
    assert PaperArchive.metrics(start, "0").getDouble("gross") == 14;
    JSONObject close =
        new JSONObject(start.toString())
            .put("last", 66600000)
            .put("status", "MANUAL")
            .put("costs", 4)
            .put("realized", 25)
            .put("net", 21)
            .put("openingNet", 10);
    PaperArchive.record(start, close);
    JSONObject summary = PaperArchive.metrics(close, "1");
    assert summary.getDouble("net") == 11
        && summary.getDouble("costs") == 0
        && summary.getDouble("openChange") == -14;
    assert summary.getDouble("gross") == 11 && summary.getDouble("realized") == 25;
    System.out.println("PASS overnight realized, open P&L and fee reconciliation");
    String password = "fixture-password";
    byte[] data = state.toString().getBytes("UTF-8");
    byte[] encrypted = PaperArchive.crypt(data, password.toCharArray(), true);
    assert Arrays.equals(data, PaperArchive.crypt(encrypted, password.toCharArray(), false));
    encrypted[32] ^= 1;
    try {
      PaperArchive.crypt(encrypted, password.toCharArray(), false);
      throw new AssertionError();
    } catch (javax.crypto.AEADBadTagException expected) {
    }
    System.out.println(
        "PASS daily basket history, CSV formula escaping, encrypted round trip and tamper"
            + " rejection");
  }
}
