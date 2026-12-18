package com.optionedge.pro;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/** Paper positions only. The ledger owns the strategy state, the panel owns the selection. */
final class PositionPanel {
  private static final int WHITE = 0xfff2f7ff,
      DIM = 0xffabc0d8,
      CYAN = 0xff37defb,
      GREEN = 0xff4de5b0,
      RED = 0xffff8795,
      GOLD = 0xffffc568,
      LINE = 0xff203953,
      PANEL = 0xff0c1c31,
      BUTTON = 0xff142c46,
      DARK = 0xff061529;
  private final MainActivity a;
  final LinearLayout header, tools;
  private final LinearLayout content;
  private final TextView monitor;
  private final LinearLayout fold, brand;
  private final TextView overviewTitle, returnToList, toggle;
  private String featured = "";
  private String expanded = "", signature = "";
  private int filter, section;
  private final String[] filters = {"Open", "Paused", "Closed"};
  private final String[] sections = {"Legs", "Risk", "Scenarios", "Management", "History"};

  PositionPanel(MainActivity activity, LinearLayout page) {
    a = activity;
    header = new LinearLayout(a);
    header.setOrientation(LinearLayout.VERTICAL);
    header.setPadding(dp(16), dp(10), dp(16), dp(4));
    brand = row(header);
    label(brand, "OptionEdge Pro", 20, WHITE, true, 1);
    action(brand, "•••", 0, CYAN, DARK, this::headerMenu).setContentDescription("Position options");
    LinearLayout title = row(header);
    overviewTitle = label(title, "Position", 26, WHITE, true, 1);
    returnToList = action(title, "‹  All baskets", 1, CYAN, DARK, this::back);
    returnToList.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
    returnToList.setVisibility(View.GONE);
    TextView stop = action(title, "■  Emergency stop", 0, RED, 0xff341c2a, a::emergencyStop);
    stop.setContentDescription(
        "Emergency stop. Stop monitoring and pause all paper baskets immediately");
    monitor = label(header, "", 13, DIM, false, 0);
    monitor.setOnClickListener(v -> status());
    monitor.setPadding(dp(11),dp(7),dp(11),dp(7));
    monitor.setMinHeight(dp(42));
    line(header);
    content = column(page);
    fold = row(page);
    toggle = action(fold, "Broker & journal tools   ▾", 1, DIM, PANEL, this::toggleTools);
    tools = column(page);
    tools.setVisibility(View.GONE);
    toggle.setOnClickListener(
        v -> {
          toggleTools();
          toggle.setText(
              tools.getVisibility() == View.VISIBLE
                  ? "Broker & journal tools   ▴"
                  : "Broker & journal tools   ▾");
        });
  }

  private void toggleTools() {
    tools.setVisibility(tools.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
  }

  private int dp(int n) {
    return a.dp(n);
  }

  private GradientDrawable bg(int fill, int border, int radius) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(fill);
    g.setCornerRadius(dp(radius));
    if (border != 0) g.setStroke(dp(1), border);
    return g;
  }

  private LinearLayout column(LinearLayout parent) {
    LinearLayout c = new LinearLayout(a);
    c.setOrientation(LinearLayout.VERTICAL);
    parent.addView(c, new LinearLayout.LayoutParams(-1, -2));
    return c;
  }

  private LinearLayout row(LinearLayout parent) {
    LinearLayout r = column(parent);
    r.setOrientation(LinearLayout.HORIZONTAL);
    r.setGravity(Gravity.CENTER_VERTICAL);
    return r;
  }

  private TextView label(
      LinearLayout p, String s, int size, int color, boolean bold, float weight) {
    TextView t = new TextView(a);
    t.setText(s);
    t.setTextColor(color);
    t.setTextSize(size);
    if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
    t.setGravity(Gravity.CENTER_VERTICAL);
    t.setPadding(0, dp(3), 0, dp(3));
    p.addView(t, new LinearLayout.LayoutParams(weight > 0 ? 0 : -2, -2, weight));
    return t;
  }

  private TextView action(
      LinearLayout p, String name, float weight, int ink, int fill, Runnable run) {
    TextView t = label(p, name, 14, ink, true, weight);
    t.setGravity(Gravity.CENTER);
    t.setMinHeight(dp(48));
    t.setPadding(dp(weight > 0 ? 4 : 12), dp(6), dp(weight > 0 ? 4 : 12), dp(6));
    t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44ffffff), bg(fill, 0, 11), null));
    t.setOnClickListener(v -> run.run());
    t.setFocusable(true);
    return t;
  }

  private void space(LinearLayout p, int size) {
    p.addView(new Space(a), new LinearLayout.LayoutParams(dp(size), dp(size)));
  }

  private void line(LinearLayout p) {
    View v = new View(a);
    v.setBackgroundColor(LINE);
    p.addView(v, new LinearLayout.LayoutParams(-1, dp(1)));
  }

  private LinearLayout panel(int border) {
    LinearLayout p = column(content);
    p.setPadding(dp(14), dp(12), dp(14), dp(12));
    p.setBackground(bg(PANEL, border, 17));
    space(content, 12);
    return p;
  }

  private void pair(LinearLayout parent, String title, String value, int color) {
    LinearLayout r = row(parent);
    label(r, title, 13, DIM, false, 1);
    label(r, value, 13, color, true, 1.25f).setGravity(Gravity.END);
  }

  private String time(long millis, String pattern) {
    if (millis <= 0) return "—";
    SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.US);
    f.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
    return f.format(new Date(millis));
  }

  private String money(double n) {
    return ManagementRisk.finite(n) ? String.format(Locale.US, "₹%,.2f", n) : "—";
  }

  private int tint(double n) {
    return n > 0 ? GREEN : n < 0 ? RED : WHITE;
  }

  private void headerMenu() {
    new AlertDialog.Builder(a)
        .setTitle("Position options")
        .setItems(
            new String[] {"Monitor status", "Performance", "Dhan connection", "TradingView webhook"},
            (d, i) -> {
              if (i == 0) status();
              if (i == 1) new Performance(a).show();
              if (i == 2) a.show(3);
              if (i == 3) a.show(6);
            })
        .show();
  }

  private void status() {
    AlertDialog.Builder dlg =
        new AlertDialog.Builder(a)
            .setTitle("Local paper monitoring")
            .setMessage(
                Monitor.message
                    + "\n\n"
                    + "Dhan supplies market snapshots. Broker access is read-only. Android can"
                    + " interrupt monitoring. Emergency stop pauses all baskets without closing"
                    + " them.")
            .setNegativeButton("Dismiss", null)
            .setNeutralButton("Connection", (d, i) -> a.show(3));
    if (!Monitor.running) dlg.setPositiveButton("Start monitoring", (d, i) -> a.startMonitoring());
    dlg.show();
  }

  private void redraw() {
    signature = "";
    refresh();
  }

  void refresh() {
    long now = System.currentTimeMillis();
    boolean delayed = Monitor.heartbeat > 0 && now - Monitor.heartbeat > 30000;
    String state =
        !Monitor.running
            ? "Off"
            : Monitor.retrying
                ? "Retrying"
                : delayed
                    ? "Delayed"
                    : Monitor.skipped
                        ? "Skipped marks"
                        : Monitor.heartbeat == 0 ? "Starting" : "Running";
    Monitor.Quote q = Monitor.latest;
    String feed =
        !Monitor.running
            ? "off"
            : Monitor.retrying
                ? "retrying"
                : q == null
                    ? "waiting"
                    : Monitor.verified(now, q.expiry)
                        ? "live quotes"
                        : now < q.time || now - q.time > 15000 ? "stale" : "snapshot";
    monitor.setText(
        String.format(
            Locale.US,
            "●  Paper   ·   Dhan %s   ·   Monitor %s   ›",
            feed,
            state.toLowerCase(Locale.US)) + (Monitor.heartbeat>0
                ? "\nLast check · "+time(Monitor.heartbeat,"HH:mm:ss 'IST'") : ""));
    monitor.setBackground(bg(Monitor.running?0xff0b2529:0xff211c2c,
        Monitor.running?0xff215250:0xff634052,12));
    monitor.setTextColor(
        !Monitor.running
            ? DIM
            : state.equals("Running") && (feed.equals("snapshot") || feed.equals("live quotes"))
                ? GREEN
                : GOLD);
    try {
      List<JSONObject> all = a.ledger.list();
      List<PaperReview> active = PaperReview.open(all, now, LocalSession.policy(a));
      int paused = 0, due = 0;
      boolean stale = false;
      StringBuilder key =
          new StringBuilder(all.toString()).append(state).append(PaperReview.day(now));
      JSONObject signal=TvInbox.latest(a);
      key.append(MarketExecution.SESSION.status(ExecutionGuard.NSE)).append(MarketExecution.stopped(a));
      key.append(signal).append(TvInbox.status(a)).append(signal!=null && TvInbox.fresh(signal));
      for (PaperReview item : active) {
        if (item.state.optBoolean("paused")) paused++;
        if (item.priority > 0) due++;
        stale |= item.stale;
        key.append(item.priority).append(item.stale).append(item.due);
      }
      if (key.toString().equals(signature)) return;
      content.removeAllViews();
      int[] counts = {active.size() - paused, paused, all.size() - active.size()};
      double daily = PaperReview.daily(all, now);
      featured = due > 0 ? active.get(0).id : "";
      fold.setVisibility(View.VISIBLE);
      brand.setVisibility(View.VISIBLE);
      overviewTitle.setVisibility(View.VISIBLE);
      returnToList.setVisibility(View.GONE);
      if (!expanded.isEmpty()) {
        tools.setVisibility(View.GONE);
        for (JSONObject s : all)
          if (expanded.equals(s.getString("id"))) {
            boolean open = "OPEN".equals(s.getString("status"));
            filter = !open ? 2 : s.optBoolean("paused") ? 1 : 0;
            fold.setVisibility(View.GONE);
            toggle.setText("Broker & journal tools   ▾");
            brand.setVisibility(View.GONE);
            overviewTitle.setVisibility(View.GONE);
            returnToList.setVisibility(View.VISIBLE);
            card(s, open ? new PaperReview(s, now, LocalSession.policy(a)) : null, now);
            signature = key.toString();
            return;
          }
        expanded = "";
        fold.setVisibility(View.VISIBLE);
      }
      LinearLayout summary = panel(0xff234762);
      summary.setBackground(
          new GradientDrawable(
              GradientDrawable.Orientation.TL_BR, new int[] {0xff0b4983, 0xff0a1933}));
      ((GradientDrawable) summary.getBackground()).setCornerRadius(dp(17));
      LinearLayout top = row(summary);
      label(top, "Today’s paper P&L", 14, DIM, false, 1);
      label(top, "Calendar  ›", 14, CYAN, true, 0).setOnClickListener(v -> summary.performClick());
      label(summary, PaperArchive.money(daily), 30, tint(daily), true, 0);
      summary.setOnClickListener(v -> new Performance(a).show());
      summary.setFocusable(true);
      if (!ManagementRisk.finite(daily) || stale)
        label(
            summary,
            ManagementRisk.finite(daily) ? "Includes stale marks" : "Waiting for complete marks",
            12,
            GOLD,
            false,
            0);
      space(summary, 5);
      line(summary);
      space(summary, 5);
      LinearLayout meta = row(summary);
      label(
          meta,
          active.size() + (active.size() == 1 ? " open basket" : " open baskets"),
          13,
          WHITE,
          false,
          1);
      label(meta, due + " due for review", 13, due > 0 ? GOLD : DIM, true, 0);
      if (filter == 0 && due > 0) alert(active.get(0));
      LinearLayout tabs = row(content);
      tabs.setBackground(bg(PANEL, LINE, 12));
      tabs.setPadding(dp(3), dp(3), dp(3), dp(3));
      for (int i = 0; i < 3; i++) {
        int j = i;
        action(
            tabs,
            filters[i] + "  " + counts[i],
            1,
            filter == i ? CYAN : DIM,
            filter == i ? BUTTON : PANEL,
            () -> {
              filter = j;
              expanded = "";
              redraw();
            });
      }
      space(content, 12);
      if (signal!=null) tradingView(signal);
      if (counts[filter] == 0) {
        LinearLayout empty = panel(LINE);
        label(
            empty, "No " + filters[filter].toLowerCase(Locale.US) + " baskets", 18, WHITE, true, 0);
        if (filter == 0) {
          label(
              empty,
              paused > 0
                  ? "Check Paused to resume an existing basket."
                  : "Build a strategy and approve a plan to start tracking it here.",
              14,
              DIM,
              false,
              0);
          action(
              row(empty),
              paused > 0 ? "View paused" : "Open Builder",
              1,
              CYAN,
              BUTTON,
              () -> {
                if (counts[1] > 0) {
                  filter = 1;
                  redraw();
                } else {
                  a.buildTab.performClick();
                  a.show(1);
                }
              });
        }
      }
      if (filter == 2) {
        for (JSONObject s : all) if (!"OPEN".equals(s.optString("status"))) card(s, null, now);
      } else
        for (PaperReview r : active)
          if (r.state.optBoolean("paused") == (filter == 1)) card(r.state, r, now);
      space(content, 12);
      timeline(all);
      signature = key.toString();
    } catch (Exception e) {
      signature = "";
      content.removeAllViews();
      label(content, "Position data unavailable. Check your paper ledger.", 15, RED, true, 0);
      action(row(content), "Retry", 1, CYAN, BUTTON, this::redraw);
    }
  }

  private void top() {
    ((ScrollView) a.screens[7].getParent()).scrollTo(0, 0);
  }

  boolean back() {
    if (expanded.isEmpty()) return false;
    expanded = "";
    redraw();
    top();
    return true;
  }

  private void select(String id, int tab) {
    expanded = id;
    section = tab;
    redraw();
    top();
  }

  private String name(JSONObject s) {
    String id = s.optString("id");
    return s.optString("strategyName", "NIFTY · " + id.substring(0, Math.min(6, id.length())));
  }

  private void chooseBasket() {
    try {
      List<JSONObject> all = a.ledger.list();
      String[] names = new String[all.size()];
      for (int i = 0; i < names.length; i++) {
        JSONObject s = all.get(i);
        names[i] =
            name(s)
                + " · "
                + s.optString("expiry")
                + "\n"
                + (s.optBoolean("paused") ? "Paused" : s.optString("status"))
                + "    "
                + PaperArchive.money(s.optDouble("net", Double.NaN));
      }
      new AlertDialog.Builder(a)
          .setTitle("Select basket")
          .setItems(names, (d, i) -> select(all.get(i).optString("id"), 1))
          .show();
    } catch (Exception e) {
      a.warn(e);
    }
  }

  private void alert(PaperReview r) {
    LinearLayout banner = panel(0xffa36a21);
    banner.setBackground(bg(0xff322412, 0xffa36a21, 16));
    LinearLayout title = row(banner);
    label(title, "●   Review required", 17, GOLD, true, 1);
    label(
        title,
        PaperArchive.money(r.state.optDouble("net", Double.NaN)),
        16,
        tint(r.state.optDouble("net", Double.NaN)),
        true,
        0);
    label(banner, r.name + "  ·  " + r.reason, 14, WHITE, false, 0);
    if (r.stale) label(banner, "No fresh mark", 13, GOLD, false, 0);
    space(banner, 5);
    action(row(banner), "Review basket  →", 1, DARK, GOLD, () -> select(r.id, 3));
  }

  private static final class Entry {
    final String id, title, detail;
    final long when;
    final int color;

    Entry(String id, String title, String detail, long when, int color) {
      this.id = id;
      this.title = title;
      this.detail = detail;
      this.when = when;
      this.color = color;
    }
  }

  private void timeline(List<JSONObject> all) throws JSONException {
    List<Entry> entries = new ArrayList<>();
    for (JSONObject s : all) {
      for (String key : new String[] {"versions", "events", "reviewHistory"}) {
        JSONArray list = s.optJSONArray(key);
        if (list == null) continue;
        for (int i = list.length() - 1; i >= Math.max(0, list.length() - 3); i--) {
          JSONObject e = list.getJSONObject(i);
          String title =
              key.equals("versions")
                  ? "Plan v" + (i + 1) + " approved"
                  : key.equals("events")
                      ? e.optString("action").replace('_', ' ')
                      : e.optString("reason");
          entries.add(
              new Entry(
                  s.getString("id"),
                  title,
                  name(s),
                  e.optLong("approved", e.optLong("time")),
                  key.equals("versions") ? GREEN : key.equals("events") ? CYAN : GOLD));
        }
      }
    }
    if (entries.isEmpty()) return;
    Collections.sort(entries, (x, y) -> Long.compare(y.when, x.when));
    label(content, "Recent activity", 18, WHITE, true, 0);
    for (Entry e : entries.subList(0, Math.min(3, entries.size()))) {
      LinearLayout item = row(content);
      label(item, "●   " + time(e.when, "dd MMM HH:mm"), 12, e.color, false, 0);
      space(item, 10);
      LinearLayout words = column(item);
      words.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
      label(words, e.title, 14, WHITE, true, 0);
      label(words, e.detail, 13, DIM, false, 0);
      label(item, "›", 20, DIM, false, 0);
      item.setOnClickListener(v -> select(e.id, 4));
      item.setFocusable(true);
      line(content);
    }
    space(content, 10);
  }

  private void card(JSONObject s, PaperReview review, long now) throws JSONException {
    String id = s.getString("id"), name = name(s);
    boolean open = review != null,
        paused = s.optBoolean("paused"),
        urgent = open && review.priority > 0;
    double net = s.optDouble("net", Double.NaN);
    JSONObject plan = s.getJSONObject("plan");
    double loss = plan.getDouble("maxLoss"), target = plan.getDouble("targetProfit");
    boolean focus = id.equals(expanded);
    LinearLayout box = panel(LINE);
    LinearLayout head = column(box);
    LinearLayout headline = row(head);
    label(headline, name + (focus ? "  ▾" : ""), 19, WHITE, true, 1)
        .setOnClickListener(v -> head.performClick());
    if (focus)
      label(headline, "Switch basket", 13, CYAN, true, 0).setOnClickListener(v -> chooseBasket());
    if (!focus) label(headline, PaperArchive.money(net) + "   ›", 17, tint(net), true, 0);
    if(open){
      String operation=MarketExecution.monitoring(a,s);
      label(box,operation.replace('_',' ')+(operation.equals("ACTIVE")?"":" · Last available P&L"),
          12,operation.equals("ACTIVE")?GREEN:GOLD,false,0);
    }
    label(
        head,
        "NIFTY  ·  "
            + s.getString("expiry")
            + "  ·  "
            + s.getJSONArray("legs").length()
            + " legs  ·  Plan v"
            + s.getInt("version"),
        13,
        DIM,
        false,
        0);
    head.setOnClickListener(
        v -> {
          if (focus) chooseBasket();
          else select(id, 1);
        });
    head.setFocusable(true);
    String mark =
        !open
            ? s.getString("status").replace('_', ' ')
            : s.optLong("last") == 0
                ? "Awaiting quotes"
                : (review.stale ? "Stale  ·  " : "Marked  ·  ")
                    + time(s.getLong("last"), "HH:mm:ss 'IST'");
    LinearLayout status = row(head);
    label(
        status,
        paused ? "Paused" : urgent ? "●  Review due" : open ? "Open" : "Closed",
        12,
        urgent ? GOLD : CYAN,
        true,
        1);
    label(status, mark, 12, open && review.stale ? GOLD : DIM, false, 0);
    if (!focus) box.setOnClickListener(v -> select(id, 1));
    if (focus) {
      box.addView(new Gauge(loss, target, net), new LinearLayout.LayoutParams(-1, dp(142)));
    } else if (ManagementRisk.finite(net)) {
      box.addView(new Range(loss, target, net), new LinearLayout.LayoutParams(-1, dp(16)));
    }
    LinearLayout scale = row(box);
    label(scale, "−" + money(loss), 13, RED, true, 1);
    label(scale, "+" + money(target), 13, GREEN, true, 0);
    if (open && !s.optString("notice").isEmpty())
      label(box, s.optString("notice"), 13, GOLD, false, 0);
    if (urgent && (focus || !id.equals(featured)))
      label(box, review.reason, 13, GOLD, true, 0).setOnClickListener(v -> reviewMenu(s, review));
    if (focus) {
      space(box, 8);
      for (int start : new int[] {0, 3}) {
        LinearLayout switcher = row(box);
        for (int i = start; i < Math.min(start + 3, sections.length); i++) {
          int choice = i;
          action(
                  switcher,
                  sections[i],
                  1,
                  section == i ? CYAN : DIM,
                  section == i ? BUTTON : PANEL,
                  () -> {
                    section = choice;
                    redraw();
                  })
              .setSelected(section == i);
        }
      }
      line(box);
      details(box, s, review, now);
    }
    if (!open) return;
    space(box, 8);
    LinearLayout commands = row(box);
    action(
        commands,
        "Review plan",
        1,
        focus ? DARK : CYAN,
        focus ? CYAN : BUTTON,
        () -> reviewMenu(s, review));
    space(commands, 6);
    action(commands, "Stress test", 1, WHITE, BUTTON, () -> a.lab(s));
    space(commands, 6);
    action(
        commands,
        paused ? "Resume" : "Pause",
        .85f,
        paused ? GREEN : WHITE,
        BUTTON,
        () -> {
          try {
            a.ledger.pause(id, !paused);
            filter = paused ? 0 : 1;
            redraw();
            top();
          } catch (Exception e) {
            a.warn(e);
          }
        });
    if (focus) {
      space(box, 6);
      action(
          row(box),
          "Close paper basket",
          1,
          RED,
          0xff341c2a,
          () ->
              new AlertDialog.Builder(a)
                  .setTitle("Close " + name + "?")
                  .setMessage(
                      "Close all simulated legs at a fresh Dhan snapshot. A missing quote can"
                          + " prevent the close.")
                  .setNegativeButton("Cancel", null)
                  .setPositiveButton("Close basket", (d, w) -> a.closeBasket(s))
                  .show());
    }
  }

  private void details(LinearLayout box, JSONObject s, PaperReview review, long now)
      throws JSONException {
    String id = s.getString("id"), name = name(s);
    JSONObject plan = s.getJSONObject("plan");
    double loss = plan.getDouble("maxLoss"), net = s.optDouble("net", Double.NaN);
    boolean open = review != null;
    if (section == 0) {
      for (int i = 0; i < s.getJSONArray("legs").length(); i++) {
        JSONObject l = s.getJSONArray("legs").getJSONObject(i);
        int units = Book.units(l);
        LinearLayout leg = row(box);
        label(leg, units > 0 ? "BUY" : "SELL", 12, units > 0 ? GREEN : RED, true, .65f);
        label(leg, Math.abs(units) + " × " + Book.key(l), 14, WHITE, true, 1.75f);
        label(leg, "@ " + money(l.getDouble("premium")), 13, DIM, false, 0);
      }
      label(
          box, (open ? "Current" : "Last") + " legs · simulated entry premiums", 12, DIM, false, 0);
    } else if (section == 1) {
      pair(box, "Peak net", money(s.getDouble("peak")), GREEN);
      pair(box, "Drawdown", money(s.getDouble("peak") - net), RED);
      pair(box, "Exit floor", money(Book.floor(plan, s.getDouble("peak"))), GOLD);
      if (open) pair(box, "Next trigger", review.trigger, CYAN);
      pair(box, "Realised gross", money(s.getDouble("realized")), WHITE);
      pair(box, "Paid costs", money(s.getDouble("costs")), WHITE);
      pair(box, "Original risk cap", money(s.getDouble("maxCumulativeLoss")), WHITE);

      pair(box, "To loss limit", money(Math.max(0, loss + net)), WHITE);
      pair(
          box,
          "Adjustments",
          s.getInt("step") + " / " + plan.getJSONArray("rules").length(),
          WHITE);

    } else if (section == 2) {
      if (!open) {
        label(box, "This basket is closed. View its final fills in History.", 14, DIM, false, 0);
        return;
      }
      label(box, "Hold to expiry", 16, WHITE, true, 0);
      label(box, ExpiryRisk.describe(s), 14, DIM, false, 0);
      double spot = s.optDouble("spot", Double.NaN);
      if (ManagementRisk.finite(spot) && spot > 0) {
        label(box, "Expiry P&L at different NIFTY levels", 14, WHITE, true, 0);
        JSONArray legs = s.getJSONArray("legs");
        java.math.BigDecimal carry =
            java.math.BigDecimal.valueOf(s.getDouble("realized"))
                .subtract(java.math.BigDecimal.valueOf(s.getDouble("costs")))
                .subtract(
                    java.math.BigDecimal.valueOf(s.getDouble("fee"))
                        .multiply(java.math.BigDecimal.valueOf(legs.length())));
        for (int pct : new int[] {-5, -2, 0, 2, 5}) {
          long level = Math.round(spot * (100 + pct) / 100);
          double pnl = ExpiryRisk.payoff(legs, level, carry).doubleValue();
          pair(
              box,
              String.format(Locale.US, "%+d%%   %,d", pct, level),
              PaperArchive.money(pnl),
              tint(pnl));
        }
        label(
            box,
            "Uses saved spot and estimated costs. Assumes no further adjustments.",
            12,
            DIM,
            false,
            0);
      }
    } else if (section == 3) {
      if (!open) {
        label(box, "Closed · automation ended", 14, DIM, true, 0);
        return;
      }
      if (review.priority > 0) label(box, "Review required", 16, GOLD, true, 0);
      pair(
          box,
          "Next review",
          s.optBoolean("paused") ? "Paused" : time(review.due, "dd MMM HH:mm 'IST'"),
          CYAN);
      if (s.has("planExpiresAt"))
        pair(
            box,
            "Plan expiry",
            time(s.getLong("planExpiresAt"), "dd MMM HH:mm 'IST'"),
            now >= s.getLong("planExpiresAt") ? GOLD : WHITE);
      pair(box, "Loss limit", money(loss), RED);
      pair(box, "Target", money(plan.getDouble("targetProfit")), GREEN);
      pair(box, "Current floor", money(Book.floor(plan, s.getDouble("peak"))), WHITE);
      if (plan.optDouble("activation") > 0) {
        pair(box, "Trail starts", money(plan.optDouble("activation")), WHITE);
        pair(box, "Trail distance", money(plan.optDouble("drawdown")), WHITE);
      }
      JSONArray locks = plan.optJSONArray("locks");
      if (locks != null)
        for (int i = 0; i < locks.length(); i++) {
          JSONObject lock = locks.getJSONObject(i);
          pair(
              box,
              "At " + money(lock.getDouble("at")),
              "Protect " + money(lock.getDouble("protect")),
              GREEN);
        }
      JSONArray rules = plan.getJSONArray("rules");
      int step = s.getInt("step");
      pair(box, "Rolls completed", step + " / " + rules.length(), WHITE);
      if (step < rules.length()) {
        pair(box, "Next trigger", review.trigger, CYAN);
        StringBuilder sequence = new StringBuilder();
        for (int i = 0; i < rules.length(); i++) {
          JSONObject rule = rules.getJSONObject(i);
          String when = rule.getString("when");
          sequence
              .append(i + 1)
              .append(i < step ? " · Completed" : i == step ? " · Next" : " · Pending")
              .append(when.startsWith("spot") ? "\nSpot " : "\nNet P&L ")
              .append(when.endsWith("Above") ? "≥ " : "≤ ")
              .append(rule.getDouble("level"));
          if (rule.has("maxDebit"))
            sequence.append("\nDebit cap ").append(money(rule.getDouble("maxDebit")));
          JSONArray legs = rule.optJSONArray("legs");
          if (legs != null)
            for (int j = 0; j < legs.length(); j++) {
              JSONObject leg = legs.getJSONObject(j);
              sequence
                  .append("\n")
                  .append(leg.getString("side"))
                  .append(" ")
                  .append(leg.getInt("quantity"))
                  .append(" × ")
                  .append(Book.key(leg));
            }
          sequence.append("\n\n");
        }
        action(
            row(box),
            "View adjustment rules",
            1,
            CYAN,
            BUTTON,
            () ->
                new AlertDialog.Builder(a)
                    .setTitle("Approved sequence")
                    .setMessage(sequence.toString().trim())
                    .setPositiveButton("Done", null)
                    .show());
      }
      if (!s.optBoolean("paused") && s.has("quotes") && s.getJSONObject("quotes").has("ids"))
        action(row(box), "Dhan sandbox · rehearse entry", 1, DIM, BUTTON, () -> a.rehearse(s));
    } else {
      label(box, "Basket  " + id, 12, DIM, false, 0);
      for (String key : new String[] {"versions", "events", "reviewHistory"}) {
        JSONArray list = s.optJSONArray(key);
        if (list == null) continue;
        for (int i = list.length() - 1; i >= Math.max(0, list.length() - 3); i--) {
          JSONObject event = list.getJSONObject(i);
          String title =
              key.equals("versions")
                  ? "Plan v" + (i + 1) + " approved"
                  : event.optString("action", event.optString("reason"));
          pair(
              box,
              title,
              time(event.optLong("approved", event.optLong("time")), "dd MMM HH:mm 'IST'"),
              WHITE);
        }
      }
      action(
          row(box),
          "All plan versions & fills  ›",
          1,
          CYAN,
          BUTTON,
          () -> {
            try {
              new AlertDialog.Builder(a)
                  .setTitle(name + " · audit")
                  .setMessage(
                      s.getJSONArray("events").toString(2)
                          + "\n"
                          + s.getJSONArray("versions").toString(2))
                  .setPositiveButton("Done", null)
                  .show();
            } catch (Exception e) {
              a.warn(e);
            }
          });
    }
  }

  private final class Gauge extends View {
    final double loss, target, net;
    final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
    final RectF arc = new RectF();

    Gauge(double loss, double target, double net) {
      super(a);
      this.loss = loss;
      this.target = target;
      this.net = net;
      setContentDescription(
          "Net P&L "
              + PaperArchive.money(net)
              + ", loss threshold "
              + money(loss)
              + ", target "
              + money(target));
    }

    private Shader gradient;

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
      float x = w / 2f, y = h - dp(10), radius = Math.max(1, Math.min(x - dp(10), y - dp(12)));
      arc.set(x - radius, y - radius, x + radius, y + radius);
      gradient =
          new LinearGradient(
              arc.left,
              0,
              arc.right,
              0,
              new int[] {RED, 0xffd99ea9, 0xff97d6c7, GREEN},
              new float[] {0, .39f, .61f, 1},
              Shader.TileMode.CLAMP);
    }

    @Override
    protected void onDraw(Canvas c) {
      float x = arc.centerX(), y = arc.centerY(), radius = arc.width() / 2;
      pen.setStyle(Paint.Style.STROKE);
      pen.setStrokeWidth(dp(12));
      pen.setStrokeCap(Paint.Cap.ROUND);
      pen.setShader(gradient);
      c.drawArc(arc, 180, 180, false, pen);
      pen.setShader(null);
      pen.setStyle(Paint.Style.FILL);
      if (ManagementRisk.finite(net)) {
        double angle =
            Math.PI * (1 + Math.max(-1, Math.min(1, net / (net < 0 ? loss : target)))) / 2;
        float mx = x - radius * (float) Math.cos(angle), my = y - radius * (float) Math.sin(angle);
        pen.setColor(DARK);
        c.drawCircle(mx, my, dp(10), pen);
        pen.setColor(WHITE);
        c.drawCircle(mx, my, dp(8), pen);
      }
      pen.setTextAlign(Paint.Align.CENTER);
      pen.setTypeface(Typeface.DEFAULT_BOLD);
      pen.setColor(tint(net));
      String amount = PaperArchive.money(net);
      pen.setTextSize(dp(30));
      if (pen.measureText(amount) > radius * 1.48f)
        pen.setTextSize(dp(30) * radius * 1.48f / pen.measureText(amount));
      c.drawText(amount, x, y - dp(28), pen);
      pen.setColor(DIM);
      pen.setTypeface(Typeface.DEFAULT);
      pen.setTextSize(dp(14));
      c.drawText("Net P&L", x, y - dp(5), pen);
    }
  }

  private void tradingView(JSONObject x) {
    LinearLayout card=panel(LINE);
    label(card,"TradingView strategy",18,WHITE,true,0);
    pair(card,"Reported position",x.optString("symbol")+" · "+x.optString("position").toUpperCase(Locale.US),CYAN);
    pair(card,"Receiver",TvInbox.status(a),DIM);
    label(card,"Position as of "+SignalPanel.clock(x.optLong("time"))+" · advisory",12,DIM,false,0);
    space(card,8);
    label(card,"Latest webhook signal",16,WHITE,true,0);
    pair(card,x.optString("action").toUpperCase(Locale.US),
        String.format(Locale.US,"%,.2f · %s interval",x.optDouble("price"),x.optString("interval")),CYAN);
    label(card,SignalPanel.clock(x.optLong("time"))+(TvInbox.fresh(x)?" · Recent":" · Historical"),12,DIM,false,0);
    action(row(card),"Webhook details",1,CYAN,BUTTON,()->a.show(6));
  }

  void focusReview(String id) { select(id, 3); }

  void openReview(String id) {
    try {
      JSONObject s=a.ledger.read(id);
      Book.check(s!=null && "OPEN".equals(s.optString("status")), "Basket is no longer open");
      select(id,0);
      reviewMenu(s,new PaperReview(s,System.currentTimeMillis(),LocalSession.policy(a)));
    } catch(Exception e){a.warn(e);}
  }

  private void reviewMenu(JSONObject s, PaperReview r) {
    String id=s.optString("id");
    try{if(a.aiReviewModel.open(id))return;}catch(Exception error){a.warn(error);}
    new AlertDialog.Builder(a,android.R.style.Theme_Material_Dialog_Alert)
        .setTitle(r.name+" · Review plan")
        .setMessage("Active plan v"+s.optInt("version")+"\n"
            +(r.reason.isEmpty()?"On-demand review":r.reason)
            +"\nNext trigger · "+r.trigger
            +"\nCurrent legs · "+s.optJSONArray("legs").length()
            +"\nNet P&L · "+money(s.optDouble("net",Double.NaN))
            +(r.stale?"\nQuotes are stale.":"")
            +"\n\nShare the current basket snapshot. Import the returned JSON for this basket.")
        .setPositiveButton("Share with AI",(d,w)->{
          try{a.requestPlan(a.ledger.read(id));}catch(Exception e){a.warn(e);}
        })
        .setNeutralButton("Import revised JSON",(d,w)->a.pickAiFile(id))
        .setNegativeButton("Close",null).show();
  }

  private final class Range extends View {
    private final double loss, target, net;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    Range(double loss, double target, double net) {
      super(a);
      this.loss = loss;
      this.target = target;
      this.net = net;
      setContentDescription(
          "Basket net "
              + money(net)
              + ", loss threshold "
              + money(loss)
              + ", target "
              + money(target));
    }

    protected void onDraw(Canvas c) {
      float y = getHeight() / 2f, left = dp(6), right = getWidth() - left;
      float zero = left + (float) (loss / (loss + target)) * (right - left);
      float point =
          left + (float) Math.max(0, Math.min(1, (loss + net) / (loss + target))) * (right - left);
      paint.setStrokeWidth(dp(5));
      paint.setStrokeCap(Paint.Cap.ROUND);
      paint.setColor(0xff653647);
      c.drawLine(left, y, zero, y, paint);
      paint.setColor(0xff18534c);
      c.drawLine(zero, y, right, y, paint);
      paint.setColor(tint(net));
      c.drawLine(zero, y, point, y, paint);
      paint.setColor(WHITE);
      paint.setStrokeWidth(dp(1));
      c.drawLine(zero, y - dp(5), zero, y + dp(5), paint);
      c.drawCircle(point, y, dp(5), paint);
      paint.setColor(tint(net));
      c.drawCircle(point, y, dp(3), paint);
    }
  }
}
