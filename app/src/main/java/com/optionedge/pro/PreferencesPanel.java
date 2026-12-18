package com.optionedge.pro;

import android.app.*;
import android.content.*;
import android.widget.*;
import java.util.*;

final class PreferencesPanel {
  final MainActivity a;
  final SharedPreferences p;
  final LinearLayout body;
  final ScrollView scroll;

  PreferencesPanel(MainActivity a) {
    this.a = a;
    p = a.getSharedPreferences("reviews", 0);
    scroll = new ScrollView(a);
    body = new LinearLayout(a);
    body.setOrientation(LinearLayout.VERTICAL);
    body.setPadding(a.dp(20), a.dp(8), a.dp(20), a.dp(8));
    scroll.addView(body);
  }

  void text(String title) {
    TextView t = new TextView(a);
    t.setText(title);
    t.setPadding(0, a.dp(8), 0, 0);
    body.addView(t);
  }

  CheckBox toggle(String key, String label, boolean fallback) {
    CheckBox b = new CheckBox(a);
    b.setText(label);
    b.setChecked(p.getBoolean(key, fallback));
    body.addView(b);
    return b;
  }

  Spinner choice(String label, String[] names, int current) {
    text(label);
    Spinner s = new Spinner(a);
    s.setAdapter(new ArrayAdapter<String>(a, android.R.layout.simple_spinner_dropdown_item, names));
    s.setSelection(current);
    s.setMinimumHeight(a.dp(46));
    body.addView(s);
    return s;
  }

  EditText number(String key, String label) {
    text(label);
    EditText e = new EditText(a);
    e.setInputType(8194);
    e.setText(p.getString(key, ""));
    body.addView(e);
    return e;
  }

  void show(String title, Runnable save) {
    AlertDialog dialog =
        new AlertDialog.Builder(a)
            .setTitle(title)
            .setView(scroll)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", null)
            .show();
    dialog
        .getButton(-1)
        .setOnClickListener(
            v -> {
              try {
                save.run();
                dialog.dismiss();
                a.home.tick();
              } catch (Exception e) {
                a.warn(e);
              }
            });
  }

  void reviews() {
    String[] times = {"15", "30", "60", "90", "120"};
    Spinner mode =
        choice(
            "Review mode",
            new String[] {"Intelligent adaptive", "Fixed interval"},
            p.getBoolean("adaptive", true) ? 0 : 1);
    Spinner base =
        choice(
            "Normal interval · minutes",
            times,
            Arrays.asList(times).indexOf("" + p.getInt("minutes", 60)));
    Spinner min =
        choice(
            "Adaptive minimum · minutes",
            times,
            Arrays.asList(times).indexOf("" + p.getInt("min", 15)));
    Spinner max =
        choice(
            "Adaptive maximum · minutes",
            times,
            Arrays.asList(times).indexOf("" + p.getInt("max", 120)));
    Spinner sense =
        choice("Sensitivity", new String[] {"Low", "Balanced", "High"}, p.getInt("sensitivity", 1));
    CheckBox expiry = toggle("expiry", "Accelerate on expiry day", true);
    CheckBox roll = toggle("adjust", "Review after adjustment", true);
    text(
        "Adaptive timing uses drawdown and available IV and delta changes. Urgent risk and plan"
            + " expiry alerts stay active in either mode. This does not change protective rules.");
    show(
        "Strategy reviews",
        () -> {
          int b = Integer.parseInt(base.getSelectedItem().toString()),
              lo = Integer.parseInt(min.getSelectedItem().toString()),
              hi = Integer.parseInt(max.getSelectedItem().toString());
          Book.check(
              mode.getSelectedItemPosition() != 0 || lo <= b && b <= hi,
              "Keep the normal interval between minimum and maximum");
          p.edit()
              .putBoolean("adaptive", mode.getSelectedItemPosition() == 0)
              .putInt("minutes", b)
              .putInt("min", lo)
              .putInt("max", hi)
              .putInt("sensitivity", sense.getSelectedItemPosition())
              .putBoolean("expiry", expiry.isChecked())
              .putBoolean("adjust", roll.isChecked())
              .apply();
        });
  }

  void notifications() {
    CheckBox review = toggle("notify", "Strategy reviews", true),
        events = toggle("events", "Paper fills and exits", true);
    CheckBox expiry = toggle("tokenAlert", "Session expiry warning", true);
    CheckBox connection = toggle("connection", "Network interruptions", true);
    text(
        "The ongoing foreground notification and access failures remain enabled. Android"
            + " notification permission is required.");
    show(
        "Notifications",
        () -> {
          p.edit()
              .putBoolean("notify", review.isChecked())
              .putBoolean("events", events.isChecked())
              .putBoolean("tokenAlert", expiry.isChecked())
              .putBoolean("connection", connection.isChecked())
              .apply();
          if (android.os.Build.VERSION.SDK_INT >= 33
              && a.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                  != android.content.pm.PackageManager.PERMISSION_GRANTED)
            a.requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 9);
        });
  }

  void risk() {
    String[] keys = {"capital", "basket", "daily", "total", "adjustments", "slippage"};
    String[] titles = {
      "Starting paper capital · ₹ for returns",
      "Maximum planned loss per basket · ₹",
      "Daily net loss entry cutoff · ₹",
      "Combined open loss budgets · ₹",
      "Maximum adjustments per basket · 0 to 12",
      "Paper slippage · ₹ per unit, each side"
    };
    EditText[] values = new EditText[keys.length];
    for (int i = 0; i < keys.length; i++) values[i] = number(keys[i], titles[i]);
    text(
        "Blank fields disable optional limits. New paper entries are checked against these budgets."
            + " Existing plans and protective exits remain active. Losses can exceed a budget.");
    show(
        "Paper risk & capital",
        () -> {
          SharedPreferences.Editor e = p.edit();
          for (int i = 0; i < keys.length; i++) {
            String value = values[i].getText().toString().trim();
            if (!value.isEmpty()) {
              double n = Double.parseDouble(value);
              Book.check(
                  ManagementRisk.finite(n)
                      && (i == 4 ? n >= 0 && n <= 12 && n == Math.rint(n) : i == 5 ? n >= 0 && n <= 100 : n > 0 && n <= 1e9),
                  "Check " + titles[i]);
            }
            e.putString(keys[i], value);
          }
          e.apply();
          if (values[0].length() > 0) a.analysis.capital.setText(values[0].getText());
          if (values[1].length() > 0) {
            a.analysis.loss.setText(values[1].getText());
            a.cap.setText(values[1].getText());
          }
        });
  }

  static double limit(Context c, String key, double fallback) {
    String v = c.getSharedPreferences("reviews", 0).getString(key, "");
    return v.isEmpty() ? fallback : Double.parseDouble(v);
  }

  void appearance() {
    CheckBox compact = toggle("compact", "Compact basket rows", false);
    CheckBox contrast = toggle("contrast", "Brighter secondary text on Home", false);
    CheckBox privateMode = toggle("private", "Hide P&L in ongoing notification", true);
    show(
        "Display & privacy",
        () -> {
          p.edit()
              .putBoolean("compact", compact.isChecked())
              .putBoolean("contrast", contrast.isChecked())
              .putBoolean("private", privateMode.isChecked())
              .apply();
          a.recreate();
        });
  }
}
