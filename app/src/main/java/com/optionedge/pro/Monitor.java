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
  private final Map<String,String> reviewNotices=new HashMap<>();

  private void reviewNotice(JSONObject state) {
    try { postReview(state); }
    catch (RuntimeException | JSONException e) { android.util.Log.w("Monitor","Review notification unavailable"); }
  }

  private void postReview(JSONObject state) throws JSONException {
    String id=state.getString("id");
    NotificationManager notifications=getSystemService(NotificationManager.class);
    android.content.SharedPreferences settings=getSharedPreferences("reviews",0);
    if(!"OPEN".equals(state.optString("status")) || state.optBoolean("paused")
        || !settings.getBoolean("notify",true)){
      if(reviewNotices.remove(id)!=null)notifications.cancel(id,11);
      return;
    }
    PaperReview review=new PaperReview(state,System.currentTimeMillis(),settings.getInt("minutes",60));
    String key=state.getInt("version")+"-"+review.priority;
    if(review.priority==0){
      if(reviewNotices.remove(id)!=null)notifications.cancel(id,11);
    }else if(!key.equals(reviewNotices.get(id))){
      notifications.notify(id,11,eventNotification("AI review due · "+review.name+" · "+review.reason));
      reviewNotices.put(id,key);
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

  public int onStartCommand(Intent i, int flags, int id) {
    if (i == null || "STOP".equals(i.getAction())) {
      halt();
      return START_NOT_STICKY;
    }
    if (running) return START_NOT_STICKY;
    if (Build.VERSION.SDK_INT >= 26)
      getSystemService(NotificationManager.class)
          .createNotificationChannel(
              new NotificationChannel(
                  "paper", "Paper monitoring", NotificationManager.IMPORTANCE_LOW));
    startForeground(9, notification("Starting…"));
    running = true;
    String c = i.getStringExtra("client"), t = i.getStringExtra("token");
    worker.scheduleWithFixedDelay(() -> poll(c, t), 0, 6, TimeUnit.SECONDS);
    return START_NOT_STICKY;
  }

  void poll(String c, String t) {
    Ledger db = Ledger.get(this);
    try {
      Map<String, List<JSONObject>> groups = new TreeMap<>();
      for (JSONObject s : db.list()) {
        if (!"OPEN".equals(s.optString("status")) || s.optBoolean("paused")) reviewNotice(s);
        if ("OPEN".equals(s.getString("status")) && !s.optBoolean("paused")) {
          String date = s.getString("expiry");
          if (!groups.containsKey(date)) groups.put(date, new ArrayList<>());
          groups.get(date).add(s);
        }
      }
      if (groups.isEmpty()) {
        report("No unpaused baskets");
        return;
      }
      String date = new ArrayList<>(groups.keySet()).get(rotation++ % groups.size());
      JSONObject q = Feed.load(c, t, date, groups.get(date));
      int count = 0, errors = 0;
      for (JSONObject s : groups.get(date)) {
        synchronized (this) {
          if (stopped) return;
          try {
            JSONObject next = db.tick(s, q, false);
            count++;
            reviewNotice(next);
            if (next.getJSONArray("events").length() > s.getJSONArray("events").length()) {
              String info =
                  s.getString("id").substring(0, 6)
                      + " • "
                      + next.getString("notice")
                      + " ₹"
                      + next.getDouble("net");
              getSystemService(NotificationManager.class)
                  .notify(s.getString("id"), 10, eventNotification(info));
            }
          } catch (Exception ex) {
            errors++;
          }
        }
      }
      report(date + " • " + count + " updated • " + errors + " skipped");
    } catch (Exception ex) {
      report("Update failed • " + ex.getClass().getSimpleName() + " • retrying");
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
      message = text;
      getSystemService(NotificationManager.class).notify(9, notification(text));
    }
  }

  synchronized void halt() {
    stopped = true;
    running = false;
    worker.shutdownNow();
    message = "Stopped";
    stopForeground(true);
    stopSelf();
  }

  public void onTimeout(int id, int type) {
    halt();
  }

  public void onDestroy() {
    halt();
    super.onDestroy();
  }
}
