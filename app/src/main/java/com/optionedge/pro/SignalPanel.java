package com.optionedge.pro;

import android.app.*;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.text.*;
import java.util.*;
import org.json.*;

final class SignalPanel {
  static final int INK = 0xffeff6ff,
      BLUE = 0xff50daff,
      SUB = 0xffa6b9d4,
      DARK = 0xff060f20,
      MINT = 0xff64ebbd;
  static final String TEMPLATE =
      "{\"symbol\":\"{{exchange}}:{{ticker}}\",\"action\":\"{{strategy.order.action}}\",\"position\":\"{{strategy.market_position}}\",\"price\":{{strategy.order.price}},\"time\":\"{{timenow}}\",\"interval\":\"{{interval}}\"}";
  final MainActivity a;
  TextView state, headline, details, connect;

  SignalPanel(MainActivity activity) {
    a = activity;
  }

  TextView label(LinearLayout p, String s, int size, int color) {
    TextView v = new TextView(a);
    v.setText(s);
    v.setTextColor(color);
    v.setTextSize(size);
    v.setPadding(0, a.dp(5), 0, a.dp(5));
    if (size >= 17 || color == BLUE) v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    p.addView(v);
    return v;
  }

  LinearLayout card(LinearLayout p) {
    LinearLayout b = new LinearLayout(a);
    b.setOrientation(LinearLayout.VERTICAL);
    int d = a.dp(15);
    b.setPadding(d, d, d, d);
    GradientDrawable bg =
        new GradientDrawable(
            GradientDrawable.Orientation.TL_BR, new int[] {0xff132c49, 0xff0b192f});
    bg.setCornerRadius(d);
    bg.setStroke(a.dp(1), 0xff23415f);
    b.setBackground(bg);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.setMargins(0, a.dp(8), 0, a.dp(8));
    p.addView(b, lp);
    return b;
  }

  TextView button(LinearLayout p, String s, Runnable r) {
    TextView v = label(p, s, 16, DARK);
    v.setGravity(Gravity.CENTER);
    v.setMinHeight(a.dp(48));
    v.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
    GradientDrawable b = new GradientDrawable();
    b.setColor(BLUE);
    b.setCornerRadius(a.dp(12));
    v.setBackground(b);
    v.setOnClickListener(w -> r.run());
    return v;
  }

  static String clock(long time) {
    SimpleDateFormat f = new SimpleDateFormat("dd MMM  ·  HH:mm:ss 'IST'", Locale.US);
    f.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
    return f.format(time);
  }

  static String summary(Context a) {
    JSONObject x = TvInbox.latest(a);
    return x == null
        ? TvInbox.status(a)
        : x.optString("action").toUpperCase(Locale.US)
            + "   /   "
            + x.optString("position").toUpperCase(Locale.US)
            + "   ·   "
            + (TvInbox.fresh(x) ? "Latest fill" : "Past fill");
  }

  SignalPanel(MainActivity a, LinearLayout p) {
    this(a);
    label(p, "‹   Home     /     SIGNALS", 14, BLUE).setOnClickListener(v -> a.show(0));
    label(p, "TradingView", 30, INK);
    state = label(p, "", 15, MINT);
    LinearLayout b = card(p);
    label(b, "NSE:NIFTY     /     LAST STRATEGY FILL", 12, BLUE);
    headline = label(b, "", 23, INK);
    details = label(b, "", 14, SUB);
    label(b, "Review only  ·  No orders", 13, MINT);
    connect =
        button(
            p,
            "",
            () -> {
              if (TvInbox.linked(a)) {
                new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("Disconnect receiver?")
                    .setMessage("This clears the saved connection and last fill on this phone.")
                    .setPositiveButton(
                        "Disconnect",
                        (d, i) -> {
                          TvInbox.clear(a);
                          tick();
                        })
                    .setNegativeButton("Cancel", null)
                    .show();
              } else pair();
            });
    b = card(p);
    label(b, "Alert setup", 20, INK);
    label(b, "01    Link your receiver", 16, BLUE);
    label(
        b,
        "Run the supplied HTTPS relay. Import phone-pairing.json on this phone.",
        14,
        SUB);
    label(b, "02    Create a strategy alert", 16, BLUE);
    label(
        b,
        "On NSE:NIFTY, choose Order fills only. Use the first line as the webhook URL and paste the"
            + " message below.",
        14,
        SUB);
    button(
        b,
        "Copy alert message",
        () -> {
          ((ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE))
              .setPrimaryClip(ClipData.newPlainText("TradingView", TEMPLATE));
          Toast.makeText(a, "Alert JSON copied", Toast.LENGTH_SHORT).show();
        });
    label(
        p,
        "Only the latest fill within 2 minutes is eligible for a new AI research export. Dhan"
            + " supplies option quotes.",
        14,
        SUB);
    label(p, "Open AI strategy   ›", 17, BLUE)
        .setOnClickListener(
            v -> {
              a.show(4);
              a.analysis.select(true);
            });
    tick();
  }

  void pairFile(android.net.Uri uri) {
    try (java.io.InputStream in=a.getContentResolver().openInputStream(uri)) {
      if(in==null)throw new java.io.IOException("Cannot open setup file");
      java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
      byte[] chunk=new byte[512];
      int count;
      while((count=in.read(chunk))!=-1){
        if(out.size()+count>4096)throw new java.io.IOException("Setup file exceeds 4 KB");
        out.write(chunk,0,count);
      }
      String setup=out.toString("UTF-8").trim();
      int newline=setup.indexOf('\n');
      if(setup.startsWith("https://") && newline>=0)setup=setup.substring(newline+1).trim();
      TvInbox.pair(a,setup);
      tick();
    } catch(Exception error) {
      Toast.makeText(a,"Could not pair. Select the receiver setup file.",Toast.LENGTH_LONG).show();
    }
  }

  void pair() {
    EditText box = new EditText(a);
    box.setHint("Paste setup JSON");
    box.setInputType(129);
    box.setSaveEnabled(false);
    AlertDialog d =
        new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Pair HTTPS receiver")
            .setView(box)
            .setNeutralButton("Import setup file",(dlg,i)->a.startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*"),7414))
            .setPositiveButton("Pair", null)
            .setNegativeButton("Cancel", null)
            .create();
    d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    d.show();
    d.getButton(-1)
        .setOnClickListener(
            v -> {
              try {
                TvInbox.pair(a, box.getText().toString().trim());
                d.dismiss();
                tick();
              } catch (Exception e) {
                box.setError("Check setup JSON and device keystore");
              }
            });
  }

  void tick() {
    JSONObject x = TvInbox.latest(a);
    state.setText("●   " + TvInbox.status(a));
    state.setTextColor(TvInbox.status(a).startsWith("Relay connected") ? MINT : SUB);
    headline.setText(x == null ? "No signal yet" : summary(a));
    details.setText(
        x == null
            ? "The next valid strategy fill will appear here."
            : String.format(
                Locale.US,
                "%,.2f    ·    %s interval\n%s",
                x.optDouble("price"),
                x.optString("interval"),
                clock(x.optLong("time"))));
    connect.setText(TvInbox.linked(a) ? "Disconnect receiver" : "Pair receiver");
  }

  void row(LinearLayout parent, String name, String m5, String m15, int color) {
    LinearLayout r = new LinearLayout(a);
    parent.addView(r);
    String[] values = {name, m5, m15};
    for (int i = 0; i < 3; i++) {
      TextView v = label(r, values[i], 14, i == 0 ? SUB : color);
      v.setGravity(i == 0 ? Gravity.START : Gravity.END);
      v.setLayoutParams(new LinearLayout.LayoutParams(0, -2, i == 0 ? 1.2f : 1));
    }
  }

  static String fmt(JSONObject x, String key) {
    return x == null || x.isNull(key) ? "—" : String.format(Locale.US, "%,.2f", x.optDouble(key));
  }

  static Dialog bars(MainActivity a, JSONObject context, Runnable refresh) {
    SignalPanel ui = new SignalPanel(a);
    Dialog dialog = new Dialog(a, android.R.style.Theme_Material_NoActionBar);
    ScrollView scroll = new ScrollView(a);
    scroll.setBackgroundColor(DARK);
    LinearLayout p = new LinearLayout(a);
    p.setOrientation(LinearLayout.VERTICAL);
    int d = a.dp(18);
    p.setPadding(d, d, d, d);
    scroll.addView(p);
    ui.label(p, "‹   Analysis     /     NIFTY", 15, BLUE).setOnClickListener(v -> dialog.dismiss());
    ui.label(p, "Technicals", 29, INK);
    ui.label(p, "Completed candles    •    India VIX   " + fmt(context, "IndiaVIX"), 15, SUB);
    JSONObject five = context == null ? null : context.optJSONObject("5m"),
        fifteen = context == null ? null : context.optJSONObject("15m");
    LinearLayout b = ui.card(p);
    for (String k : new String[] {"5m", "15m"}) {
      JSONObject x = k.equals("5m") ? five : fifteen;
      ui.label(
          b,
          k + "    ·    " + (x == null ? "No completed bars" : clock(x.optLong("lastBarEnd"))),
          14,
          x == null ? SUB : MINT);
    }
    if (five != null || fifteen != null) {
      String[] keys =
          "close EMA20 RSI14 ATR14 sessionHigh sessionLow previousHigh previousLow openingHigh openingLow"
              .split(" ");
      String[] names = {
        "Close",
        "EMA 20",
        "RSI 14",
        "ATR 14",
        "Session high",
        "Session low",
        "Prior high",
        "Prior low",
        "Open high",
        "Open low"
      };
      for (int i = 0; i < keys.length; i++) {
        if (i == 0 || i == 4) {
          b = ui.card(p);
          ui.row(b, i == 0 ? "Momentum" : "Levels", "5 min", "15 min", BLUE);
        }
        ui.row(b, names[i], fmt(five, keys[i]), fmt(fifteen, keys[i]), i == 0 ? MINT : INK);
      }
      ui.label(
          p,
          "Opening range 09:15–09:30 IST. A dash means insufficient data. Check the session date"
              + " before use.",
          13,
          SUB);
    } else
      ui.label(
          p,
          "Load completed candles from Dhan to compare momentum and session levels. A VIX quote"
              + " alone has no candle data.",
          15,
          SUB);
    ui.button(
        p,
        "Refresh from Dhan",
        () -> {
          dialog.dismiss();
          refresh.run();
        });
    dialog.setContentView(scroll);
    dialog.show();
    return dialog;
  }
}
