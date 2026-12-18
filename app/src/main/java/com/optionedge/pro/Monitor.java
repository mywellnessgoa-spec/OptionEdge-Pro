package com.optionedge.pro;

import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

public class Monitor extends Service {
  static volatile String message = "Stopped";
  static volatile boolean running;
  private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
  private volatile boolean stopped;
  private int rotation;
  static volatile String requested = "";
  static volatile Quote latest;
  static volatile long heartbeat;
  static volatile long verifiedUntil;
  static volatile boolean skipped;

  static boolean verified(long now, String expiry) {
    Quote q = latest;
    return running
        && !retrying
        && !skipped
        && q != null
        && q.expiry.equals(expiry)
        && q.time <= now
        && now <= verifiedUntil;
  }

  static volatile boolean retrying;

  static final class Quote {
    final JSONObject data;
    final String expiry;
    final long time;

    Quote(JSONObject d, String e, long t) {
      data = d;
      expiry = e;
      time = t;
    }
  }

  private volatile int generation;
  private java.util.concurrent.ScheduledFuture<?> task;
  private String nearest = "";
  private long nearestDay = -1;
  private boolean alerted;
  private long warnedExpiry;
  private final Map<String, Long> recorded = new HashMap<>();

  private boolean notices(String name) {
    return getSharedPreferences("reviews", 0).getBoolean(name, true);
  }

  static long expiryHint(String token) {
    try {
      String part = token.split("[.]")[1];
      long seconds =
          new JSONObject(
                  new String(
                      android.util.Base64.decode(part, android.util.Base64.URL_SAFE), "UTF-8"))
              .getLong("exp");
      return seconds > 0 && seconds < 10000000000L ? seconds * 1000L : 0;
    } catch (Exception e) {
      return 0;
    }
  }

  private final Map<String, String> reviewNotices = new HashMap<>();

  private void reviewNotice(JSONObject state) {
    try {
      postReview(state);
    } catch (RuntimeException | JSONException e) {
      android.util.Log.w("Monitor", "Review notification unavailable");
    }
  }

  private void postReview(JSONObject state) throws JSONException {
    String id = state.getString("id");
    NotificationManager notifications = getSystemService(NotificationManager.class);
    android.content.SharedPreferences settings = getSharedPreferences("reviews", 0);
    if (!"OPEN".equals(state.optString("status"))
        || state.optBoolean("paused")
        || !settings.getBoolean("notify", true)) {
      if (reviewNotices.remove(id) != null) notifications.cancel(id, 11);
      return;
    }
    PaperReview review =
        new PaperReview(state, System.currentTimeMillis(), LocalSession.policy(this));
    String key = state.getInt("version") + "-" + review.priority;
    if (review.priority == 0) {
      if (reviewNotices.remove(id) != null) notifications.cancel(id, 11);
    } else if (!key.equals(reviewNotices.get(id))) {
      notifications.notify(
          id, 11, eventNotification("AI review due · " + review.name + " · " + review.reason));
      reviewNotices.put(id, key);
    }
  }

  public IBinder onBind(Intent i) {
    return null;
  }

  Notification notification(String text) {
    Notification.Builder b =
        Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, "paper")
            : new Notification.Builder(this);
    return b.setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle("OptionEdge • Paper")
        .setContentText(text)
        .setStyle(new Notification.BigTextStyle().bigText(text))
        .setVisibility(Notification.VISIBILITY_PRIVATE)
        .addAction(
            android.R.drawable.ic_menu_view,
            "View positions",
            PendingIntent.getActivity(
                this,
                3,
                new Intent(this, MainActivity.class)
                    .setAction("com.optionedge.pro.MANAGER")
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE))
        .setOnlyAlertOnce(true)
        .setOngoing(true)
        .setContentIntent(
            PendingIntent.getActivity(
                this, 1, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
        .addAction(
            android.R.drawable.ic_media_pause,
            "Stop monitoring",
            PendingIntent.getService(
                this,
                2,
                new Intent(this, Monitor.class).setAction("STOP"),
                PendingIntent.FLAG_IMMUTABLE))
        .build();
  }

  public synchronized int onStartCommand(Intent i, int flags, int id) {
    if (i != null && "STOP".equals(i.getAction())) LocalSession.disable(this);
    if (!LocalSession.enabled(this)) {
      halt();
      return START_NOT_STICKY;
    }
    if (running && (i == null || !"RENEW".equals(i.getAction()))) return START_STICKY;
    if (Build.VERSION.SDK_INT >= 26)
      getSystemService(NotificationManager.class)
          .createNotificationChannel(
              new NotificationChannel(
                  "paper", "Paper monitoring", NotificationManager.IMPORTANCE_LOW));
    startForeground(9, notification("Starting…"));
    running = true;
    int serial = ++generation;
    skipped = false;
    verifiedUntil = 0;
    alerted = false;
    if (task != null) task.cancel(true);
    retrying = false;
    latest = null;
    heartbeat = 0;
    message = "Connecting";
    task =
        worker.scheduleWithFixedDelay(
            () -> {
              if (stopped || serial != generation) return;
              try {
                try {
                  LocalFiles.daily(this, false);
                } catch (RuntimeException e) {
                  android.util.Log.w("Monitor", "Local backup unavailable");
                }
                TvInbox.poll(this);
                JSONArray session = LocalSession.read(this);
                String client = session.getString(0), token = session.getString(1);
                long hint = expiryHint(token), now = System.currentTimeMillis();
                if (notices("tokenAlert")
                    && hint > now
                    && hint - now <= 1800000L
                    && warnedExpiry != hint) {
                  warnedExpiry = hint;
                  alert("Dhan session may expire within 30 minutes · review your token");
                }
                poll((path, body) -> Feed.post(client, token, path, body), serial);
              } catch (Exception ex) {
                denied(serial);
              }
            },
            0,
            6,
            TimeUnit.SECONDS);
    return START_STICKY;
  }

  synchronized void denied(int serial) {
    if (stopped || serial != generation) return;
    LocalSession.disable(this);
    halt();
    message = "Dhan access unavailable · reconnect";
    alert(message);
  }

  void alert(String text) {
    try {
      getSystemService(NotificationManager.class).notify(12, eventNotification(text));
    } catch (RuntimeException ignored) {
    }
  }

  void poll(Feed.Source transport, int serial) {
    MarketExecution.refresh(false);
    Ledger db = Ledger.get(this);
    try {
      Map<String, List<JSONObject>> groups = new TreeMap<>();
      for (JSONObject s : db.list()) {
        reviewNotice(s);
        if ("OPEN".equals(s.getString("status")) && !s.optBoolean("paused")) {
          String date = s.getString("expiry");
          if (!groups.containsKey(date)) groups.put(date, new ArrayList<>());
          groups.get(date).add(s);
        }
      }
      long now = System.currentTimeMillis();
      java.text.SimpleDateFormat iso = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
      iso.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
      String chosen = requested;
      if (chosen.compareTo(iso.format(new Date(now))) < 0) chosen = "";
      String date;
      if (groups.isEmpty()) {
        if (chosen.isEmpty() && nearestDay != PaperReview.day(now)) {
          nearest = Feed.nearest(transport);
          nearestDay = PaperReview.day(now);
        }
        date = chosen.isEmpty() ? nearest : chosen;
      } else date = new ArrayList<>(groups.keySet()).get(rotation++ % groups.size());
      Feed.Source source =
          (path, body) -> {
            long start = System.currentTimeMillis();
            JSONObject data = transport.get(path, body);
            if (path.equals("optionchain") && !stopped && serial == generation) {
              data.getJSONObject("oc");
              Book.positive(data, "last_price");
              verifiedUntil = 0;
              latest = new Quote(data, date, start);
              if (!recorded.containsKey(date) || start - recorded.get(date) >= 300000) {
                recorded.put(date, start);
                LocalFiles.worker.execute(
                    () -> {
                      try {
                        JSONObject chain = data.getJSONObject("oc");
                        OptionSnapshot snap =
                            new OptionSnapshot(chain, data.getDouble("last_price"), date, start);
                        JSONObject summary = MarketResearch.market(snap, chain);
                        summary.remove("contracts");
                        summary.put("requestedAt", start);
                        LocalFiles.journal(this, "market", summary.toString());
                      } catch (Exception ignored) {
                      }
                    });
              }
            }
            return data;
          };
      if (groups.isEmpty()) {
        source.get(
            "optionchain",
            new JSONObject()
                .put("UnderlyingScrip", 13)
                .put("UnderlyingSeg", "IDX_I")
                .put("Expiry", date));
        if (serial != generation || stopped) return;
        retrying = false;
        alerted = false;
        skipped = false;
        report("Dhan snapshot · No unpaused baskets");
        return;
      }
      MarketSessionManager.State session=MarketExecution.SESSION.status(ExecutionGuard.NSE);
      if(!MarketSessionManager.open(session)){
        report("Paper execution paused · "+session.name().replace('_',' '));
        return;
      }
      JSONObject q = Feed.load(source, date, groups.get(date));
      if (serial != generation || stopped) return;
      retrying = false;
      int count = 0, errors = 0;
      for (JSONObject s : groups.get(date)) {
        synchronized (this) {
          if (stopped || serial != generation || !LocalSession.enabled(this)) return;
          try {
            JSONObject next = db.tick(s, q, false);
            count++;
            reviewNotice(next);
            if (notices("events")
                && next.getJSONArray("events").length() > s.getJSONArray("events").length()) {
              String info =
                  s.getString("id").substring(0, 6)
                      + " • "
                      + next.getString("notice")
                      + " ₹"
                      + next.getDouble("net");
              getSystemService(NotificationManager.class)
                  .notify(s.getString("id"), 10, eventNotification(info));
            }
          } catch (ExecutionGuard.Rejected rejected) {
            errors++;
            if(rejected.code==ExecutionGuard.Code.PLAN_EXPIRED){
              try{reviewNotice(s);}catch(Exception ignored){}
            }
          } catch (Exception ex) {
            errors++;
          }
        }
      }
      if (stopped || serial != generation) return;
      skipped = errors > 0;
      if (skipped) {
        if (!alerted) alert("Paper update skipped · check contract quotes in Position");
        alerted = true;
      } else {
        alerted = false;
        JSONObject times = q.getJSONObject("times");
        long oldest = q.getLong("time");
        for (Iterator<String> keys = times.keys(); keys.hasNext(); )
          oldest = Math.min(oldest, times.getLong(keys.next()));
        if (count > 0 && times.length() > 0) verifiedUntil = oldest + 15000;
      }
      int open = 0;
      for (JSONObject state : db.list())
        if ("OPEN".equals(state.optString("status")) && !state.optBoolean("paused")) open++;
      double daily = PaperReview.daily(db.list(), System.currentTimeMillis());
      report(
          open
              + " active · "
              + count
              + " updated · "
              + errors
              + " skipped"
              + (!getSharedPreferences("reviews", 0).getBoolean("private", true)
                      && ManagementRisk.finite(daily)
                  ? String.format(Locale.US, " · Day ₹%,.2f", daily)
                  : ""));
    } catch (Feed.AccessDenied e) {
      denied(serial);
    } catch (Exception ex) {
      if (serial != generation || stopped) return;
      retrying = true;
      report("Update failed · retrying");
      if (!alerted && notices("connection")) {
        alerted = true;
        alert("Paper monitoring interrupted · check Dhan and network");
      }
    }
  }

  Notification eventNotification(String text) {
    Notification n = notification(text);
    n.flags = (n.flags & ~Notification.FLAG_ONGOING_EVENT) | Notification.FLAG_AUTO_CANCEL;
    n.actions = null;
    return n;
  }

  synchronized void report(String text) {
    if (!stopped) {
      heartbeat = System.currentTimeMillis();
      java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("HH:mm:ss", Locale.US);
      fmt.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
      message = text + " · " + fmt.format(new Date(heartbeat)) + " IST";
      getSystemService(NotificationManager.class).notify(9, notification(message));
    }
  }

  synchronized void halt() {
    if (stopped) return;
    stopped = true;
    skipped = false;
    verifiedUntil = 0;
    latest = null;
    heartbeat = 0;
    retrying = false;
    running = false;
    worker.shutdownNow();
    message = "Stopped";
    stopForeground(true);
    stopSelf();
  }

  public void onTimeout(int id, int type) {
    alert("Android monitoring time limit reached · reopen OptionEdge");
    halt();
  }

  public void onDestroy() {
    halt();
    super.onDestroy();
  }
}
