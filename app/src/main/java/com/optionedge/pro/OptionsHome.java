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
  private final TextView stamp;
  private OptionSnapshot data;
  private boolean changes;
  private String lastPositions = "";

  OptionsHome(MainActivity activity) {
    super(activity);
    a=activity;
    setOrientation(VERTICAL);
    stamp=text(this,"",12,GREEN,false);
    market=column(this);
    positions=column(this);
    title("Workspace");
    actions("Dhan settings",()->a.show(3),"Draft portfolios",()->a.show(5));
    actions("Manual signals",()->a.show(6),"Manager",()->a.show(7));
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
    t.setTextColor(color);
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
  private void action(LinearLayout p,String s,Runnable run){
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
    changes=false;
    drawMarket();
  }
  void drawMarket(){
    market.removeAllViews();
    String date=a.expiry.getText().toString();
    OptionSnapshot s=data!=null && data.expiry.equals(date)?data:null;
    LinearLayout quote=row(market);
    TextView spot=text(quote,"NIFTY 50\n"+(s==null?"—":num(s.spot,"%,.2f")),23,WHITE,true);
    spot.setGravity(Gravity.START);
    text(quote,"India VIX\nUnavailable",13,SUB,false).setGravity(Gravity.END);
    line(market);
    LinearLayout tools=row(market);
    action(tools,dateLabel(date),()->a.expiries());
    boolean connected=a.client.length()>0 && a.token.length()>0;
    action(tools,connected?"Refresh chain":"Connect Dhan",()->{
      if(!connected)a.show(3);
      else if(date.isEmpty())a.expiries();
      else a.fetch();
    });
    line(market);
    if(s==null){
      text(market,"Market overview",19,WHITE,true);
      text(market,"Connect Dhan, then select an expiry to load premiums and open interest. Manual inputs below are for strategy modelling.",14,SUB,false);
    }
    metrics(new String[]{"ATM Call","ATM Straddle","ATM Put"},
        s==null?"—":rs(s.atm.call),s==null?"—":rs(s.straddle),s==null?"—":rs(s.atm.put));
    if(s!=null && ManagementRisk.finite(s.straddle)){
      text(market,"Straddle breakevens at expiry",17,WHITE,true);
      text(market,"Before fees  •  Strike ± combined premium",12,SUB,false);
      LinearLayout range=row(market);
      text(range,num(s.atm.k-s.straddle,"%,.2f"),14,GREEN,true);
      text(range,"ATM "+k(s.atm.k),14,BLUE,true);
      text(range,num(s.atm.k+s.straddle,"%,.2f"),14,GREEN,true);
      market.addView(new View(a){
        protected void onDraw(Canvas c){
          float w=getWidth(),h=getHeight();
          Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
          Path area=new Path();
          area.moveTo(0,h);area.lineTo(w/2,3);area.lineTo(w,h);
          p.setShader(new LinearGradient(0,0,0,h,0x804af1af,0x064af1af,Shader.TileMode.CLAMP));
          c.drawPath(area,p);
          p.setShader(null);p.setColor(GREEN);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(d(2));
          c.drawPath(area,p);
        }
      },new LayoutParams(-1,d(42)));
    }
    metrics(new String[]{"ATM IV","IV rank","OI PCR","Max pain"},
        s==null?"—":num(s.iv,"%.1f%%"),"—",s==null?"—":num(s.pcr,"%.2f"),s==null?"—":k(s.pain));
    LinearLayout top=row(market);
    text(top,"Near ATM",19,WHITE,true).setGravity(Gravity.START);
    action(top,"Full chain  ›",()->a.show(4));
    if(s!=null){
      LinearLayout header=row(market);
      for(String str:new String[]{changes?"Δ Call OI":"Call OI","Call LTP","Strike","Put LTP",changes?"Δ Put OI":"Put OI"})
        text(header,str,11,SUB,false);
      int mid=s.rows.indexOf(s.atm);
      int from=Math.max(0,Math.min(mid-2,s.rows.size()-5));
      int end=Math.min(s.rows.size(),from+5);
      double scale=1;
      for(OptionSnapshot.Strike r:s.rows){
        for(double x:new double[]{changes?r.dc:r.co,changes?r.dp:r.po})
          if(ManagementRisk.finite(x))scale=Math.max(scale,Math.abs(x));
      }
      for(OptionSnapshot.Strike r:s.rows.subList(from,end)){
        LinearLayout row=row(market);
        if(r==s.atm)row.setBackgroundColor(0xff073c4b);
        oi(row,changes?r.dc:r.co,scale,true);
        text(row,num(r.call,"%.2f"),12,WHITE,false);
        text(row,k(r.k),13,r==s.atm?BLUE:WHITE,true);
        text(row,num(r.put,"%.2f"),12,WHITE,false);
        oi(row,changes?r.dp:r.po,scale,false);
        line(market);
      }
      text(market,changes?"OI change vs previous OI · lakh":"Open interest in lakh · prices in ₹",12,SUB,false);
    }
    LinearLayout actions=row(market);
    if(s!=null)action(actions,changes?"Total OI":"OI changes",()->{changes=!changes;drawMarket();});
    action(actions,"Build strategy  ›",()->a.show(1));
    if(s!=null){
      metrics(new String[]{"Highest put OI ≤ spot","Highest call OI ≥ spot"},k(s.support),k(s.resistance));
      text(market,"Volatility skew · ATM put IV − call IV  "+num(s.atm.piv-s.atm.civ,"%+.2f pp"),13,SUB,false);
    }
    text(market,"—  Data unavailable. IV history, breadth and technical signals require additional feeds.",12,SUB,false);
    tick();
  }
  private void oi(LinearLayout row,double value,double scale,boolean call){
    TextView cell=text(row,num(value/100000,changes?"%+.2f":"%.2f"),12,call?RED:GREEN,true);
    if(!ManagementRisk.finite(value))return;
    cell.setBackground(new android.graphics.drawable.ColorDrawable(){
      public void draw(Canvas canvas){
        Rect r=getBounds();
        Paint p=new Paint();
        p.setColor(call?0x40ff8593:0x404af1af);
        float width=(float)(r.width()*Math.abs(value)/scale);
        canvas.drawRect(call?r.right-width:r.left,r.top,call?r.right:r.left+width,r.bottom,p);
      }
    });
  }
  void tick(){
    boolean match=data!=null && data.expiry.equals(a.expiry.getText().toString());
    long age=match?System.currentTimeMillis()-data.fetched:0;
    boolean stale=age>15000 || age<0;
    stamp.setTextColor(stale?0xffffc168:SUB);
    stamp.setText(match?(stale?"Stale snapshot":"Snapshot")+"  •  "+format("HH:mm:ss 'IST'").format(new Date(data.fetched))
        :"No matching snapshot  •  Manual mode");
    if(a.ledger==null)return;
    try{
      StringBuilder b=new StringBuilder();
      for(JSONObject basket:a.ledger.list()){
        if(!"OPEN".equals(basket.optString("status")))continue;
        double net=basket.optDouble("net",Double.NaN);
        double limit=basket.getJSONObject("plan").getDouble("maxLoss");
        b.append(basket.optString("expiry")).append(basket.optBoolean("paused")?" · Paused":" · Paper")
          .append("   ").append(rs(net)).append("\nDistance to loss limit  ")
          .append(rs(Math.max(0,limit+net))).append("\n");
        JSONArray rules=basket.getJSONObject("plan").getJSONArray("rules");
        JSONObject next=rules.optJSONObject(basket.optInt("step"));
        if(next!=null)b.append("Next condition  ").append(next.optString("when")).append(" ").append(next.optString("level")).append("\n");
      }
      String info=b.length()==0?"No open paper baskets":b.toString();
      if(!info.equals(lastPositions)){
        lastPositions=info;
        positions.removeAllViews();
        text(positions,"Paper positions · last recorded",16,WHITE,true);
        text(positions,info,14,SUB,false);
        line(positions);
      }
    }catch(Exception e){lastPositions="";positions.removeAllViews();text(positions,"Positions unavailable",14,RED,false);}
  }
}
