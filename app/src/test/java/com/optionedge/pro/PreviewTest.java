package com.optionedge.pro;
import android.graphics.*;
import org.json.*;
import android.view.*;
import java.io.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35, qualifiers="w412dp-h892dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PreviewTest {
 @Test public void render() throws Exception {
   File dir=new File("build/reports/analysis");
   Assert.assertTrue(dir.isDirectory() || dir.mkdirs());
   MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
   a.getPreferences(0).edit().putString("ai-capital","200000").putString("ai-loss","5000").apply();
   a=Robolectric.buildActivity(MainActivity.class).setup().get();
   String[] names={"Market","AiStrategy","InBuilder"};
   int[] ids={4,4,4};
   JSONObject proposal = new JSONObject();
   int w=a.dp(412), h=a.dp(892);
   Bitmap sheet=Bitmap.createBitmap(w*3+64,h,Bitmap.Config.ARGB_8888);
   Canvas board=new Canvas(sheet);
   board.drawColor(0xff435169);
   for(int j=0;j<3;j++){
     a.nav[ids[j]].performClick();
     if(j==0){
       JSONObject chain=new JSONObject();
       for(int i=-2;i<=2;i++){
         JSONObject row=new JSONObject();
         for(int side:new int[]{1,-1}){
           int oi=100000*(40-Math.abs(i-side)*8);
           row.put(side==1?"ce":"pe",new JSONObject().put("last_price",120-i*25*side+i*i*2)
             .put("top_bid_price",119-i*25*side+i*i*2).put("top_ask_price",121-i*25*side+i*i*2).put("oi",oi).put("previous_oi",oi-i*side*25000).put("implied_volatility",16.4-side));
         }
         chain.put(""+(24750+i*50),row);
       }
       java.text.SimpleDateFormat f=new java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.US);
       f.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Kolkata"));
       String date=f.format(new java.util.Date(System.currentTimeMillis()+7L*86400000));
       a.expiry.setText(date);
       long now=System.currentTimeMillis();
       a.chain=chain; a.chainExpiry=date; a.chainFetched=now;
       OptionSnapshot snap=new OptionSnapshot(chain,24750,date,now);
       JSONObject packet=MarketResearch.market(snap,chain);
       a.analysis.update(snap,packet);
       a.home.update(snap);
       a.home.indexes(new JSONObject().put("requestedAt",now).put("IndiaVIX",13.82).put("previousClose",24567.55));
       JSONObject request=StrategyResearch.request(packet,null,200000,5000,20,"Weekly","AI decides",now);
       a.getPreferences(0).edit().putString("research-request",request.toString()).apply();
       JSONObject plan=new JSONObject(new String(java.nio.file.Files.readAllBytes(
           java.nio.file.Paths.get("../protocol/valid.json")),"UTF-8"));
       plan.put("requestId",request.getString("requestId")).put("strategyId",request.getString("id"))
         .put("snapshotId",request.getString("snapshotId")).put("createdAt",now).put("expiresAt",now+86400000L);
       plan.getJSONObject("riskLimits").put("maxLoss",5000).put("targetProfit",1500);
       JSONArray legs=new JSONArray();
       for(int x:new int[]{-2,-1,1,2})legs.put(new JSONObject().put("strike",24750+x*50)
         .put("quantity",10).put("side",Math.abs(x)==2?"BUY":"SELL").put("type",x>0?"CE":"PE"));
       proposal.put("name","NIFTY Iron Condor").put("reviewPolicy","Review hourly").put("expiry",date)
         .put("legs",legs).put("plan",plan);
       Assert.assertNotNull(find(a.shell,"Near ATM"));
     }
     if(j==1){
       find(a.shell,"AI Strategy").performClick();
       Assert.assertNotNull(find(a.shell,"Trading preferences"));
       a.analysis.accept(proposal.toString());
       Assert.assertNotNull(find(a.shell,"NIFTY Iron Condor"));
     }
     if(j==2){
       find(a.shell,"Open in Builder  →").performClick();
       android.app.AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
       dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick();
       org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
       Assert.assertEquals(1,a.active);
       Assert.assertEquals(4,a.legs.size());
       Assert.assertEquals(78,a.legs.get(0)[1],0);
       Assert.assertTrue(a.ledger.list().isEmpty());
     }
     ((android.widget.TextView)a.shell.getChildAt(0)).setText("OptionEdge PRO  •  DEMO DATA");
     View v=a.shell;
     v.forceLayout();
     v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
     v.layout(0,0,w,h);
     Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
     v.draw(new Canvas(b));
     board.drawBitmap(b,j*(w+32),0,null);
     save(b,names[j]);
   }
   save(sheet,"AnalysisOverview");
   renderHome(a,w,h,"BuilderPayoff");
   a.buildTab.performClick();
   renderHome(a,w,h,"BuilderLegs");
   a.strategyChoice.performClick();
   android.app.Dialog picker=org.robolectric.shadows.ShadowDialog.getLatestDialog();
   renderView(picker.getWindow().getDecorView(),w,h,"BuilderPicker");
   picker.dismiss();
   a.aiPlanTab.performClick();
   renderHome(a,w,h,"BuilderAiReview");
   a.deployApprovedPaper();
   android.app.Dialog review=org.robolectric.shadows.ShadowDialog.getLatestDialog();
   View reviewScreen=review.getWindow().getDecorView();
   Assert.assertNotNull(find(reviewScreen,"Review AI Plan"));
   find(reviewScreen,"Rules").performClick();
   Assert.assertNotNull(find(reviewScreen,"Targets and limits"));
   find(reviewScreen,"Adjustments").performClick();
   find(reviewScreen,"Assessment").performClick();
   renderView(reviewScreen,w,h,"BuilderReviewPlan");
   find(reviewScreen,"Approve plan").performClick();
   Assert.assertNotNull(find(reviewScreen,"Preflight checks"));
   renderView(reviewScreen,w,h,"BuilderDeploy");
   review.dismiss();
   Assert.assertTrue(a.ledger.list().isEmpty());

   a.nav[0].performClick();
   ((android.widget.TextView)find(a.home,"» OptionEdge PRO")).setText("» OptionEdge PRO · Demo");
   Assert.assertNotNull(find(a.home,"No open baskets"));
   JSONObject request=new JSONObject(a.getPreferences(0).getString("research-request",""));
   JSONObject draft=StrategyResearch.draft(request,proposal,System.currentTimeMillis());
   a.getSharedPreferences("reviews",0).edit().putString("basket","1").apply();
   try{a.ledger.approve(draft,proposal.getJSONObject("plan"),false);Assert.fail();}
   catch(IllegalArgumentException expected){Assert.assertEquals("Basket risk limit exceeded",expected.getMessage());}
   a.getSharedPreferences("reviews",0).edit().remove("basket").apply();
   for(int i=0;i<2;i++){
     JSONObject r=new JSONObject(draft.toString()).put("id","basket-"+i)
         .put("strategyName",i==0?"Iron Condor":"Bull Call Spread");
     JSONObject plan=new JSONObject(proposal.getJSONObject("plan").toString()).put("strategyId",r.getString("id"));
     plan.getJSONObject("riskLimits").put("targetProfit",3000);
     if(i==1){
       JSONArray pair=r.getJSONArray("legs");
       pair.remove(0);pair.remove(0);
       pair.getJSONObject(0).put("side","BUY");
       pair.getJSONObject(1).put("side","SELL");
     }
     JSONObject state=Book.approve(r,plan,null,System.currentTimeMillis());
     long mark=System.currentTimeMillis();
     state.put("net",i==0?1600:850).put("peak",i==0?1600:850).put("last",mark);
     if(i==0)state.getJSONObject("plan").getJSONArray("rules").put(new JSONObject()
        .put("when","spotBelow").put("level",24700));
     state.put("spot",25000);
     store(a,state);
   }
   a.home.drawMarket();
   Assert.assertNotNull(find(a.home,"₹+2,450.00"));
   renderHome(a,w,h,"NormalHome");
   a.show(6);renderHome(a,w,h,"Signals");a.show(0);
   JSONObject bar=new JSONObject().put("lastBarEnd",1797414300000L).put("close",25666.7).put("EMA20",25712.55).put("ATR14",39.04).put("RSI14",37.33).put("sessionHigh",25880.4).put("sessionLow",25637).put("openingHigh",25880.4).put("openingLow",25790.75).put("previousHigh",26050.2).put("previousLow",25815.25);
   android.app.Dialog bars=SignalPanel.bars(a,new JSONObject().put("IndiaVIX",14.58).put("15m",bar).put("5m",new JSONObject(bar.toString()).put("RSI14",45.14).put("EMA20",25674.51).put("ATR14",19.17)),()->{});
   View candles=bars.getWindow().getDecorView(); candles.measure(View.MeasureSpec.makeMeasureSpec(w,1073741824),View.MeasureSpec.makeMeasureSpec(h,1073741824));candles.layout(0,0,w,h);
   Bitmap shot=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);candles.draw(new Canvas(shot));save(shot,"Technicals");bars.dismiss();
   a.nav[7].performClick();
   Assert.assertNull(find(a.screens[7],"Review required"));
   renderHome(a,w,h,"PositionOverview");
   JSONObject signal=new JSONObject().put("symbol","NSE:NIFTY").put("action","buy")
       .put("position","long").put("price",25000).put("interval","5")
       .put("time",System.currentTimeMillis()-180000);
   TvInbox.prefs(a).edit().putString("last",signal.toString()).apply();
   a.render();
   Assert.assertNotNull(find(a.screens[7],"TradingView strategy"));
   Assert.assertNotNull(find(a.screens[7],"Latest webhook signal"));
   Assert.assertNull(find(a.screens[7],"Start monitoring"));
   Assert.assertNull(find(a.screens[7],"Import AI plan"));
   Assert.assertFalse(TvInbox.fresh(TvInbox.latest(a)));
   TvInbox.prefs(a).edit().remove("last").apply();
   a.render();

   a.nav[0].performClick();
   JSONObject due=a.ledger.read("basket-0");
   store(a,due.put("spot",24750).put("last",System.currentTimeMillis()));
   a.home.tick();
   Assert.assertNotNull(find(a.home,"AI review due"));
   renderHome(a,w,h,"ReviewHome");
   Assert.assertEquals("Position",a.nav[7].getText().toString());
   a.nav[7].performClick();
   Assert.assertEquals(7,a.active);
   Assert.assertNotNull(find(a.positions.header,"Position"));
   renderHome(a,w,h,"Position");
   find(a.screens[7],"Review basket  →").performClick();
   Assert.assertNotNull(find(a.screens[7],"Rolls completed"));
   renderHome(a,w,h,"PositionManagement");
   find(a.positions.header,"‹  All baskets").performClick();
   find(a.screens[7],"Iron Condor").performClick();
   find(a.screens[7],"Legs").performClick();
   Assert.assertNotNull(find(a.screens[7],"Current legs · simulated entry premiums"));
   find(a.screens[7],"Risk").performClick();
   Assert.assertNotNull(find(a.screens[7],"Next trigger"));
   renderHome(a,a.dp(360),a.dp(740),"PositionCompact");

   renderHome(a,w,h,"PositionRisk");
   find(a.screens[7],"Scenarios").performClick();
   Assert.assertNotNull(find(a.screens[7],"Hold to expiry"));
   renderHome(a,w,h,"PositionScenarios");
   find(a.screens[7],"History").performClick();
   Assert.assertNotNull(find(a.screens[7],"All plan versions & fills  ›"));
   find(a.screens[7],"Pause").performClick();
   Assert.assertTrue(a.ledger.read("basket-0").getBoolean("paused"));
   find(a.screens[7],"Resume").performClick();
   Assert.assertFalse(a.ledger.read("basket-0").getBoolean("paused"));
   a.onBackPressed();
   find(a.screens[7],"Closed  0").performClick();
   Assert.assertNotNull(find(a.screens[7],"No closed baskets"));
   find(a.screens[7],"Open  2").performClick();
   find(a.screens[7],"Bull Call Spread").performClick();
   Assert.assertNotNull(find(a.screens[7],"Bull Call Spread  ▾"));
   find(a.positions.header,"‹  All baskets").performClick();
   JSONObject closed=a.ledger.read("basket-1");
   store(a,closed.put("status","MANUAL"));
   a.render();
   find(a.screens[7],"Closed  1").performClick();
   find(a.screens[7],"Bull Call Spread").performClick();
   Assert.assertNull(find(a.screens[7],"Close paper basket"));
   Assert.assertNull(find(a.screens[7],"Pause"));
   store(a,closed.put("status","OPEN"));
   a.onBackPressed();
   find(a.screens[7],"Open  2").performClick();
   a.nav[0].performClick();
   a.nav[7].performClick();
   Assert.assertEquals(7,a.active);
   a.nav[0].performClick();
   Performance perf=new Performance(a);
   perf.show();
   Assert.assertNotNull(find(perf.page,"Recorded net P&L    ₹+2,450.00"));
   View calendar=perf.dialog.getWindow().getDecorView();
   calendar.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
   calendar.layout(0,0,w,h);
   Bitmap preview=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
   calendar.draw(new Canvas(preview));
   save(preview,"Calendar");
   perf.move(-1);perf.move(1);
   perf.tab=1;perf.annual=true;perf.draw();Assert.assertNotNull(find(perf.page,"1 winning   ·   0 losing   ·   0 flat"));
   perf.tab=2;perf.draw();Assert.assertTrue(perf.shown.size()==2);
   Assert.assertTrue(BrokerPanel.accepted(1,new JSONObject().put("status","success").put("data",new JSONObject())));
   Assert.assertFalse(BrokerPanel.accepted(4,new JSONObject().put("status","error")));
   Assert.assertEquals(2000000000000L,Monitor.expiryHint("x.eyJleHAiOjIwMDAwMDAwMDB9.x"));
   perf.dialog.dismiss();
   a.getSharedPreferences("local_session",0).edit().putString("data","do-not-export").apply();
   String archive=new String(LocalFiles.pack(a,a.ledger.list()),"UTF-8");
   Assert.assertFalse(archive.contains("do-not-export"));
   Assert.assertEquals(2,new JSONObject(archive).getJSONArray("baskets").length());
   Assert.assertEquals(0,LocalFiles.bucket(37800000L));
   Assert.assertEquals(-1,LocalFiles.bucket(37799999L));
   JSONArray rows=new JSONArray(a.ledger.list());
   Assert.assertTrue(PaperArchive.csv(a.ledger.list()).contains("Iron Condor"));
   try{a.ledger.restore(rows);Assert.fail();}catch(IllegalArgumentException expected){}
   a.ledger.getWritableDatabase().delete("baskets",null,null);
   try{a.ledger.restore(new JSONArray().put(rows.get(0)).put(rows.get(0)));Assert.fail();}catch(IllegalArgumentException expected){}
   Assert.assertTrue(a.ledger.list().isEmpty());
   a.ledger.restore(rows);
   Assert.assertTrue(a.ledger.read("basket-0").getBoolean("paused"));
   Assert.assertEquals(2,a.ledger.list().size());
   Assert.assertFalse(LocalSession.enabled(a));
   Assert.assertNull(find(a.home,"✧  AI strategy"));
   Assert.assertNull(find(a.home,"Open Builder"));
   a.nav[1].performClick();
   Assert.assertEquals(1,a.active);
   Monitor service=Robolectric.buildService(Monitor.class).create().get();
   LocalSession.prefs(a).edit().putBoolean("monitor",true).commit();
   Monitor.requested="";
   Monitor.running=true;
   service.poll((path,body)->{throw new IOException("offline");},0);
   Assert.assertTrue(Monitor.retrying);
   Assert.assertTrue(LocalSession.enabled(a));
   service.poll((path,body)->{
     if(path.endsWith("expirylist"))return new JSONObject().put("dates",new JSONArray().put("2099-02-02").put("2099-01-01"));
     return new JSONObject().put("oc",new JSONObject()).put("last_price",24750);
   },0);
   Assert.assertFalse(Monitor.retrying);
   Assert.assertEquals("2099-01-01",Monitor.latest.expiry);
   Assert.assertFalse(Monitor.verified(System.currentTimeMillis(),"2099-01-01"));
   service.poll((path,body)->{throw new Feed.AccessDenied();},0);
   Assert.assertFalse(LocalSession.enabled(a));
   Assert.assertFalse(Monitor.running);
   Assert.assertNull(Monitor.latest);
 }
 void store(MainActivity a,JSONObject state)throws Exception{
   a.ledger.getWritableDatabase().execSQL("INSERT OR REPLACE INTO baskets(id,state) VALUES (?,?)",
      new Object[]{state.getString("id"),state.toString()});
 }
 void renderHome(MainActivity a,int w,int h,String name)throws Exception{
   renderView(a.shell,w,h,name);
 }
 void renderView(View v,int w,int h,String name)throws Exception{
   v.forceLayout();
   v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
   v.layout(0,0,w,h);
   Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
   v.draw(new Canvas(b));
   save(b,name);
 }
 android.view.View find(android.view.View v,String s){
   if(v instanceof android.widget.TextView && ((android.widget.TextView)v).getText().toString().equals(s))return v;
   if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View r=find(g.getChildAt(i),s);if(r!=null)return r;}}
   return null;
 }
 void save(Bitmap b,String name)throws Exception{
   try(FileOutputStream f=new FileOutputStream("build/reports/analysis/"+name+".png")){
    Assert.assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,f));
   }
 }
}
