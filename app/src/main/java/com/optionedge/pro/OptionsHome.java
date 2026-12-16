package com.optionedge.pro;

import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.text.*;
import org.json.*;

final class OptionsHome extends LinearLayout {
  private static final int WHITE=0xfff1f6ff, SUB=0xffa6bad2, BLUE=0xff2addff,
      GREEN=0xff4af1af, RED=0xffff8593, LINE=0xff183451, PANEL=0xff0d2038;
  private final MainActivity a;
  private final LinearLayout market, positions;
  private final TextView stamp,health;
  private OptionSnapshot data;
  private static final int AMBER=0xffffc24a;
  private final LinearLayout alert;
  private String expanded, featured;
  private JSONObject indexes;
  private List<PaperReview> current=new ArrayList<>();
  private String lastPositions = "";

  OptionsHome(MainActivity activity) {
    super(activity);
    a=activity;
    setOrientation(VERTICAL);
    LinearLayout head=row(this);
    TextView brand=text(head,"» OptionEdge PRO",21,WHITE,true);
    brand.setGravity(Gravity.START);
    brand.setLayoutParams(new LayoutParams(0,-2,1));
    icon(head,android.R.drawable.ic_popup_reminder,"Notification centre",this::inbox);
    icon(head,android.R.drawable.ic_menu_preferences,"Settings",this::settings);
    LinearLayout mode=row(this);
    text(mode,"Paper mode",14,WHITE,true).setGravity(Gravity.START);
    stamp=text(mode,"",12,SUB,false);stamp.setGravity(Gravity.END);
    health=text(this,"",13,SUB,true);
    health.setOnClickListener(v->a.show(3));
    line(this);
    alert=column(this);
    market=column(this);
    positions=column(this);
    LinearLayout quick=row(this);
    TextView ai=action(quick,"✧  AI strategy",()->{a.show(4);a.analysis.select(true);top(4);});
    ai.setBackground(box(BLUE,BLUE));ai.setTextColor(NAVY);
    action(quick,"Build manually",()->{a.buildTab.performClick();a.show(1);top(1);});
    line(this);
    title("Market overview");
    actions("Market data",()->{a.show(4);a.analysis.select(false);top(4);},"Draft portfolios",()->a.show(5));
    actions("Dhan settings",()->a.show(3),"Manual signals",()->a.show(6));
  }
  private static final int NAVY=0xff030e20;
  private void top(int i){((ScrollView)a.screens[i].getParent()).scrollTo(0,0);}
  private GradientDrawable box(int color,int border){
    GradientDrawable bg=new GradientDrawable();
    bg.setColor(color);bg.setStroke(d(1),border);bg.setCornerRadius(d(11));return bg;
  }
  private void icon(LinearLayout p,int res,String label,Runnable click){
    ImageButton b=new ImageButton(a);
    b.setPadding(d(12),d(12),d(12),d(12));b.setImageResource(res);b.setColorFilter(WHITE);b.setBackgroundColor(NAVY);
    b.setContentDescription(label);b.setOnClickListener(v->click.run());
    p.addView(b,new LayoutParams(d(48),d(48)));
  }

  private int d(int n){ return a.dp(n); }
  private LinearLayout column(LinearLayout parent) {
    LinearLayout v=new LinearLayout(a);
    v.setOrientation(VERTICAL);
    parent.addView(v);
    return v;
  }
  private LinearLayout row(LinearLayout parent) {
    LinearLayout v=new LinearLayout(a);
    v.setGravity(Gravity.CENTER_VERTICAL);
    v.setPadding(0,d(5),0,d(5));
    parent.addView(v);
    return v;
  }
  private TextView text(LinearLayout p,String s,int size,int color,boolean bold) {
    TextView t=new TextView(a);
    t.setText(s);
    t.setTextColor(color==SUB && a.getSharedPreferences("reviews",0).getBoolean("contrast",false)?WHITE:color);
    t.setTextSize(size);
    if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
    t.setPadding(0,d(3),0,d(3));
    if(p.getOrientation()==HORIZONTAL){
      t.setGravity(Gravity.CENTER);
      p.addView(t,new LayoutParams(0,-2,1));
    }else p.addView(t);
    return t;
  }
  private void title(String s){text(this,s,19,WHITE,true);}
  private void line(LinearLayout p){
    View v=new View(a);
    v.setBackgroundColor(LINE);
    p.addView(v,new LayoutParams(-1,d(1)));
  }
  private TextView action(LinearLayout p,String s,Runnable run){
    TextView t=text(p,s,14,BLUE,true);
    GradientDrawable bg=new GradientDrawable();
    bg.setColor(PANEL);
    bg.setStroke(d(1),0xff247899);
    bg.setCornerRadius(d(11));
    t.setBackground(bg);
    t.setMinHeight(d(48));
    ((LayoutParams)t.getLayoutParams()).setMargins(d(3),d(3),d(3),d(3));
    t.setOnClickListener(v->run.run());
    t.setFocusable(true);
    return t;
  }
  private void actions(String x,Runnable rx,String y,Runnable ry){
    LinearLayout r=row(this);
    action(r,x,rx);
    action(r,y,ry);
  }
  private static String num(double v,String fmt){
    return ManagementRisk.finite(v)?String.format(Locale.US,fmt,v):"—";
  }
  private static String k(double v){return num(v,"%,.0f");}
  private static String rs(double v){return num(v,"₹%,.2f");}
  private void metrics(String[] labels,String... values){
    LinearLayout labelsRow=row(market), valuesRow=row(market);
    labelsRow.setPadding(0,d(6),0,0);
    valuesRow.setPadding(0,0,0,d(6));
    for(int i=0;i<labels.length;i++){
      text(labelsRow,labels[i],12,SUB,false);
      text(valuesRow,values[i],16,WHITE,true);
    }
    line(market);
  }
  private SimpleDateFormat format(String pattern){
    SimpleDateFormat f=new SimpleDateFormat(pattern,Locale.US);
    f.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
    f.setLenient(false);
    return f;
  }
  private String dateLabel(String date){
    SimpleDateFormat iso=format("yyyy-MM-dd");
    Date end=iso.parse(date,new ParsePosition(0));
    if(end==null||!iso.format(end).equals(date))return "Select expiry ▾";
    Date start=iso.parse(iso.format(new Date()),new ParsePosition(0));
    long days=(end.getTime()-start.getTime())/86400000L;
    return format("dd MMM yy").format(end)+(days<0?" · expired":" · "+days+" DTE")+" ▾";
  }
  void update(OptionSnapshot next){
    data=next;
    drawMarket();
  }
  void indexes(JSONObject values){
    indexes=values;
    if(a.active==0)drawMarket();
  }
  private boolean match(){
    return data!=null && data.expiry.equals(a.expiry.getText().toString());
  }
  void drawMarket(){
    market.removeAllViews();
    OptionSnapshot s=match()?data:null;
    LinearLayout heading=row(market);
    text(heading,"NIFTY 50",18,WHITE,true).setGravity(Gravity.START);
    boolean connected=a.client.length()>0 && a.token.length()>0;
    TextView refresh=text(heading,connected?"Refresh  ↻":"Connect Dhan  ›",14,BLUE,true);
    refresh.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);refresh.setMinHeight(d(44));
    refresh.setOnClickListener(v->{if(connected)a.fetch();else a.show(3);});
    if(s!=null){
      LinearLayout quote=row(market);
      TextView price=text(quote,num(s.spot,"%,.2f"),30,WHITE,true);
      price.setGravity(Gravity.START);((LayoutParams)price.getLayoutParams()).weight=2;
      double close=indexes==null?Double.NaN:indexes.optDouble("previousClose");
      if(close>0 && Math.abs(s.fetched-indexes.optLong("requestedAt"))<60000){
        double change=(s.spot/close-1)*100;
        text(quote,num(change,"%+.2f%%"),16,change>=0?GREEN:RED,true);
      }
    }
    LinearLayout date=row(market);
    action(date,dateLabel(a.expiry.getText().toString()),a::expiries);
    if(s==null)text(market,"Select an expiry to load a NIFTY snapshot. Manual inputs stay in Builder.",14,SUB,false);
    else{
      double vix=indexes==null?Double.NaN:indexes.optDouble("IndiaVIX");
      metrics(new String[]{"India VIX","ATM IV","OI PCR"},num(vix,"%.2f"),num(s.iv,"%.2f%%"),num(s.pcr,"%.2f"));
      if(ManagementRisk.finite(vix))
        text(market,"VIX snapshot · "+format("dd MMM HH:mm:ss 'IST'").format(new Date(indexes.optLong("requestedAt"))),11,SUB,false);
    }
    tick();
  }

  private void settings(){
    ReviewPolicy policy=LocalSession.policy(a);
    new android.app.AlertDialog.Builder(a).setTitle("OptionEdge settings")
      .setItems(new String[]{"Dhan market data","Broker connections","Paper risk & capital",
       (policy.adaptive?"Adaptive":"Fixed")+" reviews · "+policy.minutes+" min","Notifications",
       "AI strategy preferences","Performance & trades","Data storage & backup","Display & privacy","Manual inputs"},(dlg,i)->{
        PreferencesPanel panel=new PreferencesPanel(a);
        switch(i){
          case 0:a.show(3);break;
          case 1:BrokerPanel.show(a);break;
          case 2:panel.risk();break;
          case 3:panel.reviews();break;
          case 4:panel.notifications();break;
          case 5:a.show(4);a.analysis.select(true);top(4);break;
          case 6:new Performance(a).show();break;
          case 7:Performance.menu(a);break;
          case 8:panel.appearance();break;
          case 9:((ScrollView)getParent().getParent()).smoothScrollTo(0,getHeight());break;
        }
      }).show();
  }
  private String clock(long t){
    return format(PaperReview.day(t)==PaperReview.day(System.currentTimeMillis())?"HH:mm 'IST'":"dd MMM HH:mm 'IST'").format(new Date(t));
  }
  private String subtitle(PaperReview item){
    if(item.state.optBoolean("paused"))return "Paused";
    if(item.priority>0)return "Review due";
    return "Next review · "+clock(item.due);
  }
  private void inbox(){
    tick();
    ArrayList<PaperReview> alerts=new ArrayList<>();
    ArrayList<String> labels=new ArrayList<>();
    for(PaperReview item:current){
      if(item.priority==0 && !item.stale)continue;
      alerts.add(item);
      labels.add(item.name+"\n"+(item.priority>0?item.reason:"No fresh mark"));
    }
    android.app.AlertDialog.Builder dialog=new android.app.AlertDialog.Builder(a).setTitle("Notification centre");
    if(labels.isEmpty())dialog.setMessage("No pending basket alerts");
    else dialog.setItems(labels.toArray(new String[0]),(d,i)->review(alerts.get(i)));
    dialog.setNegativeButton("Close",null).show();
  }
  private void review(PaperReview item){
    new android.app.AlertDialog.Builder(a).setTitle(item.name+" · V"+item.state.optInt("version"))
        .setMessage((item.reason.isEmpty()?subtitle(item):item.reason)+"\nNext trigger · "+item.trigger
            +"\nPlan approved · "+clock(item.reviewed)
            +(item.stale?"\nNo fresh mark. Refresh in Position before relying on P&L.":"")
            +"\n\nExport the current paper basket for AI review, then import a fresh matching plan. Approval resets the review clock.")
        .setPositiveButton("Export to AI",(d,i)->a.requestPlan(item.state))
        .setNeutralButton("Import plan",(d,i)->a.pasteManagement())
        .setNegativeButton("Position",(d,i)->a.show(7)).show();
  }
  private void pair(LinearLayout p,String key,String value){
    LinearLayout r=row(p);
    text(r,key,13,SUB,false).setGravity(Gravity.START);
    text(r,value,13,WHITE,true).setGravity(Gravity.END);
  }
  private void card(PaperReview item,boolean open) throws JSONException{
    JSONObject s=item.state;
    LinearLayout box=column(positions);
    box.setPadding(d(10),d(5),d(10),d(5));
    if(open)box.setBackground(box(0xff061c32,BLUE));
    LinearLayout head=row(box);
    TextView name=text(head,item.name,16,WHITE,true);
    name.setGravity(Gravity.START);((LayoutParams)name.getLayoutParams()).weight=1.5f;
    double net=s.optDouble("net",Double.NaN);
    text(head,num(net,"₹%+,.2f")+(open?"  ▴":"  ▾"),15,net>=0?GREEN:net<0?RED:SUB,true).setGravity(Gravity.END);
    text(box,subtitle(item)+(item.stale?"   •   No fresh mark":""),12,item.priority>0?AMBER:SUB,false);
    box.setFocusable(true);
    if(a.getSharedPreferences("reviews",0).getBoolean("compact",false))box.setPadding(d(6),0,d(6),0);
    box.setOnClickListener(v->{expanded=open?"":item.id;lastPositions="";tick();});
    if(open){
      line(box);
      pair(box,"Next trigger",item.trigger);
      pair(box,"Plan version","V"+s.getInt("version"));
      pair(box,"Last approval",clock(item.reviewed));
      pair(box,"Expiry",s.getString("expiry"));
      TextView button=text(box,"Review basket  →",14,BLUE,true);
      button.setGravity(Gravity.CENTER);button.setMinHeight(d(44));
      button.setOnClickListener(v->review(item));
    }else line(positions);
  }
  void tick(){
    long now=System.currentTimeMillis();
    long age=match()?now-data.fetched:Long.MAX_VALUE;
    boolean stale=age<0||age>15000;
    stamp.setTextColor(stale?AMBER:SUB);
    stamp.setText(match()?(stale?"Stale · ":"Snapshot · ")+clock(data.fetched):"No snapshot");
    long beat=Monitor.heartbeat;
    boolean delayed=beat>0 && now-beat>30000;
    String connection=Monitor.retrying?"Retrying":!Monitor.running && Monitor.message.startsWith("Dhan")?"Reconnect":stale?(match()?"Delayed":Monitor.running?"Connecting":"Offline"):"Fresh snapshot";
    boolean verified=!stale && Monitor.verified(now,data.expiry);
    if(verified)connection="Live quotes";
    String engine=!Monitor.running?"Off":delayed?"Delayed":beat==0?"Starting":Monitor.retrying?"Retrying":Monitor.skipped?"Skipped marks":"Running";
    health.setText("● Dhan · "+connection+"    /    Local engine · "+engine+"  ›");
    health.setTextColor(stale||Monitor.retrying||delayed||Monitor.skipped?AMBER:verified?GREEN:SUB);
    if(a.ledger==null)return;
    try{
      List<JSONObject> all=a.ledger.list();
      List<PaperReview> reviews=PaperReview.open(all,now,LocalSession.policy(a));
      double daily=PaperReview.daily(all,now);
      StringBuilder signature=new StringBuilder().append(daily);
      boolean incomplete=false;
      for(PaperReview r:reviews){
        signature.append(r.id).append(r.state.optLong("last")).append(r.state.optInt("version"))
            .append(subtitle(r)).append(r.reason).append(r.stale);
        incomplete|=r.stale;
      }
      current=reviews;
      if(signature.toString().equals(lastPositions))return;
      lastPositions=signature.toString();
      alert.removeAllViews();positions.removeAllViews();
      PaperReview first=reviews.isEmpty()?null:reviews.get(0);
      boolean urgent=first!=null && first.priority>0;
      String nextFeatured=urgent?first.id:"";
      if(!nextFeatured.equals(featured)){featured=nextFeatured;if(urgent)expanded=null;}
      if(urgent){
        LinearLayout banner=column(alert);
        banner.setBackground(box(0xff2c2110,AMBER));
        banner.setPadding(d(12),d(7),d(12),d(7));
        LinearLayout action=row(banner);
        action.setPadding(0,0,0,0);
        text(action,"AI review due",15,AMBER,true).setGravity(Gravity.START);
        text(action,"Review basket →",15,AMBER,true).setGravity(Gravity.END);
        text(banner,first.name+" · "+first.reason,13,WHITE,false);
        banner.setFocusable(true);banner.setOnClickListener(v->review(first));
      }
      LinearLayout title=row(positions);
      TextView heading=text(title,"Paper portfolio",20,WHITE,true);
      heading.setGravity(Gravity.START);((LayoutParams)heading.getLayoutParams()).weight=2;
      TextView manager=text(title,"Position  ›",15,BLUE,true);
      manager.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);manager.setMinHeight(d(44));
      manager.setOnClickListener(v->a.show(7));
      line(positions);
      LinearLayout labels=row(positions),values=row(positions);
      text(labels,"Today’s P&L  ·  Calendar ›",13,BLUE,true).setOnClickListener(v->new Performance(a).show());
      text(labels,"Open baskets",13,SUB,false);
      text(values,num(daily,"₹%+,.2f"),21,daily>0?GREEN:daily<0?RED:WHITE,true);
      text(values,""+reviews.size(),21,WHITE,true);
      if(incomplete || !ManagementRisk.finite(daily))
        text(positions,ManagementRisk.finite(daily)?"Last recorded marks · stale":"Daily marks incomplete",12,AMBER,false);
      String month=PaperArchive.iso(PaperReview.day(now)).substring(0,7);
      int days=0,wins=0;double total=0;boolean missing=false;
      for(Map.Entry<Long,PaperArchive.Day> entry:PaperArchive.days(all).entrySet()){
        if(!PaperArchive.iso(entry.getKey()).startsWith(month))continue;
        PaperArchive.Day day=entry.getValue();
        if(day.incomplete){missing=true;continue;}
        days++;total=Book.sum(total,day.net);if(day.net>0)wins++;
      }
      if(days>0&&!missing){
        TextView stats=text(positions,"Month   "+PaperArchive.money(total)+"     ·     Winning days   "+Math.round(wins*100.0/days)+"%",13,SUB,false);
        stats.setOnClickListener(v->{Performance p=new Performance(a);p.tab=1;p.show();});
      }
      if(first==null)text(positions,"No open paper strategies",14,SUB,false);
      for(PaperReview r:reviews)card(r,expanded==null?urgent && r==first:r.id.equals(expanded));
    }catch(Exception e){
      current=Collections.emptyList();lastPositions="";alert.removeAllViews();
      positions.removeAllViews();text(positions,"Paper ledger unavailable",14,RED,false);
    }
  }
}
