package com.optionedge.pro;

import android.app.*;
import android.content.*;
import android.util.Base64;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.*;

final class LocalFiles {
  static final ExecutorService worker = Executors.newSingleThreadExecutor();

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("backups", 0);
  }

  static File dir(Context c, String type) {
    return c.getDir(type, 0);
  }

  static File[] files(Context c, String type) {
    File[] files =
        dir(c, type).listFiles(f -> f.getName().endsWith(type.equals("copies") ? ".oep" : ".json"));
    if (files == null) return new File[0];
    Arrays.sort(files, Collections.reverseOrder());
    return files;
  }

  static long size(File[] files) {
    long bytes = 0;
    for (File f : files) bytes += f.length();
    return bytes;
  }

  static void write(File path, byte[] data) throws Exception {
    android.util.AtomicFile file = new android.util.AtomicFile(path);
    FileOutputStream out = file.startWrite();
    try {
      out.write(data);
      file.finishWrite(out);
    } catch (Exception e) {
      file.failWrite(out);
      throw e;
    }
  }

  static void journal(Context c, String kind, String data) {
    Context app = c.getApplicationContext();
    worker.execute(
        () -> {
          try {
            String name =
                System.currentTimeMillis() + "-" + kind + "-" + UUID.randomUUID() + ".json";
            write(new File(dir(app, "research"), name), data.getBytes("UTF-8"));
          } catch (Exception e) {
            prefs(app).edit().putString("error", "Research save failed").apply();
          }
        });
  }

  static void prune(Context c) {
    long before = System.currentTimeMillis() - prefs(c).getInt("keep", 90) * 86400000L;
    for (File f : files(c, "research"))
      if (f.getName().contains("-market-") && f.lastModified() < before) f.delete();
  }

  static long bucket(long now) {
    return (long) Math.floor((now - 37800000L) / 86400000.0);
  }

  static synchronized void daily(Context c, boolean force) {
    Context app = c.getApplicationContext();
    SharedPreferences p = prefs(app);
    long day = bucket(System.currentTimeMillis());
    if (!p.contains("password")
        || !force
            && (p.getLong("day", -1) == day
                || System.currentTimeMillis() - p.getLong("attempt", 0) < 900000)) return;
    p.edit().putLong("attempt", System.currentTimeMillis()).apply();
    worker.execute(
        () -> {
          try {
            if (!p.contains("password")) return;
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(
                Cipher.DECRYPT_MODE,
                LocalSession.backupKey(false),
                new GCMParameterSpec(128, Base64.decode(p.getString("iv", ""), 2)));
            char[] password =
                new String(cipher.doFinal(Base64.decode(p.getString("password", ""), 2)), "UTF-8")
                    .toCharArray();
            byte[] bytes = PaperArchive.crypt(pack(app, Ledger.get(app).list()), password, true);
            write(new File(dir(app, "copies"), PaperArchive.iso(day) + ".oep"), bytes);
            File[] copies = files(app, "copies");
            for (int i = 30; i < copies.length; i++) copies[i].delete();
            p.edit()
                .putLong("day", day)
                .putLong("success", System.currentTimeMillis())
                .remove("error")
                .apply();
            if (force) toast(app, "Local backup saved");
          } catch (Exception ex) {
            p.edit().putString("error", "Backup failed · check space and size").apply();
            toast(app, "Backup failed · check storage settings");
          }
        });
  }

  static void toast(Context c, String label) {
    new android.os.Handler(android.os.Looper.getMainLooper())
        .post(() -> Toast.makeText(c, label, Toast.LENGTH_LONG).show());
  }

  static byte[] pack(Context c, List<JSONObject> states) throws Exception {
    return new JSONObject()
        .put("format", "paper-v1")
        .put("baskets", new JSONArray(states))
        .put("drafts", new JSONObject(c.getSharedPreferences("drafts", 0).getAll()))
        .put("preferences", new JSONObject(c.getSharedPreferences("reviews", 0).getAll()))
        .toString()
        .getBytes("UTF-8");
  }

  static void restore(MainActivity a, JSONObject backup) throws Exception {
    Book.check("paper-v1".equals(backup.getString("format")), "Unknown archive");
    JSONObject drafts = backup.optJSONObject("drafts"),
        settings = backup.optJSONObject("preferences");
    SharedPreferences saved = a.getSharedPreferences("drafts", 0);
    SharedPreferences.Editor draftEditor = saved.edit(),
        options = a.getSharedPreferences("reviews", 0).edit();
    if (drafts != null)
      for (Iterator<String> it = drafts.keys(); it.hasNext(); ) {
        String name = it.next();
        JSONObject draft = new JSONObject(drafts.getString(name));
        draft.getJSONArray("legs");
        if (!saved.contains(name)) draftEditor.putString(name, draft.toString());
      }
    if (settings != null) {
      for (String key : "adaptive expiry adjust compact contrast private".split(" "))
        if (settings.has(key)) options.putBoolean(key, settings.getBoolean(key));
      for (String key : "minutes min max".split(" "))
        if (settings.has(key)) {
          int v = settings.getInt(key);
          Book.check(Arrays.asList(15, 30, 60, 90, 120).contains(v), "Invalid interval");
          options.putInt(key, v);
        }
      if (settings.has("sensitivity")) {
        int v = settings.getInt("sensitivity");
        Book.check(v >= 0 && v <= 2, "Invalid sensitivity");
        options.putInt("sensitivity", v);
      }
      String broker = settings.optString("broker");
      if (Arrays.asList(BrokerPanel.names).contains(broker)) options.putString("broker", broker);
    }
    a.ledger.restore(backup.getJSONArray("baskets"));
    draftEditor.apply();
    options.apply();
  }

  static void configure(MainActivity a) {
    SharedPreferences p = prefs(a);
    EditText pass = new EditText(a);
    pass.setInputType(129);
    pass.setHint("At least 10 characters");
    pass.setSaveEnabled(false);
    AlertDialog.Builder dlg =
        new AlertDialog.Builder(a)
            .setTitle("Daily local backups")
            .setMessage(
                "Keep 30 encrypted copies in private app storage. Runs around 16:00 IST while"
                    + " active or on next use. Download copies before uninstalling. Your password"
                    + " is protected with Android Keystore. Keep it for restore.")
            .setView(pass)
            .setNegativeButton("Cancel", null)
            .setPositiveButton(
                "Enable & save",
                (d, i) -> {
                  try {
                    Book.check(pass.length() >= 10, "Use at least 10 characters");
                    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
                    cipher.init(Cipher.ENCRYPT_MODE, LocalSession.backupKey(true));
                    byte[] bytes = cipher.doFinal(pass.getText().toString().getBytes("UTF-8"));
                    pass.setText("");
                    p.edit()
                        .putString("iv", Base64.encodeToString(cipher.getIV(), 2))
                        .putString("password", Base64.encodeToString(bytes, 2))
                        .apply();
                    daily(a, true);
                  } catch (Exception e) {
                    a.warn(e);
                  }
                });
    if (p.contains("password"))
      dlg.setNeutralButton("Disable", (d, i) -> p.edit().remove("password").remove("iv").apply());
    dlg.show();
  }

  static void show(MainActivity a) {
    SharedPreferences p = prefs(a);
    File[] backups = files(a, "copies"), research = files(a, "research");
    long last = p.getLong("success", 0);
    String stamp =
        last == 0 ? "Never" : java.text.DateFormat.getDateTimeInstance().format(new Date(last));
    String details =
        String.format(
            Locale.US,
            "Ledger %.2f MB\n"
                + "Research %.2f MB · %d files\n"
                + "Backups %.2f MB · %d copies\n"
                + "Last backup · %s\n"
                + "%s",
            a.getDatabasePath("management.db").length() / 1e6,
            size(research) / 1e6,
            research.length,
            size(backups) / 1e6,
            backups.length,
            stamp,
            p.getString("error", ""));
    new AlertDialog.Builder(a)
        .setTitle("Device storage")
        .setMessage(details)
        .setPositiveButton(
            "Manage",
            (d, i) ->
                new AlertDialog.Builder(a)
                    .setTitle("Local storage")
                    .setItems(
                        new String[] {
                          "Daily backup · " + (p.contains("password") ? "On" : "Off"),
                          "Download a backup",
                          "Download research & AI history · ZIP",
                          "Market snapshot retention · " + p.getInt("keep", 90) + " days"
                        },
                        (x, j) -> {
                          if (j == 0) configure(a);
                          if (j == 1) {
                            if (backups.length == 0) {
                              toast(a, "No daily copies yet");
                              return;
                            }
                            String[] names = new String[backups.length];
                            for (int n = 0; n < names.length; n++) names[n] = backups[n].getName();
                            new AlertDialog.Builder(a)
                                .setTitle("Backup cycle · starts 16:00 IST")
                                .setItems(
                                    names,
                                    (b, n) -> {
                                      a.copyFile = backups[n];
                                      pick(a, 8700, names[n]);
                                    })
                                .show();
                          }
                          if (j == 2)
                            new AlertDialog.Builder(a)
                                .setMessage(
                                    "Unencrypted archive of saved research requests, imported"
                                        + " strategies and recorded market summaries. Keep it"
                                        + " private.")
                                .setPositiveButton(
                                    "Save", (b, n) -> pick(a, 8701, "OptionEdge-research.zip"))
                                .setNegativeButton("Cancel", null)
                                .show();
                          if (j == 3)
                            new AlertDialog.Builder(a)
                                .setTitle("Delete market summaries older than")
                                .setItems(
                                    new String[] {"30 days", "90 days", "180 days", "365 days"},
                                    (b, n) -> {
                                      p.edit()
                                          .putInt("keep", new int[] {30, 90, 180, 365}[n])
                                          .apply();
                                      worker.execute(() -> prune(a));
                                    })
                                .show();
                        })
                    .show())
        .setNegativeButton("Close", null)
        .show();
  }

  static void pick(MainActivity a, int code, String name) {
    a.startActivityForResult(
        new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(code == 8700 ? "application/octet-stream" : "application/zip")
            .putExtra(Intent.EXTRA_TITLE, name),
        code);
  }

  static void copy(File f, OutputStream out) throws Exception {
    try (InputStream in = new FileInputStream(f)) {
      byte[] b = new byte[8192];
      int n;
      while ((n = in.read(b)) != -1) out.write(b, 0, n);
    }
  }

  static void export(MainActivity a, int code, android.net.Uri uri) {
    File file = a.copyFile;
    worker.execute(
        () -> {
          try (OutputStream out = a.getContentResolver().openOutputStream(uri, "wt")) {
            if (code == 8700) copy(file, out);
            else
              try (ZipOutputStream zip = new ZipOutputStream(out)) {
                for (File f : files(a, "research")) {
                  zip.putNextEntry(new ZipEntry(f.getName()));
                  copy(f, zip);
                  zip.closeEntry();
                }
              }
          } catch (Exception e) {
            toast(a, "Export failed. Select the file again.");
            return;
          }
          toast(a, "File saved");
        });
  }
}
