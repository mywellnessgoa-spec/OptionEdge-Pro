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
  private String expanded = "", signature = "";
  private int filter, section;
  private final String[] filters = {"Open", "Paused", "Closed"};
  private final String[] sections = {"Legs", "Risk", "History"};

  PositionPanel(MainActivity activity, LinearLayout page) {
    a = activity;
    header = new LinearLayout(a);
    header.setOrientation(LinearLayout.VERTICAL);
    header.setPadding(dp(16), dp(10), dp(16), dp(4));
    LinearLayout title = row(header);
    label(title, "Position", 26, WHITE, true, 1);
    TextView stop = action(title, "■  Emergency stop", 0, RED, 0xff341c2a, a::emergencyStop);
    stop.setContentDescription(
        "Emergency stop. Stop monitoring and pause all paper baskets immediately");
    monitor = label(header, "", 13, DIM, false, 0);
    monitor.setOnClickListener(v -> status());
    monitor.setMinHeight(dp(38));
    line(header);
    content = column(page);
    LinearLayout fold = row(page);
    TextView toggle = action(fold, "Broker & journal tools   ▾", 1, DIM, PANEL, this::toggleTools);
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

  private void importPlan() {
    new AlertDialog.Builder(a)
        .setTitle("Manage AI plans")
        .setItems(
            new String[] {"Paste V9 plan", "Upload AI report / JSON", "Review uploaded JSON"},
            (d, i) -> {
              if (i == 0) a.pasteManagement();
              else if (i == 1) a.pickAiFile();
              else a.deployApprovedPaper();
            })
        .show();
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
    monitor.setText(
        "●  Paper   /   Dhan   ·   Local monitor " + state.toLowerCase(Locale.US) + "   ›");
    monitor.setTextColor(state.equals("Running") ? GREEN : !Monitor.running ? DIM : GOLD);
    try {
      List<JSONObject> all = a.ledger.list();
      List<PaperReview> active = PaperReview.open(all, now, LocalSession.policy(a));
      int paused = 0, due = 0;
      boolean stale = false;
      StringBuilder key =
          new StringBuilder(all.toString()).append(state).append(PaperReview.day(now));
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
      LinearLayout summary = panel(0xff234762);
      summary.setBackground(
          new GradientDrawable(
              GradientDrawable.Orientation.TL_BR, new int[] {0xff113451, 0xff0c1c31}));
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
      LinearLayout actions = row(content);
      action(
          actions,
          Monitor.running ? "Monitor status" : "Start monitoring",
          1,
          DARK,
          CYAN,
          () -> {
            if (Monitor.running) status();
            else a.startMonitoring();
          });
      space(actions, 8);
      action(actions, "Import AI plan", 1, CYAN, BUTTON, this::importPlan);
      space(content, 12);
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
      signature = key.toString();
    } catch (Exception e) {
      signature = "";
      content.removeAllViews();
      label(content, "Position data unavailable. Check your paper ledger.", 15, RED, true, 0);
      action(row(content), "Retry", 1, CYAN, BUTTON, this::redraw);
    }
  }

  private void card(JSONObject s, PaperReview review, long now) throws JSONException {
    String id = s.getString("id"),
        name = s.optString("strategyName", "NIFTY · " + id.substring(0, Math.min(id.length(), 6)));
    boolean open = review != null,
        paused = s.optBoolean("paused"),
        urgent = open && review.priority > 0,
        show = id.equals(expanded);
    double net = s.optDouble("net", Double.NaN);
    JSONObject plan = s.getJSONObject("plan");
    double loss = plan.getDouble("maxLoss"), target = plan.getDouble("targetProfit");
    LinearLayout box = panel(show ? CYAN : urgent ? 0xff87612b : LINE);
    LinearLayout head = column(box);
    LinearLayout tag = row(head);
    label(
        tag,
        "NIFTY   ·   " + s.getString("expiry") + "   ·   v" + s.getInt("version"),
        12,
        DIM,
        false,
        1);
    label(tag, show ? "Hide  ▴" : "Details  ▾", 13, CYAN, true, 0)
        .setOnClickListener(v -> head.performClick());
    LinearLayout headline = row(head);
    label(headline, name, 18, WHITE, true, 1);
    label(headline, PaperArchive.money(net), 17, tint(net), true, 0);
    head.setFocusable(true);
    head.setOnClickListener(
        v -> {
          expanded = show ? "" : id;
          section = open ? 0 : 2;
          redraw();
        });
    head.setContentDescription(
        (show ? "Collapse " : "Expand ")
            + name
            + ", "
            + PaperArchive.money(net)
            + ", expiry "
            + s.optString("expiry"));
    String stamp = time(s.optLong("last"), "HH:mm:ss 'IST'");
    String mark =
        !open
            ? s.optString("status").replace('_', ' ')
            : s.optLong("last") == 0
                ? "Awaiting quotes"
                : (review.stale ? "Stale · " : "Marked · ") + stamp;
    label(
        head,
        s.getJSONArray("legs").length() + " legs   ·   " + mark,
        12,
        open && review.stale ? GOLD : DIM,
        false,
        0);
    if (!s.optString("notice").isEmpty() && open)
      label(box, s.optString("notice"), 13, GOLD, false, 0);
    if (open) {
      space(box, 6);
      if (ManagementRisk.finite(net))
        box.addView(new Range(loss, target, net), new LinearLayout.LayoutParams(-1, dp(16)));
      LinearLayout limits = row(box);
      label(limits, "Loss limit  " + money(loss), 12, DIM, false, 1);
      label(limits, "Target  " + money(target), 12, DIM, false, 0);
      if (urgent) {
        TextView signal =
            label(box, "Review due   ·   " + review.reason + "  ›", 13, GOLD, true, 0);
        signal.setBackground(bg(0xff32281e, 0, 9));
        signal.setPadding(dp(9), dp(6), dp(9), dp(6));
        signal.setMinHeight(dp(40));
        signal.setOnClickListener(v -> reviewMenu(s, review));
      } else if (!paused)
        label(
            box,
            "Next review   "
                + time(
                    review.due,
                    PaperReview.day(now) == PaperReview.day(review.due)
                        ? "HH:mm 'IST'"
                        : "dd MMM HH:mm 'IST'"),
            13,
            DIM,
            false,
            0);
      if (s.has("planExpiresAt") && now >= s.optLong("planExpiresAt") && !urgent)
        label(box, "Plan expired · rolls paused", 13, GOLD, true, 0);
      space(box, 8);
      LinearLayout commands = row(box);
      action(commands, "AI review", 1, CYAN, BUTTON, () -> reviewMenu(s, review));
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
              expanded = id;
              section = 0;
              redraw();
            } catch (Exception e) {
              a.warn(e);
            }
          });
    }
    if (!show) return;
    space(box, 10);
    line(box);
    LinearLayout switcher = row(box);
    for (int i = 0; i < sections.length; i++) {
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
          });
    }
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
      pair(box, "Peak net", money(s.getDouble("peak")), WHITE);
      pair(box, "Realised gross", money(s.getDouble("realized")), WHITE);
      pair(box, "Paid costs", money(s.getDouble("costs")), WHITE);
      pair(box, "Original risk cap", money(s.getDouble("maxCumulativeLoss")), WHITE);
      pair(box, "Exit floor", money(Book.floor(plan, s.getDouble("peak"))), GOLD);
      pair(box, "Drawdown", money(s.getDouble("peak") - net), WHITE);
      pair(box, "To loss limit", money(Math.max(0, loss + net)), WHITE);
      pair(
          box,
          "Adjustments",
          s.getInt("step") + " / " + plan.getJSONArray("rules").length(),
          WHITE);
      if (open) {
        pair(box, "Next trigger", review.trigger, CYAN);
        label(box, ExpiryRisk.describe(s), 13, DIM, false, 0);
      }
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
    if (s.has("planExpiresAt"))
      label(
          box,
          "Plan expiry   " + time(s.getLong("planExpiresAt"), "dd MMM yyyy HH:mm 'IST'"),
          12,
          DIM,
          false,
          0);
    if (open) {
      space(box, 6);
      if (!paused && s.has("quotes") && s.getJSONObject("quotes").has("ids"))
        action(row(box), "Dhan sandbox · rehearse entry", 1, DIM, BUTTON, () -> a.rehearse(s));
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

  private void reviewMenu(JSONObject s, PaperReview r) {
    new AlertDialog.Builder(a)
        .setTitle(r.name + " · AI review")
        .setMessage(
            (r.reason.isEmpty() ? "Manual review" : r.reason)
                + "\nNext trigger · "
                + r.trigger
                + (r.stale ? "\nQuotes are stale. Refresh before relying on P&L." : "")
                + "\n\nShare the current basket, then import and approve the matching plan.")
        .setPositiveButton("Share position", (d, w) -> a.requestPlan(s))
        .setNeutralButton("Import plan", (d, w) -> importPlan())
        .setNegativeButton("Cancel", null)
        .show();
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
