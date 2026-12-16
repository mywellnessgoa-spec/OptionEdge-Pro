package com.optionedge.pro;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;
import org.json.*;

final class AnalysisPanel {
  private final MainActivity a;
  private final LinearLayout data,ai,latest;
  private final TextView left,right,quote,time,aiTime;
  final EditText capital,loss;
  private final Spinner horizon,style;
  private static final int CYAN=0xff30e2fc,INK=0xfff4f8ff,MUTED=0xffabc0db,NAVY=0xff031122;
  private static final String SNAP="research-request",DRAFT="research-proposal";
  private OptionSnapshot snapshot;
  private JSONObject market,context;
  private final Map<String,JSONObject> prior=new HashMap<>();
  private boolean full,loading;
  private long nextLoad;
  private String saving;
  private final SharedPreferences prefs;

  AnalysisPanel(MainActivity activity){
    a=activity;
    prefs=a.getPreferences(0);
    LinearLayout parent=a.root;
    text(parent,"Analysis",24,INK,true);
    quote=text(parent,"",16,INK,true);
    quote.setOnClickListener(v->a.expiries());
    quote.setMinHeight(a.dp(44));
    LinearLayout bar=row(parent);
    left=action(bar,"Market Data",()->select(false));
    right=action(bar,"AI Strategy",()->select(true));
    time=text(parent,"",12,MUTED,false);
    data=column(parent);
    ai=column(parent);
    aiTime=text(ai,"",13,MUTED,false);
    text(ai,"Trading preferences",19,INK,true);
    LinearLayout fields=row(ai);
    a.root=column(fields);
    capital=a.field("Capital • ₹",a.getSharedPreferences("reviews",0).getString("capital",prefs.getString("ai-capital","")));
    a.root=column(fields);
    loss=a.field("Loss limit • ₹",a.getSharedPreferences("reviews",0).getString("basket",prefs.getString("ai-loss","")));
    for(EditText t:new EditText[]{capital,loss})t.setInputType(8194);
    LinearLayout choices=row(ai);
    a.root=column(choices);
    a.label("Holding period");
    horizon=a.spinner("Intraday","Weekly","To expiry");
    a.root=column(choices);
    a.label("Strategy type");
    style=a.spinner("AI decides","Debit spread","Credit spread","Iron condor","Long options");
    horizon.setSelection(prefs.getInt("ai-horizon",0));
    style.setSelection(prefs.getInt("ai-style",0));
    a.root=parent;
    fill(action(ai,"↑   Export data to AI",this::export),true);
    action(ai,"↓   Import AI strategy",this::importMenu);
    latest=column(ai);
    select(false);
    render();
    latest();
  }

  private LinearLayout column(LinearLayout p){
    LinearLayout v=new LinearLayout(a);
    v.setOrientation(LinearLayout.VERTICAL);
    p.addView(v,p.getOrientation()==LinearLayout.HORIZONTAL?
        new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2));
    return v;
  }
  private LinearLayout row(LinearLayout p){
    LinearLayout v=new LinearLayout(a);
    v.setGravity(Gravity.CENTER_VERTICAL);
    p.addView(v);
    return v;
  }
  private TextView text(LinearLayout p,String s,int size,int color,boolean bold){
    TextView v=new TextView(a);
    v.setText(s);v.setTextSize(size);v.setTextColor(color);
    if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
    v.setPadding(a.dp(2),a.dp(5),a.dp(2),a.dp(5));
    if(p.getOrientation()==LinearLayout.HORIZONTAL){
      v.setGravity(Gravity.CENTER);
      p.addView(v,new LinearLayout.LayoutParams(0,-2,1));
    }else p.addView(v);
    return v;
  }
  private void line(LinearLayout p){
    View v=new View(a);v.setBackgroundColor(0xff21415c);
    p.addView(v,new LinearLayout.LayoutParams(-1,a.dp(1)));
  }
  private void fill(TextView t,boolean selected){
    GradientDrawable bg=new GradientDrawable();
    bg.setCornerRadius(a.dp(10));bg.setColor(selected?CYAN:0xff071d34);
    bg.setStroke(a.dp(1),selected?CYAN:0xff27769c);
    t.setBackground(bg);t.setTextColor(selected?NAVY:INK);t.setSelected(selected);
  }
  private TextView action(LinearLayout p,String name,Runnable fn){
    TextView v=text(p,name,15,INK,true);
    v.setGravity(Gravity.CENTER);v.setMinHeight(a.dp(48));
    ((LinearLayout.LayoutParams)v.getLayoutParams()).setMargins(a.dp(2),a.dp(4),a.dp(2),a.dp(4));
    fill(v,false);v.setFocusable(true);v.setOnClickListener(x->fn.run());
    return v;
  }
  void indexes(JSONObject values){
    if(context==null)context=values;
    else try{
      context.put("IndiaVIX",values.opt("IndiaVIX")).put("indexRequestedAt",values.optLong("requestedAt"));
    }catch(JSONException ex){a.warn(ex);}
    if(a.active==4)render();
  }
  void select(boolean strategy){
    fill(left,!strategy);fill(right,strategy);
    data.setVisibility(strategy?View.GONE:View.VISIBLE);
    ai.setVisibility(strategy?View.VISIBLE:View.GONE);
    if(strategy)latest();
  }
  private String fmt(double n,String pattern){
    return ManagementRisk.finite(n)?String.format(Locale.US,pattern,n):"—";
  }
  private String price(double n){return fmt(n,"%,.2f");}
  private String clock(long t){
    java.text.SimpleDateFormat f=new java.text.SimpleDateFormat("dd MMM HH:mm:ss 'IST'",Locale.US);
    f.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));return f.format(new Date(t));
  }
  private boolean matching(){
    return snapshot!=null && snapshot.expiry.equals(a.expiry.getText().toString());
  }
  void tick(){
    long age=matching()?System.currentTimeMillis()-snapshot.fetched:Long.MAX_VALUE;
    boolean stale=age<0||age>15000;
    time.setTextColor(stale?0xffffc268:MUTED);
    time.setText(matching()?(stale?"Stale snapshot · ":"Chain requested · ")+clock(snapshot.fetched):"No matching snapshot");
  }
  void update(OptionSnapshot s,JSONObject packet){
    try{
      JSONObject previous=prior.get(s.expiry);
      if(previous!=null && previous.getLong("time")<s.fetched){
        packet.put("previousSnapshot",previous);
        putDifference(packet,"rollingStraddleChange",s.straddle,previous.optDouble("straddle"));
        putDifference(packet,"atmIVChangePoints",s.iv,previous.optDouble("iv"));
        putDifference(packet,"pcrChange",s.pcr,previous.optDouble("pcr"));
        putDifference(packet,"maxPainChange",s.pain,previous.optDouble("pain"));
        if(previous.optDouble("strike")==s.atm.k)
          putDifference(packet,"fixedStraddleChange",s.straddle,previous.optDouble("straddle"));
      }
      JSONObject point=new JSONObject().put("time",s.fetched).put("strike",s.atm.k).put("spot",s.spot);
      MarketResearch.put(point,"iv",s.iv);MarketResearch.put(point,"pcr",s.pcr);
      MarketResearch.put(point,"pain",s.pain);MarketResearch.put(point,"straddle",s.straddle);
      prior.put(s.expiry,point);
    }catch(JSONException ex){a.warn(ex);}
    snapshot=s;market=packet;full=false;
    if(a.active==4)render();
  }
  private void putDifference(JSONObject o,String key,double current,double previous) throws JSONException {
    MarketResearch.put(o,key,current-previous);
  }
  private void triple(String... entries){
    LinearLayout names=row(data),values=row(data);
    for(int i=0;i<6;i+=2){
      text(names,entries[i],12,MUTED,false);text(values,entries[i+1],15,INK,true);
    }
    line(data);
  }
  void render(){
    data.removeAllViews();
    boolean ok=matching();
    String e=a.expiry.getText().toString();
    quote.setText("NIFTY 50   "+(ok?price(snapshot.spot):"—")+"    •    "+(e.isEmpty()?"Select expiry":e)+"  ▾");
    tick();
    aiTime.setText(ok?"Export uses this chain · ₹"+a.fee.getText()+" per fill per leg"
        +(context==null?" · No bars loaded":" · Context "+clock(context.optLong("requestedAt"))):"Refresh Market Data before exporting.");
    if(!ok){
      text(data,"Select a NIFTY expiry and refresh the chain. Manual Builder prices are excluded.",15,MUTED,false);
      action(data,"Connect Dhan",()->a.show(3));
    }
    LinearLayout tools=row(data);
    action(tools,"Refresh chain",a::fetch);
    if(ok)action(tools,loading?"Loading…":"Load VIX & bars",this::load);
    if(ok){
      OptionSnapshot s=snapshot;
      triple("ATM Call",price(s.atm.call),"Straddle",price(s.straddle),"ATM Put",price(s.atm.put));
      triple("Call Δ OI (L)",fmt(market.optDouble("callChange")/1e5,"%+.2f"),
          "Put Δ OI (L)",fmt(market.optDouble("putChange")/1e5,"%+.2f"),"OI PCR",price(s.pcr));
      triple("India VIX",context==null?"—":price(context.optDouble("IndiaVIX")),
          "ATM IV",fmt(s.iv,"%.2f%%"),"Max pain",fmt(s.pain,"%,.0f"));
      text(data,"Expiry breakevens · before costs    "+price(s.atm.k-s.straddle)+" – "+price(s.atm.k+s.straddle),13,INK,false);
      LinearLayout heading=row(data);
      text(heading,full?"Option chain":"Near ATM",18,INK,true);
      action(heading,full?"Near ATM":"Full chain  ›",()->{full=!full;render();});
      LinearLayout cols=row(data);
      for(String label:new String[]{"Call OI (L)","CE ₹","Strike","PE ₹","Put OI (L)"})text(cols,label,11,MUTED,false);
      int start=full?0:Math.max(0,Math.min(s.rows.size()-5,s.rows.indexOf(s.atm)-2));
      int last=full?s.rows.size():Math.min(s.rows.size(),start+5);
      for(OptionSnapshot.Strike r:s.rows.subList(start,last)){
        LinearLayout item=row(data);
        if(r==s.atm)item.setBackgroundColor(0xff074353);
        text(item,price(r.co/1e5),12,0xffff9296,true);
        text(item,price(r.call),12,INK,false);
        text(item,fmt(r.k,"%,.0f"),13,CYAN,true);
        text(item,price(r.put),12,INK,false);
        text(item,price(r.po/1e5),12,0xff53efb2,true);
        item.setMinimumHeight(a.dp(40));
        item.setOnClickListener(v->details(r));line(data);
      }
      text(data,"Tap a strike for OI changes, Greeks, liquidity and Builder. L = lakh. — = unavailable.",12,MUTED,false);
      action(data,"OI, volume & volatility  ›",this::summary);
      action(data,"Technicals & session levels  ›",this::technicals);
    }
    LinearLayout links=row(data);
    action(links,"PCR / max pain",()->{if(matching())summary();else a.marketStats();});
    action(links,"Risk and payoff",()->a.show(2));
  }
  private void load(){
    long now=System.currentTimeMillis();
    if(loading)return;
    if(now<nextLoad){Toast.makeText(a,"Wait 15 seconds between requests",Toast.LENGTH_SHORT).show();return;}
    String c=a.client.getText().toString(),t=a.token.getText().toString();
    if(c.isEmpty()||t.isEmpty()){a.show(3);return;}
    OptionSnapshot target=snapshot;
    loading=true;nextLoad=now+15000;render();
    new Thread(()->{
      JSONObject result=null;
      try{result=MarketResearch.context((path,payload)->Feed.post(c,t,path,payload),now);}
      catch(Exception ignored){}
      JSONObject value=result;
      a.runOnUiThread(()->{
        loading=false;
        if(a.isDestroyed()||a.isFinishing())return;
        if(target==snapshot){context=value;a.home.indexes(value);}
        if(a.active==4){render();if(target==snapshot && matching())technicals();}
      });
    }).start();
  }
  private void info(String title,String msg){
    new AlertDialog.Builder(a).setTitle(title).setMessage(msg).setPositiveButton("Done",null).show();
  }
  private void summary(){
    StringBuilder b=new StringBuilder();
    String[] keys=("callOI putOI callChange putChange callVolume putVolume volumePCR oiPCR maxPain atmIV "
        +"putMinusCallIV highestPutBelowOrAtSpot highestCallAboveOrAtSpot calendarDTE straddlePctSpot "
        +"oneSigmaPointsCalendarEstimate").split(" ");
    String[] labels={"Call OI","Put OI","Call OI change","Put OI change","Call volume","Put volume",
        "Volume PCR","OI PCR","Max pain","ATM IV %","Put − call IV","Put OI peak ≤ spot",
        "Call OI peak ≥ spot","Calendar DTE","Straddle % of spot","1σ move estimate · points"};
    for(int i=0;i<keys.length;i++)b.append(labels[i]).append("   ").append(price(market.optDouble(keys[i]))).append("\n");
    JSONObject previous=market.optJSONObject("previousSnapshot");
    if(previous!=null){
      b.append("\nChanges since ").append(clock(previous.optLong("time"))).append("\n");
      for(String key:"rollingStraddleChange fixedStraddleChange atmIVChangePoints pcrChange maxPainChange".split(" "))
        b.append(key).append("   ").append(price(market.optDouble(key))).append("\n");
    }
    b.append("\n1σ uses ATM IV and calendar days / 365. No intraday adjustment.");
    info("Chain totals · raw units",b+"\nIV skew in percentage points. OI levels are observations, not forecasts.");
  }
  private void technicals(){
    if(context==null){info("Historical data","Tap Load VIX & bars. No candles loaded.");return;}
    StringBuilder b=new StringBuilder("Requested "+clock(context.optLong("requestedAt"))+"\nIndia VIX  "+price(context.optDouble("IndiaVIX")));
    for(String key:new String[]{"5m","15m"}){
      JSONObject x=context.optJSONObject(key);
      b.append("\n\n").append(key).append(" · ");
      if(x==null){b.append("Unavailable");continue;}
      b.append(clock(x.optLong("lastBarEnd")));
      for(String name:"close EMA20 RSI14 ATR14 sessionHigh sessionLow previousHigh previousLow openingHigh openingLow".split(" "))
        b.append("\n").append(name).append("   ").append(price(x.optDouble(name)));
    }
    info("Completed NIFTY candles",b+"\n\nIndex VWAP, market breadth, futures, events and IV history unavailable.");
  }
  private void details(OptionSnapshot.Strike r){
    StringBuilder b=new StringBuilder("Call   /   Put · raw units\n");
    JSONObject contracts=market.optJSONObject("contracts");
    String key=Long.toString((long)r.k);
    JSONObject c=contracts.optJSONObject(key+"CE"),p=contracts.optJSONObject(key+"PE");
    if(c==null||p==null)return;
    for(String k:(MarketResearch.FIELDS+" spread oiChange priceChange volumeChange intrinsic timeValue delta gamma theta vega rho buildupHeuristic").split(" "))
      b.append("\n").append(k).append("   ").append(c.optString(k,"—")).append(" / ").append(p.optString(k,"—"));
    AlertDialog.Builder d=new AlertDialog.Builder(a).setTitle("NIFTY "+key).setMessage(b).setNegativeButton("Close",null);
    if(ManagementRisk.finite(r.call))d.setPositiveButton("CE → Builder",(v,i)->leg(r,0));
    if(ManagementRisk.finite(r.put))d.setNeutralButton("PE → Builder",(v,i)->leg(r,1));
    d.show();
  }
  private void leg(OptionSnapshot.Strike r,int side){
    a.editing=-1;a.type.setSelection(side);a.strike.setText(""+r.k);
    a.premium.setText(""+(side==0?r.call:r.put));a.show(1);
  }
  private void export(){
    try{
      Book.check(matching(),"Refresh a matching chain first");
      Book.check(!loading,"Wait for context data to finish loading");
      JSONObject request=StrategyResearch.request(market,context,a.n(capital),a.n(loss),a.n(a.fee),
          horizon.getSelectedItem().toString(),style.getSelectedItem().toString(),System.currentTimeMillis());
      String json=request.toString();
      Book.check(json.getBytes("UTF-8").length<=1500000,"Chain exceeds export limit");
      String summary="NIFTY "+snapshot.expiry+" · "+market.getJSONObject("contracts").length()+" contract slots\n"
          +"Requested "+clock(snapshot.fetched)+(request.getBoolean("staleAtExport")?" · STALE":"")
          +"\nIncludes all available strikes, quotes, Greeks, preferences and any loaded bars. "
          +"No credentials. Missing data is marked or omitted. Refresh prices before use. "
          +"A new export replaces your previous request and draft.\n\n"+request.getString("limitations");
      AlertDialog.Builder dialog=new AlertDialog.Builder(a).setTitle("Share research snapshot?")
          .setMessage(summary).setNegativeButton("Cancel",null)
          .setPositiveButton("Save JSON",(d,i)->{
            saving=json;
            a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json")
                .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"NIFTY-research.json"),8101);
          });
      if(json.length()<180000)dialog.setNeutralButton("Share text",(d,i)->{
        remember(json);
        a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT,json),"Share research"));
      });
      dialog.show();
    }catch(Exception e){a.warn(e);}
  }
  private void remember(String json){
    LocalFiles.journal(a,"request",json);
    prefs.edit().putString(SNAP,json).remove(DRAFT).putString("ai-capital",capital.getText().toString())
        .putString("ai-loss",loss.getText().toString()).putInt("ai-horizon",horizon.getSelectedItemPosition())
        .putInt("ai-style",style.getSelectedItemPosition()).apply();
    latest();
  }
  private void importMenu(){
    EditText input=new EditText(a);
    input.setHint("Paste strategy JSON");input.setMaxLines(6);
    new AlertDialog.Builder(a).setTitle("Import AI strategy").setView(input)
        .setNegativeButton("Cancel",null).setPositiveButton("Review",(d,i)->accept(input.getText().toString()))
        .setNeutralButton("Open file",(d,i)->a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),8102)).show();
  }
  void file(int code,Uri uri){
    try{
      if(code==8101){
        Book.check(saving!=null,"Export interrupted. Try again.");
        try(OutputStream out=a.getContentResolver().openOutputStream(uri,"wt")){
          out.write(saving.getBytes("UTF-8"));
        }
        remember(saving);saving=null;
        Toast.makeText(a,"Research file saved",Toast.LENGTH_SHORT).show();
      }else{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(InputStream in=a.getContentResolver().openInputStream(uri)){
          byte[] buf=new byte[4096];int n;
          while((n=in.read(buf))!=-1){
            Book.check(bytes.size()+n<=96000,"File too large");
            bytes.write(buf,0,n);
          }
        }
        accept(bytes.toString("UTF-8"));
      }
    }catch(Exception e){a.warn(e);}
  }
  private JSONObject request() throws JSONException {
    String raw=prefs.getString(SNAP,"");
    Book.check(!raw.isEmpty(),"Export your market snapshot first");
    return new JSONObject(raw);
  }
  void accept(String raw){
    try{
      Book.check(raw.length()<=24000,"Limit is 24,000 characters");
      JSONObject proposal=new JSONObject(raw);
      StrategyResearch.draft(request(),proposal,System.currentTimeMillis());
      prefs.edit().putString(DRAFT,proposal.toString()).apply();
      LocalFiles.journal(a,"proposal",proposal.toString());
      latest();
    }catch(Exception e){a.warn(e);}
  }
  private void latest(){
    latest.removeAllViews();
    String raw=prefs.getString(DRAFT,"");
    if(raw.isEmpty()){
      text(latest,"Export a snapshot, then upload the matching AI response. Imports are drafts only.",14,MUTED,false);
      return;
    }
    try{
      JSONObject proposal=new JSONObject(raw),plan=proposal.getJSONObject("plan");
      JSONObject draft=StrategyResearch.draft(request(),proposal,System.currentTimeMillis());
      JSONObject preview=Book.approve(draft,plan,null,System.currentTimeMillis());
      text(latest,"Latest import · draft",13,CYAN,true);
      text(latest,proposal.getString("name"),18,INK,true);
      text(latest,"NIFTY "+draft.getString("expiry")+" · "+draft.getJSONArray("legs").length()
          +" legs · "+clock(draft.getLong("chainFetchedAt"))+"\n"+ExpiryRisk.describe(preview),14,INK,false);
      latest.addView(new DraftPayoff(a,preview),new LinearLayout.LayoutParams(-1,a.dp(66)));
      action(latest,"Management & scenarios  ›",()->{
        try{
          StringBuilder report=new StringBuilder(plan.getString("rationale"));
          report.append("\n\nReview · advisory only\n").append(proposal.getString("reviewPolicy"));
          for(String key:"entryConditions scenarios adjustments exitRules assumptions missingData".split(" ")){
            JSONArray lines=plan.getJSONArray(key);
            report.append("\n\n").append(key);
            for(int i=0;i<lines.length();i++)report.append("\n• ").append(lines.getString(i));
          }
          report.append("\n\nLimits\n").append(plan.getJSONObject("riskLimits").toString(2))
              .append("\n\nOrdered paper rules\n").append(plan.getJSONArray("rules").toString(2));
          info("Management & scenarios",report.toString());
        }catch(Exception ex){a.warn(ex);}
      });
      action(latest,"Open in Builder  →",()->new AlertDialog.Builder(a).setTitle("Load draft?")
          .setMessage("Replace editor legs and limits with this exported snapshot? Review prices, units and terms. No orders will be sent.")
          .setNegativeButton("Cancel",null).setPositiveButton("Load draft",(d,i)->open(proposal)).show());
    }catch(Exception e){text(latest,"Draft expired or invalid. Export a fresh snapshot.",14,MUTED,false);}
  }
  void open(JSONObject proposal){
    try{
      JSONObject draft=StrategyResearch.draft(request(),proposal,System.currentTimeMillis());
      JSONArray legs=draft.getJSONArray("legs");
      ArrayList<double[]> next=new ArrayList<>();
      for(int i=0;i<legs.length();i++){
        JSONObject l=legs.getJSONObject(i);
        int units=Book.units(l);
        next.add(new double[]{l.getDouble("strike"),l.getDouble("premium"),Math.abs(units),
            l.getString("type").equals("CE")?0:1,units>0?1:-1});
      }
      a.legs=next;a.editing=-1;
      a.expiry.setText(draft.getString("expiry"));a.spot.setText(draft.getString("spot"));
      a.cap.setText(draft.getString("maxCumulativeLoss"));a.fee.setText(draft.getString("fee"));
      prefs.edit().putString("request-"+draft.getString("snapshotId"),draft.toString())
          .putString("unvalidatedAiDraft",proposal.getJSONObject("plan").toString()).apply();
      a.status.setText("NIFTY · AI draft · "+clock(draft.getLong("chainFetchedAt")));
      a.refresh();a.show(1);a.payoffTab.performClick();
    }catch(Exception e){a.warn(e);}
  }
}
