package com.optionedge.pro;

import android.app.Dialog;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/** Full-screen review of a plan that has passed ledger validation. */
final class BuilderPlanScreen {
  final Dialog dialog;
  private final MainActivity activity;
  private final SignalPanel ui;
  private final JSONObject request, response, preview;
  private final Runnable deploy;
  private LinearLayout body;
  private String validationError;

  BuilderPlanScreen(MainActivity activity, JSONObject request, JSONObject response,
      JSONObject preview, Runnable deploy) {
    this.activity=activity;
    this.request=request;
    this.response=response;
    this.preview=preview;
    this.deploy=deploy;
    ui=new SignalPanel(activity);
    dialog=new Dialog(activity,android.R.style.Theme_Material_NoActionBar);
  }

  void show() {
    show(null);
  }

  void show(String validationError) {
    this.validationError=validationError;
    render(false);
    dialog.show();
  }

  private void render(boolean confirmed) {
    LinearLayout page=new LinearLayout(activity);
    page.setOrientation(LinearLayout.VERTICAL);
    page.setBackgroundColor(SignalPanel.DARK);
    int inset=activity.dp(14);
    page.setPadding(inset,inset,inset,inset);
    LinearLayout title=new LinearLayout(activity);
    title.setGravity(Gravity.CENTER_VERTICAL);
    page.addView(title);
    TextView back=ui.label(title,"‹",26,SignalPanel.BLUE);
    back.setMinWidth(activity.dp(44));
    back.setMinHeight(activity.dp(44));
    back.setContentDescription("Back");
    back.setOnClickListener(v->{if(confirmed)render(false);else dialog.dismiss();});
    ui.label(title,confirmed?"Deploy Paper":"Review AI Plan",24,SignalPanel.INK);
    ui.label(page,preview.optString("strategyName","NIFTY strategy")+"  ·  "+preview.optString("expiry"),
        14,SignalPanel.SUB);

    LinearLayout tabs=new LinearLayout(activity);
    if(!confirmed)page.addView(tabs);
    ScrollView scroll=new ScrollView(activity);
    page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    body=new LinearLayout(activity);
    body.setOrientation(LinearLayout.VERTICAL);
    scroll.addView(body);
    if(confirmed) {
      showPreflight();
      TextView reason=ui.label(page,"",13,0xffffcc71);
      TextView button=ui.button(page,"Deploy paper",this::finish);
      Runnable refresh=new Runnable(){
        @Override public void run(){
          if(!dialog.isShowing())return;
          MarketSessionManager.State state=MarketExecution.SESSION.status(ExecutionGuard.NSE);
          boolean stopped=MarketExecution.stopped(activity);
          boolean open=MarketSessionManager.open(state)&&!stopped;
          button.setEnabled(open);
          button.setAlpha(open?1f:.45f);
          reason.setText(stopped?"Emergency stop is active":open?"Fresh quotes will be checked"
              :ExecutionGuard.CLOSED_MESSAGE);
          button.postDelayed(this,1000);
        }
      };
      boolean open=MarketSessionManager.open(MarketExecution.SESSION.status(ExecutionGuard.NSE))
          &&!MarketExecution.stopped(activity);
      button.setEnabled(open);
      button.setAlpha(open?1f:.45f);
      reason.setText(open?"Fresh quotes will be checked":ExecutionGuard.CLOSED_MESSAGE);
      button.post(refresh);
    } else {
      String[] names={"Assessment","Rules","Adjustments"};
      TextView[] options=new TextView[names.length];
      for(int i=0;i<names.length;i++){
        final int index=i;
        options[i]=ui.label(tabs,names[i],13,SignalPanel.INK);
        options[i].setLayoutParams(new LinearLayout.LayoutParams(0,activity.dp(44),1));
        options[i].setGravity(Gravity.CENTER);
        options[i].setOnClickListener(v->select(index,options));
      }
      select(0,options);
      if(validationError!=null)ui.label(page,validationError,13,0xffff9d9d);
      TextView approve=ui.button(page,request.optInt("version")==0?"Approve plan":"Approve revised plan",()->{
        if(request.optInt("version")==0)render(true);else finish();
      });
      approve.setEnabled(validationError==null);
      if(validationError!=null)approve.setAlpha(.45f);
    }
    dialog.setContentView(page);
  }

  private void select(int section,TextView[] tabs) {
    for(int i=0;i<tabs.length;i++){
      tabs[i].setSelected(i==section);
      tabs[i].setBackgroundColor(i==section?SignalPanel.BLUE:0xff162a42);
      tabs[i].setTextColor(i==section?SignalPanel.DARK:SignalPanel.INK);
    }
    body.removeAllViews();
    ((ScrollView)body.getParent()).scrollTo(0,0);
    if(section==0){
      LinearLayout card=ui.card(body);
      int version=request.optInt("version");
      ui.label(card,version==0?"Awaiting approval":"Active v"+version+" → Proposed v"+preview.optInt("version"),
          15,0xffffcc71);
      ui.label(card,response.optString("objective","Assessment"),19,SignalPanel.INK);
      ui.label(card,response.optString("rationale"),14,SignalPanel.SUB);
      list("Entry conditions","entryConditions");
      list("Scenarios","scenarios");
      list("Assumptions","assumptions");
      list("Missing data","missingData");
    }else if(section==1){
      risk();
      list("Exit rules","exitRules");
    }else{
      list("Proposed adjustments","adjustments");
      JSONObject next=preview.optJSONObject("plan");
      JSONArray rules=next==null?null:next.optJSONArray("rules");
      if(rules==null||rules.length()==0)
        ui.label(ui.card(body),"No executable adjustments",16,SignalPanel.SUB);
      else for(int i=0;i<rules.length();i++){
        JSONObject rule=rules.optJSONObject(i);
        if(rule==null)continue;
        LinearLayout card=ui.card(body);
        ui.label(card,"Adjustment "+(i+1),18,SignalPanel.INK);
        ui.label(card,rule.optString("when")+"  "+rule.optString("level"),14,SignalPanel.BLUE);
        ui.label(card,"Debit cap ₹"+SignalPanel.fmt(rule,"maxDebit"),14,SignalPanel.SUB);
        legs(card,rule.optJSONArray("legs"));
      }
    }
  }

  private void list(String title,String key) {
    JSONArray items=response.optJSONArray(key);
    if(items==null||items.length()==0)return;
    LinearLayout card=ui.card(body);
    ui.label(card,title,18,SignalPanel.INK);
    for(int i=0;i<items.length();i++)ui.label(card,items.optString(i),14,SignalPanel.SUB);
  }

  private void risk() {
    JSONObject next=preview.optJSONObject("plan"), old=request.optJSONObject("plan");
    LinearLayout card=ui.card(body);
    ui.label(card,"Targets and limits",19,SignalPanel.INK);
    ui.row(card,"Risk",old==null?"":"Active","Proposed",SignalPanel.BLUE);
    ui.row(card,"Profit target",old==null?"":SignalPanel.fmt(old,"targetProfit"),
        SignalPanel.fmt(next,"targetProfit"),SignalPanel.MINT);
    ui.row(card,"Loss limit",old==null?"":SignalPanel.fmt(old,"maxLoss"),
        SignalPanel.fmt(next,"maxLoss"),0xffff9d9d);
    for(String key:new String[]{"activation","drawdown","locks"})
      if((next!=null&&next.has(key))||(old!=null&&old.has(key)))
        ui.label(card,key+"  "+(old==null?"":old.optString(key,"—")+" → ")
            +(next==null?"—":next.optString(key,"—")),13,SignalPanel.SUB);
  }

  private void legs(LinearLayout card,JSONArray rows) {
    if(rows==null)return;
    for(int i=0;i<rows.length();i++){
      JSONObject leg=rows.optJSONObject(i);
      if(leg==null)continue;
      String side=leg.optString("side");
      ui.row(card,side,leg.optString("strike")+" "+leg.optString("type"),
          leg.optString("quantity")+" units","BUY".equals(side)?SignalPanel.MINT:0xffff9d9d);
    }
  }

  private void showPreflight() {
    ui.label(ui.card(body),"✓  Plan approved for paper",18,SignalPanel.MINT);
    LinearLayout card=ui.card(body);
    ui.label(card,"Final legs",19,SignalPanel.INK);
    legs(card,preview.optJSONArray("legs"));
    risk();
    LinearLayout checks=ui.card(body);
    ui.label(checks,"Preflight checks",19,SignalPanel.INK);
    ui.label(checks,"✓ Matching strategy and plan",14,SignalPanel.MINT);
    ui.label(checks,"✓ Expiry, quantities and risk limits validated",14,SignalPanel.MINT);
    ui.label(checks,"Simulated fills · ₹"+SignalPanel.fmt(preview,"fee")+" per leg per fill",13,SignalPanel.SUB);
  }

  private void finish() {
    dialog.dismiss();
    deploy.run();
  }
}
