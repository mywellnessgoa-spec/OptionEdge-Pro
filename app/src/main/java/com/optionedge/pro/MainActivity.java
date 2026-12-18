package com.optionedge.pro;

import android.app.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.net.*;
import java.util.*;
import org.json.*;

public class MainActivity extends Activity {
  final Map<Integer,String> brokerChecks=new HashMap<>();
  TextView appStatus;
  Performance pendingReport;
  AiReviewRepository aiReviews;
  AiReviewViewModel aiReviewModel;
  BuilderPlanScreen openPlanScreen;
  private volatile Orders.Dhan sandboxBroker;
  private volatile JSONArray sandboxOwned;
  java.io.File copyFile;
  LinearLayout root, shell, tabs, pages;
  LinearLayout[] screens = new LinearLayout[8];
  Button[] nav = new Button[8];
  TextView status;
  OptionsHome home;
  AnalysisPanel analysis;
  TextView payoffTab,buildTab,aiPlanTab,strategyChoice;
  LinearLayout builderChain, legEditor;
  TextView builderNext,builderExpiry,aiSnapshot,marketStatus;
  LinearLayout aiLegs;
  TextView[] timePnl;
  int builderStage;
  SeekBar expirySlider;
  TextView dteLabel;
  int active = 0;

  int dp(int n) {
    return (int) (n * getResources().getDisplayMetrics().density + .5f);
  }

  void updateHeader(){
    long now=System.currentTimeMillis();
    String data=Monitor.retrying?"Retrying":Monitor.verified(now,chainExpiry)?"Live quotes":chainFetched>0&&now>=chainFetched&&now-chainFetched<=15000?"Snapshot":Monitor.running?"Waiting":"Offline";
    appStatus.setText("Paper  ·  Dhan "+data+"  ·  Local "+(!Monitor.running?"off":Monitor.skipped?"skipped":Monitor.heartbeat==0?"starting":now-Monitor.heartbeat>30000?"delayed":"on"));
  }

  @Override public void onBackPressed(){
    if(active==7 && positions!=null && positions.back())return;
    if(active==1 && builderStage>0){
      if(builderStage==2)payoffTab.performClick();else buildTab.performClick();
      return;
    }
    super.onBackPressed();
  }

  private void styleBuilderTab(TextView tab, boolean selected) {
    android.graphics.drawable.GradientDrawable surface = new android.graphics.drawable.GradientDrawable();
    surface.setColor(selected ? accent : panel);
    surface.setCornerRadius(dp(10));
    tab.setBackground(surface);
    tab.setSelected(selected);
  }

  private void openLegEditor() {
    legEditor.setVisibility(View.VISIBLE);
    legEditor.post(() -> {
      android.graphics.Rect rect = new android.graphics.Rect(0, 0, legEditor.getWidth(), dp(130));
      legEditor.requestRectangleOnScreen(rect, false);
    });
  }

  void show(int i) {
    active = i;
    if(appStatus!=null)updateHeader();
    shell.getChildAt(0).setVisibility(i==0 || i==1 || i==7 ? View.GONE : View.VISIBLE);
    status.setVisibility(i==0 || i==1 || i==4 || i==6 || i==7 ? View.GONE : View.VISIBLE);
    for (int j = 0; j < 8; j++) {
      ((View) screens[j].getParent()).setVisibility(j == i ? View.VISIBLE : View.GONE);
      nav[j].setTextColor(j == i ? accent : ink);
    }
    if(builderNext!=null)builderNext.setVisibility(i==1 && builderStage<2?View.VISIBLE:View.GONE);
    if(i==1)renderMarketStatus();
    if (i == 0 && home != null) home.drawMarket();
    if (i == 2 && graph != null) refresh();
    if(positions!=null){positions.header.setVisibility(i==7?View.VISIBLE:View.GONE);if(i==7)render();}
    if (i == 4 && analysis != null) analysis.render();
    if(i==6 && signals!=null)signals.tick();
    if (i == 5 && draftTable != null) drawDrafts();
  }

  private void renderMarketStatus(){
    if(marketStatus==null)return;
    MarketSessionManager.State state=MarketExecution.SESSION.status(ExecutionGuard.NSE);
    String next=MarketExecution.SESSION.nextSession(ExecutionGuard.NSE);
    marketStatus.setText("NSE derivatives · "+state.name().replace('_',' ')
        +(MarketSessionManager.open(state)?"":"\n"+ExecutionGuard.CLOSED_MESSAGE)
        +(next.isEmpty()?"":"\nNext scheduled session · "+next));
    marketStatus.setTextColor(MarketSessionManager.open(state)?SignalPanel.MINT:0xffffcc71);
  }

  void heading(String a, String b) {
    TextView t = new TextView(this);
    t.setText(a);
    t.setTextColor(ink);
    t.setTextSize(23);
    t.setTypeface(null, android.graphics.Typeface.BOLD);
    root.addView(t);
    label(b);
  }

  JSONObject chain;
  String chainExpiry = "";
  int editing = -1;
  final int bg = 0xff030e20, panel = 0xff182538, ink = 0xffe2e8f0, accent = 0xff32dfff;
  EditText client, token, expiry, strike, premium, qty, spot;
  Spinner type, side;
  TextView output;
  LinearLayout legTable, draftTable;
  double chartIv = .15, chartDays = 2, chartWidth = .05, selectedSpot = Double.NaN;
  ArrayList<double[]> legs = new ArrayList<>();
  Graph graph;

  EditText field(String hint, String value) {
    label(hint);
    EditText e = new EditText(this);
    e.setTextColor(ink);
    e.setHintTextColor(0xff94a3b8);
    e.setTextSize(15);
    e.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff64748b));
    e.setSingleLine(true);
    e.setHint(hint);
    e.setText(value);
    root.addView(e);
    return e;
  }

  void label(String s) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextColor(ink);
    t.setTextSize(14);
    t.setPadding(0, dp(5), 0, dp(2));
    root.addView(t);
  }

  void button(String s, Runnable r) {
    Button b = new Button(this);
    b.setText(s);
    b.setAllCaps(false);
    b.setTextColor(ink);
    android.graphics.drawable.GradientDrawable card =
        new android.graphics.drawable.GradientDrawable();
    card.setColor(panel);
    card.setCornerRadius(dp(12));
    b.setBackground(card);
    LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(48));
    bp.setMargins(0, dp(4), 0, dp(4));
    root.addView(b, bp);
    b.setOnClickListener(v -> r.run());
  }

  Spinner spinner(String... a) {
    Spinner s = new Spinner(this);
    s.setBackgroundTintList(android.content.res.ColorStateList.valueOf(ink));
    s.setAdapter(
        new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, a) {
          public View getView(int p, View v, android.view.ViewGroup g) {
            TextView t = (TextView) super.getView(p, v, g);
            t.setTextColor(ink);
            t.setPadding(dp(8), dp(8), dp(8), dp(8));
            return t;
          }

          public View getDropDownView(int p, View v, android.view.ViewGroup g) {
            TextView t = (TextView) super.getDropDownView(p, v, g);
            t.setTextColor(ink);
            t.setBackgroundColor(panel);
            t.setPadding(dp(12), dp(12), dp(12), dp(12));
            return t;
          }
        });
    root.addView(s);
    return s;
  }

  double n(EditText e) {
    return Double.parseDouble(e.getText().toString());
  }

  public void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    getWindow().setStatusBarColor(bg);
    getWindow().setNavigationBarColor(bg);
    shell = new LinearLayout(this);
    shell.setOrientation(LinearLayout.VERTICAL);
    shell.setBackgroundColor(bg);
    shell.setOnApplyWindowInsetsListener(
        (v, i) -> {
          v.setPadding(0, i.getSystemWindowInsetTop(), 0, i.getSystemWindowInsetBottom());
          return i;
        });
    setContentView(shell);
    TextView brand = new TextView(this);
    brand.setText("OptionEdge  PRO  •  V9");
    brand.setTextColor(accent);
    brand.setTextSize(21);
    brand.setTypeface(null, android.graphics.Typeface.BOLD);
    brand.setPadding(dp(16), dp(12), dp(16), dp(8));
    shell.addView(brand);
    appStatus=brand;brand.setTextSize(14);brand.setOnClickListener(v->BrokerPanel.show(this));
    status = new TextView(this);
    status.setText("NIFTY  /  Awaiting market data");
    status.setTextColor(ink);
    status.setPadding(dp(16), 0, dp(16), dp(8));
    shell.addView(status);
    pages = new LinearLayout(this);
    pages.setOrientation(LinearLayout.VERTICAL);
    shell.addView(pages, new LinearLayout.LayoutParams(-1, 0, 1));
    for (int i = 0; i < 8; i++) {
      ScrollView sc = new ScrollView(this);
      screens[i] = new LinearLayout(this);
      screens[i].setOrientation(LinearLayout.VERTICAL);
      screens[i].setPadding(dp(16), dp(8), dp(16), dp(16));
      sc.addView(screens[i]);
      pages.addView(sc, new LinearLayout.LayoutParams(-1, -1));
      final int index = i;
    }
    tabs = new LinearLayout(this);
    tabs.setBackgroundColor(panel);
    shell.addView(tabs, new LinearLayout.LayoutParams(-1, dp(56)));
    String[] names = {"Home", "Builder", "Risk", "Login", "Chain", "Drafts", "Signals", "Trades"};
    for (int i = 0; i < 8; i++) {
      final int index = i;
      nav[i] = new Button(this);
      nav[i].setText(names[i]);
      nav[i].setTextSize(12);
      nav[i].setSingleLine(true);
      nav[i].setMinWidth(0);
      nav[i].setPadding(0, 0, 0, 0);
      nav[i].setAllCaps(false);
      nav[i].setBackgroundColor(panel);

      nav[i].setOnClickListener(v -> { if(index==7 && positions!=null)positions.back();show(index); });
    }
    tabs.addView(nav[0], new LinearLayout.LayoutParams(0, dp(56), 1));
    tabs.addView(nav[4], new LinearLayout.LayoutParams(0, dp(56), 1));
    tabs.addView(nav[1], new LinearLayout.LayoutParams(0, dp(56), 1));
    tabs.addView(nav[7], new LinearLayout.LayoutParams(0, dp(56), 1));
    nav[4].setText("Analysis");
    nav[7].setText("Position");
    root = screens[3];
    heading("Connection", "Dhan market data · local paper monitoring");
    client = field("Dhan client ID", "");
    token = field("Dhan access token", "");
    token.setInputType(129);
    token.setSaveEnabled(false);
    client.setSaveEnabled(false);
    label("Save this session encrypted on this device. Monitoring resumes on app launch until you stop it or Dhan rejects access. Android can interrupt background work.");
    button("Connect & start local monitoring",this::connect);
    button("Broker accounts · read only",()->BrokerPanel.show(this));
    button("Stop and forget session",()->{
      LocalSession.prefs(this).edit().clear().apply();
      stopService(new android.content.Intent(this,Monitor.class));
      client.setText("");token.setText("");fetchSequence++;
      show(0);
    });
    button("Battery and notification settings",()->startActivity(new android.content.Intent(
      android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName()))));
    label("Allow notifications and check battery restrictions. Force-stop, power loss and Android time limits can stop monitoring. Reopen the app and check Position.");
    button("Back to Home",()->show(0));
    root = screens[0];
    home = new OptionsHome(this);
    root.addView(home);
    expiry = new EditText(this); spot = new EditText(this);
    expiry.addTextChangedListener(new android.text.TextWatcher(){
      public void beforeTextChanged(CharSequence t,int i,int n,int m){}
      public void onTextChanged(CharSequence t,int i,int n,int m){}
      public void afterTextChanged(android.text.Editable t){
        fetchSequence++;
        Monitor.requested=t.toString();
        if(active==0)home.drawMarket();
      }
    });
    root = screens[3];
    button("Return to Home", () -> show(0));
    root = screens[1];
    SignalPanel builderUi = new SignalPanel(this);
    LinearLayout builderHeader = new LinearLayout(this);
    builderHeader.setGravity(Gravity.CENTER_VERTICAL);
    root.addView(builderHeader);
    TextView back = builderUi.label(builderHeader,"‹",26,accent);
    back.setMinWidth(dp(44));
    back.setMinHeight(dp(48));
    back.setContentDescription("Back");
    back.setOnClickListener(v->{if(builderStage==0)show(0);else onBackPressed();});
    TextView builderTitle = builderUi.label(builderHeader,"Build legs",24,ink);
    builderTitle.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
    TextView stage = builderUi.label(builderHeader,"1 OF 3",12,accent);
    LinearLayout footer = new LinearLayout(this);
    footer.setOrientation(LinearLayout.VERTICAL);
    footer.setPadding(dp(16),dp(5),dp(16),dp(7));
    shell.addView(footer,shell.indexOfChild(tabs));
    builderNext=builderUi.button(footer,"Review payoff  ›",()->{
      if(builderStage==0)payoffTab.performClick();else aiPlanTab.performClick();
    });
    workspaceSummary = builderUi.label(root, "", 14, SignalPanel.SUB);
    marketStatus = builderUi.label(root,"",13,accent);
    legTable = new LinearLayout(this);
    legTable.setOrientation(LinearLayout.VERTICAL);
    LinearLayout bar = new LinearLayout(this);
    root.addView(bar);
    bar.setVisibility(View.GONE);
    LinearLayout content = new LinearLayout(this);
    content.setOrientation(LinearLayout.VERTICAL);
    root.addView(content);
    LinearLayout[] sections = new LinearLayout[4];
    String[] titles = {"Build", "Payoff", "AI review", "Monitor"};
    String[] stageTitles = {"Build legs", "Payoff & scenarios", "AI review", "Monitoring"};
    for (int j = 0; j < 4; j++) {
      final int index = j;
      TextView b = new TextView(this);
      b.setGravity(Gravity.CENTER);
      b.setFocusable(true);
      if (j == 1) payoffTab = b;
      if (j == 0) buildTab = b;
      if (j == 2) aiPlanTab = b;
      b.setMinWidth(0);
      b.setText(titles[j]);
      b.setPadding(0, 0, 0, 0);
      b.setTextSize(12);
      b.setSingleLine(true);
      b.setAllCaps(false);
      b.setTextColor(j==0 ? bg : ink);
      styleBuilderTab(b,j==0);
      bar.addView(b, new LinearLayout.LayoutParams(0, dp(48), 1));
      sections[j] = new LinearLayout(this);
      sections[j].setOrientation(LinearLayout.VERTICAL);
      content.addView(sections[j]);
      sections[j].setVisibility(j == 0 ? View.VISIBLE : View.GONE);
      b.setOnClickListener(
          v -> {
            for (int k = 0; k < 4; k++) {
              sections[k].setVisibility(k == index ? View.VISIBLE : View.GONE);
              TextView tab = (TextView)bar.getChildAt(k);
              tab.setTextColor(k==index ? bg : ink);
              styleBuilderTab(tab,k==index);
            }
            builderStage=index;
            builderTitle.setText(stageTitles[index]);
            stage.setText((index+1)+" OF 3");
            builderNext.setText(index==0?"Review payoff  ›":"Send to AI  ›");
            builderNext.setVisibility(active==1 && index<2?View.VISIBLE:View.GONE);
            ((ScrollView)screens[1].getParent()).scrollTo(0,0);
            if (index == 1) {
              chartDays = Math.min(chartDays, remainingDays());
              expirySlider.setMax((int) Math.ceil(remainingDays()));
              expirySlider.setProgress((int) Math.round(chartDays));
              dteLabel.setText(String.format(Locale.US, "%.1f days to expiry · model", chartDays));
              refresh();
            }
            if (index == 3) updateWorkspace();
          });
    }
    root = sections[0];
    LinearLayout contract = compactBuilderCard(root);
    LinearLayout instrument=new LinearLayout(this);
    contract.addView(instrument);
    TextView symbol=builderUi.label(instrument,"NIFTY 50",16,ink);
    symbol.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
    builderExpiry=builderUi.label(instrument,"Select expiry  ▾",14,accent);
    builderExpiry.setOnClickListener(v->expiries());
    LinearLayout buildStage=root;
    root=contract;
    strategyCards();
    root=buildStage;
    builderChain = new LinearLayout(this);
    builderChain.setOrientation(LinearLayout.VERTICAL);
    root.addView(builderChain);
    LinearLayout legsCard = compactBuilderCard(root);
    builderUi.label(legsCard,"Strategy legs",19,ink);
    legsCard.addView(legTable);
    builderUi.button(legsCard,"+ Add leg",()->{ editing = -1; openLegEditor(); });
    LinearLayout build = root;
    legEditor = builderUi.card(build);
    legEditor.setVisibility(View.GONE);
    root = legEditor;
    builderUi.label(root,"Edit contract",19,ink);
    label("Option type");
    type = spinner("CALL", "PUT");
    label("Transaction");
    side = spinner("BUY", "SELL");
    strike = field("Strike", "25000");
    premium = field("Premium", "100");
    qty = field("Quantity (units)", "65");
    button(
        "Save leg",
        () -> {
          try {
            double k = n(strike), p = n(premium), q = n(qty);
            if (!ManagementRisk.finite(k)
                || !ManagementRisk.finite(p)
                || !ManagementRisk.finite(q)
                || k <= 0
                || p < 0
                || q <= 0
                || q != Math.floor(q)) throw new Exception();
            double[] leg = {
              k, p, q, type.getSelectedItemPosition(), side.getSelectedItemPosition() == 0 ? 1 : -1
            };
            if (editing >= 0 && editing < legs.size()) legs.set(editing, leg);
            else legs.add(leg);
            editing = -1;
            legEditor.setVisibility(View.GONE);
            refresh();
          } catch (Exception e) {
            Toast.makeText(this, "Enter valid leg values", Toast.LENGTH_SHORT).show();
          }
        });
    root = build;
    button("Draft portfolios", () -> show(5));
    button("Save strategy", () -> save());
    button("Restore strategy", () -> restore());
    button(
        "Clear legs",
        () -> {
          legs.clear();
          editing = -1;
          refresh();
        });
    root = sections[1];
    LinearLayout payoffStage = root;
    LinearLayout chartCard = compactBuilderCard(payoffStage);
    builderUi.label(chartCard,"Projected P&L",19,ink);
    builderUi.label(chartCard,"Selected DTE (solid) · Expiry (dashed)",12,SignalPanel.SUB);
    workspaceGraph = new Graph();
    chartCard.addView(workspaceGraph, new LinearLayout.LayoutParams(-1, dp(196)));
    root = compactBuilderCard(payoffStage);
    workspaceScenario = builderUi.label(root,"",13,SignalPanel.SUB);
    builderUi.label(root,"Spot shock",13,ink);
    SeekBar seek = new SeekBar(this);
    seek.setMax(2000);
    seek.setProgress(1000);
    root.addView(seek);
    seek.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onStartTrackingTouch(SeekBar b) {}

          public void onStopTrackingTouch(SeekBar b) {}

          public void onProgressChanged(SeekBar b, int p, boolean user) {
            workspaceMove = p - 1000;
            updateWorkspace();
          }
        });
    dteLabel = labelForDte();
    expirySlider = new SeekBar(this);
    expirySlider.setMax(365);
    expirySlider.setProgress((int) chartDays);
    root.addView(expirySlider);
    expirySlider.setContentDescription("Days to expiry");
    expirySlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      public void onStartTrackingTouch(SeekBar bar) {}
      public void onStopTrackingTouch(SeekBar bar) {}
      public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
        if (!fromUser) return;
        chartDays = Math.min(value, remainingDays());
        dteLabel.setText(String.format(Locale.US, "%.1f days to expiry · model", chartDays));
        updateWorkspace();
      }
    });
    builderUi.label(root,"Estimated P&L by DTE (₹)",17,ink);
    timePnl = new TextView[3];
    LinearLayout outcomes = new LinearLayout(this);
    root.addView(outcomes);
    for(int i=0;i<timePnl.length;i++)timePnl[i]=tableCell(outcomes,"—",ink,42);
    button("Spot, IV & chart settings", this::chartSettings);
    root = payoffStage;
    button("Compare price, IV, skew & time", () -> lab(null));
    button("Scenario matrix", () -> scenarioMatrix());
    button("Greeks and MTM", () -> analytics());
    root = sections[2];
    LinearLayout aiStage = root;
    root = compactBuilderCard(aiStage);
    builderUi.label(root,"Export strategy",18,accent);
    aiSnapshot=builderUi.label(root,"",13,SignalPanel.SUB);
    aiLegs=new LinearLayout(this);
    aiLegs.setOrientation(LinearLayout.VERTICAL);
    root.addView(aiLegs);
    LinearLayout assumptions=compactBuilderCard(root);
    builderUi.label(assumptions,"Risk limits and costs",15,ink);
    String defaultLoss=getSharedPreferences("reviews",0).getString("basket","");
    LinearLayout exportCard=root;
    LinearLayout budgetRow = new LinearLayout(this);
    assumptions.addView(budgetRow);
    LinearLayout budgetColumn=new LinearLayout(this);
    budgetColumn.setOrientation(LinearLayout.VERTICAL);
    LinearLayout feeColumn=new LinearLayout(this);
    feeColumn.setOrientation(LinearLayout.VERTICAL);
    budgetRow.addView(budgetColumn,new LinearLayout.LayoutParams(0,-2,1));
    budgetRow.addView(feeColumn,new LinearLayout.LayoutParams(0,-2,1));
    root=budgetColumn;
    cap = field("Loss budget (₹)", defaultLoss.isEmpty()?"1000":defaultLoss);
    root=feeColumn;
    fee = field("Cost per fill (₹)", "20");
    root=exportCard;
    builderUi.button(root,"Share strategy  ›",()->requestPlan(null));
    root = compactBuilderCard(aiStage);
    builderUi.label(root,"Import AI review",19,ink);
    button("Choose plan JSON",this::pickAiFile);
    builderUi.button(root,"Review plan  ›",this::deployApprovedPaper);
    button("View imported report",this::viewAiReport);
    root = sections[3];
    workspaceMonitor = new TextView(this);
    workspaceMonitor.setTextColor(ink);
    root.addView(workspaceMonitor);
    button("Paper trade • approved plan required", () -> deployApprovedPaper());
    button("Deploy live • unavailable", () -> {});
    root.getChildAt(root.getChildCount()-1).setEnabled(false);
    button("Open Position", () -> show(7));
    label("Legacy snapshot controls");
    button("Validate paper exit plan", this::validateExitPlan);
    button("Refresh and evaluate paper plan", () -> fetch());
    button("Close paper position", () -> paperClose());
    button(
        "Disarm paper automation",
        () -> {
          getPreferences(0).edit().remove("armedExitPlan").apply();
          updateWorkspace();
        });
    root = screens[2];
    heading("Risk & payoff", "Expiry analysis • before transaction costs");
    button("Scenario P&L", () -> scenario());
    button("Expected range (IV)", () -> range());
    button("T+0 model & probability", () -> model());
    button("Defined-risk capital estimate", () -> capital());
    button("Mark-to-market & Greeks", () -> analytics());
    button("Chart settings • IV / time / zoom", () -> chartSettings());
    output = new TextView(this);
    output.setTextColor(ink);
    output.setTextSize(16);
    root.addView(output);
    graph = new Graph();
    root.addView(graph, new LinearLayout.LayoutParams(-1, dp(260)));
    root = screens[4];
    analysis = new AnalysisPanel(this);
    root = screens[5];
    heading("Draft portfolios", "Named local strategies • simulated only");
    button("Save current as new draft", () -> saveDraft());
    draftTable = new LinearLayout(this);
    draftTable.setOrientation(LinearLayout.VERTICAL);
    root.addView(draftTable);
    drawDrafts();
    root = screens[6];
    signals = new SignalPanel(this,root);
    root = screens[7];
    ledger=Ledger.get(this);
    aiReviews=new AiReviewRepository(getPreferences(0),ledger);
    aiReviewModel=new AiReviewViewModel(aiReviews,this::displayAiReview);
    positions=new PositionPanel(this,root);
    shell.addView(positions.header,shell.indexOfChild(pages));
    root=positions.tools;
    heading("Broker & legacy journal", "Manual snapshot tools");
    button("Fetch Dhan positions", () -> brokerRead("positions"));
    button("Fetch Dhan orders", () -> brokerRead("orders"));
    button("Fetch funds", () -> brokerRead("fundlimit"));
    button("Open legacy snapshot from editor", this::paperOpen);
    button("Refresh paper journal", () -> paperView());
    button("Close paper position at snapshot", () -> paperClose());
    positionResult = new TextView(this);
    positionResult.setTextColor(ink);
    root.addView(positionResult);
    paperView();
    root=screens[7];
    restoreWorkingDraft();
    refresh();
    show("com.optionedge.pro.MANAGER".equals(getIntent().getAction())?7:0);
    if(savedInstanceState!=null || getPreferences(0).getBoolean("aiHandoffPending",false)){
      int previous = savedInstanceState==null ? getPreferences(0).getInt("handoffScreen",1)
          : savedInstanceState.getInt("activeScreen",0);
      if(previous>=0 && previous<screens.length && !"com.optionedge.pro.MANAGER".equals(getIntent().getAction()))
        show(previous);
    }
    if(savedInstanceState==null && receivePlan(getIntent()))return;
    if(!"com.optionedge.pro.MANAGER".equals(getIntent().getAction())) {
      try{aiReviewModel.open(null);}catch(Exception error){warn(error);}
    }
  }

  protected void onNewIntent(android.content.Intent intent){
    super.onNewIntent(intent);
    setIntent(intent);
    if("com.optionedge.pro.MANAGER".equals(intent.getAction()))show(7);
    else receivePlan(intent);
  }

  boolean receivePlan(android.content.Intent intent) {
    boolean shared=android.content.Intent.ACTION_SEND.equals(intent.getAction());
    boolean opened=android.content.Intent.ACTION_VIEW.equals(intent.getAction());
    if(!shared && !opened)return false;
    try {
      android.net.Uri uri=shared?intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM):null;
      if(uri==null)uri=intent.getData();
      CharSequence reply=shared?intent.getCharSequenceExtra(android.content.Intent.EXTRA_TEXT):null;
      if(uri==null && intent.getClipData()!=null && intent.getClipData().getItemCount()>0)
        uri=intent.getClipData().getItemAt(0).getUri();
      if(uri!=null){
        Book.check("content".equals(uri.getScheme()),"Plan file must be shared through an Android content URI");
        importAiFile(uri,"",true);
      }else if(reply!=null&&!reply.toString().trim().isEmpty()){
        importAiReply(reply.toString(),"");
      }else throw new IllegalArgumentException("The sharing app did not send a file or text");
    }catch(Exception error){warn(error);}
    return true;
  }

  static JSONObject parseSharedPlan(String text) throws Exception {
    Book.check(text.length()<=96000,"Shared plan exceeds size limit");
    String json=text.trim();
    if(json.startsWith("\uFEFF"))json=json.substring(1).trim();
    if(json.startsWith("{"))return strictJsonObject(json);
    java.util.regex.Matcher blocks=java.util.regex.Pattern.compile(
        "```(?:json)?[ \t]*\r?\n(.*?)```",
        java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL).matcher(json);
    JSONObject found=null;
    while(blocks.find()){
      String candidate=blocks.group(1).trim();
      if(!candidate.startsWith("{"))continue;
      JSONObject next=strictJsonObject(candidate);
      Book.check(found==null,"Reply contains more than one JSON object");
      found=next;
    }
    return found==null?strictJsonObject(json):found;
  }

  private static JSONObject strictJsonObject(String json) throws Exception {
    org.json.JSONTokener parser=new org.json.JSONTokener(json);
    Object value=parser.nextValue();
    if(!(value instanceof JSONObject) || parser.nextClean()!=0)
      throw new org.json.JSONException("Expected exactly one JSON object");
    return (JSONObject)value;
  }

  void importAiReply(String text,String basketId) throws Exception {
    JSONObject plan=parseSharedPlan(text);
    if(!basketId.isEmpty() || plan.has("kind") || !plan.has("plan")){
      AiReviewRepository.Review review=aiReviewModel.importPlan(plan,basketId);
      Toast.makeText(this,review.duplicate?"AI review already imported":"AI review imported",
          Toast.LENGTH_LONG).show();
    }else{
      analysis.acceptValidated(plan.toString());
      show(4);
      analysis.select(true);
      Toast.makeText(this,"AI strategy imported",Toast.LENGTH_LONG).show();
    }
  }

  void displayAiReview(AiReviewRepository.Review review) {
    JSONObject request=review.request;
    String error=null;
    JSONObject preview=review.preview;
    try{
      preview=ledger.approve(request,review.plan,false);
      if(request.optInt("version")==0){
        if(legs.isEmpty())loadReviewDraft(request);
        StrategyResearch.unchanged(request,editor(),n(cap),n(fee));
      }
    }catch(Exception invalid){error=invalid.getMessage();}
    if(request.optInt("version")==0){show(1);aiPlanTab.performClick();}
    else{show(7);positions.focusReview(review.strategyId());}
    if(openPlanScreen!=null)openPlanScreen.dialog.dismiss();
    openPlanScreen=new BuilderPlanScreen(this,request,review.plan,preview,
        ()->commitReviewedPlan(request,review.plan,review.snapshotKey()));
    openPlanScreen.show(error);
  }

  private void loadReviewDraft(JSONObject request) throws Exception {
    JSONArray rows=request.getJSONArray("legs");
    ArrayList<double[]> restored=new ArrayList<>();
    for(int i=0;i<rows.length();i++){
      JSONObject leg=rows.getJSONObject(i);
      int units=Book.units(leg);
      restored.add(new double[]{leg.getDouble("strike"),leg.getDouble("premium"),
          Math.abs(units), "CE".equals(leg.getString("type"))?0:1,units>0?1:-1});
    }
    legs=restored;
    expiry.setText(request.getString("expiry"));
    spot.setText(request.getString("spot"));
    cap.setText(request.getString("maxCumulativeLoss"));
    fee.setText(request.getString("fee"));
    saveWorkingDraft();
    refresh();
  }

  double payoff(double x) {
    double y = 0;
    for (double[] l : legs)
      y += l[4] * l[2] * (Math.max(0, l[3] == 0 ? x - l[0] : l[0] - x) - l[1]);
    return y;
  }

  void refresh() {
    drawBuilderChain();
    drawLegs();
    updateWorkspace();
    if (legs.isEmpty()) {
      output.setText("No strategy legs yet");
      graph.invalidate();
      return;
    }
    StringBuilder s = new StringBuilder();
    TreeSet<Double> ks = new TreeSet<>();
    ks.add(0.0);
    double slope = 0;
    for (double[] l : legs) {
      ks.add(l[0]);
      if (l[3] == 0) slope += l[4] * l[2];
      s.append(l[4] > 0 ? "BUY " : "SELL ")
          .append(l[3] == 0 ? "CE " : "PE ")
          .append(l[0])
          .append(" @ ")
          .append(l[1])
          .append(" x ")
          .append(l[2])
          .append("\n");
    }
    double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
    Double prev = null;
    String be = "";
    for (double k : ks) {
      double p = payoff(k);
      min = Math.min(min, p);
      max = Math.max(max, p);
      if (prev != null && p * payoff(prev) < 0)
        be +=
            String.format(
                Locale.US, "%.2f ", prev - payoff(prev) * (k - prev) / (p - payoff(prev)));
      if (p == 0) be += k + " ";
      prev = k;
    }
    if (prev != null && slope != 0 && -payoff(prev) / slope > 0)
      be += String.format(Locale.US, "%.2f", prev - payoff(prev) / slope);
    s.append("Expiry P&L before brokerage and taxes\n");
    s.append("Max profit: ")
        .append(slope > 0 ? "Unlimited" : String.format(Locale.US, "%.2f", max))
        .append("\nMax loss: ")
        .append(slope < 0 ? "Unlimited" : Math.max(0, -min))
        .append("\nBreakeven: ")
        .append(be);
    output.setText(s);
    graph.invalidate();
  }

  long chainFetched;
  long fetchSequence, nextChainRequest;

  void fetch() {
    if (client.length()==0 || token.length()==0) { show(3); return; }
    if (expiry.length()==0) { expiries(); return; }
    long started = SystemClock.elapsedRealtime();
    if (started < nextChainRequest) {
      Toast.makeText(this, "Wait three seconds before refreshing", Toast.LENGTH_SHORT).show();
      return;
    }
    nextChainRequest = started + 3100;
    long sequence = ++fetchSequence;
    String c = client.getText().toString(),
        t = token.getText().toString(),
        e = expiry.getText().toString();
    new Thread(
            () -> {
              try {
                HttpURLConnection h =
                    (HttpURLConnection)
                        new URL("https://api.dhan.co/v2/optionchain").openConnection();
                h.setRequestMethod("POST");
                h.setConnectTimeout(15000);
                h.setReadTimeout(15000);
                h.setRequestProperty("access-token", t);
                h.setRequestProperty("client-id", c);
                h.setRequestProperty("Content-Type", "application/json");
                h.setDoOutput(true);
                JSONObject j = new JSONObject();
                j.put("UnderlyingScrip", 13);
                j.put("UnderlyingSeg", "IDX_I");
                j.put("Expiry", e);
                h.getOutputStream().write(j.toString().getBytes("UTF-8"));
                int httpStatus = h.getResponseCode();
                if (httpStatus != 200) throw new Exception("HTTP " + httpStatus);
                String raw = new Scanner(h.getInputStream(), "UTF-8").useDelimiter("\\A").next();
                JSONObject d = new JSONObject(raw).getJSONObject("data");
                JSONObject oc = d.getJSONObject("oc");
                OptionSnapshot snapshot = new OptionSnapshot(oc,d.getDouble("last_price"),e,
                    System.currentTimeMillis() - (SystemClock.elapsedRealtime() - started));
                JSONObject packet = MarketResearch.market(snapshot, oc);
                runOnUiThread(
                    () -> {
                      if (sequence != fetchSequence) return;
                      chain = oc;
                      chainFetched = snapshot.fetched;
                      chainExpiry = e;
                      spot.setText(d.optString("last_price"));
                      status.setText(
                          "NIFTY  " + d.optString("last_price") + "  |  " + e + "  • snapshot");
                      refresh();
                      evaluatePaperExit(SystemClock.elapsedRealtime() - started);
                      home.update(snapshot);
                      analysis.update(snapshot, packet);
                    });
                try {
                  JSONObject indexes=MarketResearch.indexes((path,payload)->Feed.post(c,t,path,payload),
                      System.currentTimeMillis());
                  runOnUiThread(()->{
                    if(sequence==fetchSequence && !isDestroyed()){
                      home.indexes(indexes);
                      analysis.indexes(indexes);
                    }
                  });
                } catch(Exception unavailable) {
                  // The independently loaded chain remains available.
                }
              } catch (Exception ex) {
                runOnUiThread(
                    () -> {
                      if (sequence != fetchSequence) return;
                      status.setText("Dhan request failed");
                      new AlertDialog.Builder(this)
                          .setMessage("Dhan request failed: " + ex.getMessage())
                          .setPositiveButton("OK", null)
                          .show();
                    });
              }
            })
        .start();
  }

  void expiries() {
    if (client.length()==0 || token.length()==0) { show(3); return; }
    String c = client.getText().toString(), t = token.getText().toString();
    new Thread(
            () -> {
              try {
                HttpURLConnection h =
                    (HttpURLConnection)
                        new URL("https://api.dhan.co/v2/optionchain/expirylist").openConnection();
                h.setRequestMethod("POST");
                h.setConnectTimeout(15000);
                h.setReadTimeout(15000);
                h.setRequestProperty("access-token", t);
                h.setRequestProperty("client-id", c);
                h.setRequestProperty("Content-Type", "application/json");
                h.setDoOutput(true);
                h.getOutputStream()
                    .write(
                        "{\"UnderlyingScrip\":13,\"UnderlyingSeg\":\"IDX_I\"}".getBytes("UTF-8"));
                JSONArray a =
                    new JSONObject(
                            new Scanner(h.getInputStream(), "UTF-8").useDelimiter("\\A").next())
                        .getJSONArray("data");
                String[] dates = new String[a.length()];
                for (int i = 0; i < a.length(); i++) dates[i] = a.getString(i);
                runOnUiThread(
                    () ->
                        new AlertDialog.Builder(this)
                            .setTitle("Select expiry")
                            .setItems(dates, (d, i) -> { expiry.setText(dates[i]); fetch(); })
                            .show());
              } catch (Exception ex) {
                runOnUiThread(
                    () ->
                        new AlertDialog.Builder(this)
                            .setMessage("Expiry request failed: " + ex.getMessage())
                            .setPositiveButton("OK", null)
                            .show());
              }
            })
        .start();
  }

  JSONObject quote(double k, int type) throws Exception {
    if (chain == null || !chainExpiry.equals(expiry.getText().toString()))
      throw new Exception("Load the matching expiry first");
    Iterator<String> it = chain.keys();
    while (it.hasNext()) {
      String key = it.next();
      if (Double.parseDouble(key) == k)
        return chain.getJSONObject(key).getJSONObject(type == 0 ? "ce" : "pe");
    }
    throw new Exception("Strike unavailable");
  }

  void browse() {
    try {
      if (chain == null || !chainExpiry.equals(expiry.getText().toString()))
        throw new Exception("Fetch matching option chain first");
      ScrollView sc = new ScrollView(this);
      LinearLayout list = new LinearLayout(this);
      list.setOrientation(LinearLayout.VERTICAL);
      sc.addView(list);
      ArrayList<Double> keys = new ArrayList<>();
      Iterator<String> it = chain.keys();
      while (it.hasNext()) keys.add(Double.parseDouble(it.next()));
      Collections.sort(keys);
      double center = n(spot);
      AlertDialog dialog =
          new AlertDialog.Builder(this)
              .setTitle("Option chain • tap CE or PE")
              .setView(sc)
              .setNegativeButton("Close", null)
              .create();
      for (double k : keys) {
        if (Math.abs(k - center) > 1000) continue;
        LinearLayout row = new LinearLayout(this);
        for (int t = 0; t < 2; t++) {
          final int cp = t;
          JSONObject q = quote(k, t);
          Button b = new Button(this);
          b.setAllCaps(false);
          b.setText(
              String.format(
                  Locale.US,
                  "%.0f %s\n₹%.2f | IV %.1f\nOI %d",
                  k,
                  t == 0 ? "CE" : "PE",
                  q.getDouble("last_price"),
                  q.optDouble("implied_volatility"),
                  q.optLong("oi")));
          b.setTextSize(12);
          row.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
          b.setOnClickListener(
              v -> {
                type.setSelection(cp);
                strike.setText("" + k);
                premium.setText(q.optString("last_price"));
                dialog.dismiss();
                show(1);
              });
        }
        list.addView(row);
      }
      dialog.show();
    } catch (Exception e) {
      Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
    }
  }

  void analytics() {
    try {
      if (legs.isEmpty()) throw new Exception("Add strategy legs first");
      double pnl = 0;
      double[] sums = new double[4];
      String[] names = {"delta", "gamma", "theta", "vega"};
      boolean complete = true;
      for (double[] l : legs) {
        JSONObject q = quote(l[0], (int) l[3]);
        pnl += (q.getDouble("last_price") - l[1]) * l[2] * l[4];
        JSONObject g = q.optJSONObject("greeks");
        for (int i = 0; i < 4; i++) {
          if (g == null || !g.has(names[i]) || !ManagementRisk.finite(g.optDouble(names[i])))
            complete = false;
          else sums[i] += g.optDouble(names[i]) * l[2] * l[4];
        }
      }
      String msg = String.format(Locale.US, "Snapshot P&L: ₹%.2f (before costs)", pnl);
      if (complete)
        for (int i = 0; i < 4; i++)
          msg += String.format(Locale.US, "\n%s: %.3f", names[i], sums[i]);
      else msg += "\nGreeks unavailable for one or more legs";
      new AlertDialog.Builder(this)
          .setTitle("Position analytics")
          .setMessage(msg)
          .setPositiveButton("OK", null)
          .show();
    } catch (Exception e) {
      Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
    }
  }

  void range() {
    try {
      double x = n(spot);
      double k = Math.round(x / 50) * 50;
      double iv =
          (quote(k, 0).getDouble("implied_volatility")
                  + quote(k, 1).getDouble("implied_volatility"))
              / 200;
      java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
      f.setLenient(false);
      f.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
      long end = f.parse(chainExpiry).getTime() + 55800000L;
      double days = Math.max(0, (end - System.currentTimeMillis()) / 86400000.0);
      double move = x * iv * Math.sqrt(days / 365);
      new AlertDialog.Builder(this)
          .setTitle("Estimated one-standard-deviation range")
          .setMessage(
              String.format(
                  Locale.US,
                  "ATM IV %.2f%%\n"
                      + "Days %.2f\n"
                      + "Expected move ±%.0f\n"
                      + "Range %.0f – %.0f\n"
                      + "Model estimate, not a guaranteed range.",
                  iv * 100,
                  days,
                  move,
                  x - move,
                  x + move))
          .setPositiveButton("OK", null)
          .show();
    } catch (Exception e) {
      Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
    }
  }

  double bs(double x, double k, double vol, double years, double r, int cp) {
    return Scenario.bs(x, k, vol, years, r, cp);
  }

  double cdf(double x) {
    return Scenario.cdf(x);
  }

  void model() {
    if (legs.isEmpty()) {
      Toast.makeText(this, "Add legs first", Toast.LENGTH_SHORT).show();
      return;
    }
    LinearLayout form = new LinearLayout(this);
    form.setOrientation(LinearLayout.VERTICAL);
    String[] labels = {
      "Scenario spot", "Annual IV (%)", "Days to expiry", "Annual risk-free rate (%)"
    };
    String[] defaults = {spot.getText().toString(), "15", "2", "6"};
    EditText[] fields = new EditText[4];
    for (int i = 0; i < 4; i++) {
      TextView t = new TextView(this);
      t.setText(labels[i]);
      form.addView(t);
      fields[i] = new EditText(this);
      fields[i].setInputType(8194);
      fields[i].setText(defaults[i]);
      form.addView(fields[i]);
    }
    new AlertDialog.Builder(this)
        .setTitle("Theoretical valuation")
        .setView(form)
        .setPositiveButton(
            "Calculate",
            (d, w) -> {
              try {
                double x = n(fields[0]),
                    v = n(fields[1]) / 100,
                    y = n(fields[2]) / 365,
                    r = n(fields[3]) / 100;
                if (!(x > 0 && v > 0 && y >= 0 && r >= 0)) throw new Exception();
                double pnl = 0;
                for (double[] l : legs)
                  pnl += l[4] * l[2] * (bs(x, l[0], v, y, r, (int) l[3]) - l[1]);
                double pop = 0;
                int count = 4000;
                for (int i = 0; i < count; i++) {
                  double z = -8 + 16 * (i + .5) / count;
                  double terminal = x * Math.exp(-v * v * y / 2 + v * Math.sqrt(y) * z);
                  if (payoff(terminal) > 0)
                    pop += Math.exp(-z * z / 2) / Math.sqrt(2 * Math.PI) * 16 / count;
                }
                new AlertDialog.Builder(this)
                    .setTitle("Model results")
                    .setMessage(
                        String.format(
                            Locale.US,
                            "Theoretical P&L: ₹%.2f\n"
                                + "Estimated expiry probability of profit: %.1f%%\n"
                                + "Assumes constant IV, zero dividend yield and lognormal terminal"
                                + " spot with zero drift for probability. Before costs; not a live"
                                + " quote.",
                            pnl,
                            pop * 100))
                    .setPositiveButton("OK", null)
                    .show();
              } catch (Exception e) {
                Toast.makeText(this, "Invalid model inputs", Toast.LENGTH_SHORT).show();
              }
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void capital() {
    if (legs.isEmpty()) return;
    double slope = 0, min = payoff(0);
    for (double[] l : legs) {
      min = Math.min(min, payoff(l[0]));
      if (l[3] == 0) slope += l[4] * l[2];
    }
    new AlertDialog.Builder(this)
        .setTitle("Expiry risk capital")
        .setMessage(
            slope < 0
                ? "Unbounded upside loss. Broker margin required."
                : String.format(
                    Locale.US,
                    "Maximum expiry loss: ₹%.2f\n"
                        + "This is NOT broker margin or available buying power.",
                    Math.max(0, -min)))
        .setPositiveButton("OK", null)
        .show();
  }

  TextView cell(String value, int color) {
    TextView t = new TextView(this);
    t.setText(value);
    t.setTextColor(color);
    t.setTextSize(12);
    t.setPadding(dp(5), dp(10), dp(5), dp(10));
    t.setGravity(17);
    return t;
  }

  TextView workspaceSummary, workspaceScenario, workspaceMonitor;
  Graph workspaceGraph;
  int workspaceMove = 0;

  void updateWorkspace() {
    if (workspaceSummary == null) return;
    double credit = 0;
    for (double[] l : legs) credit -= l[4] * l[1] * l[2];
    workspaceSummary.setText(
        String.format(Locale.US, "%d legs  •  Net premium ₹%.2f", legs.size(), credit));
    if(aiSnapshot!=null) {
      aiSnapshot.setText("NIFTY  ·  "+(expiry.length()==0?"No expiry selected":expiry.getText())
          +"   ·   "+legs.size()+" legs");
      aiLegs.removeAllViews();
      if(!legs.isEmpty()){
        LinearLayout headings=new LinearLayout(this);
        aiLegs.addView(headings);
        for(String label:new String[]{"Side","Contract","Premium","Units"})
          tableCell(headings,label,SignalPanel.SUB,26);
      }
      for(double[] leg:legs){
        LinearLayout row=new LinearLayout(this);
        row.setBackgroundColor(0xff0b1d32);
        aiLegs.addView(row);
        tableCell(row,leg[4]>0?"BUY":"SELL",leg[4]>0?0xff83edbb:0xffffa39d,27);
        tableCell(row,String.format(Locale.US,"%,.0f %s",leg[0],leg[3]==0?"CE":"PE"),ink,27);
        tableCell(row,String.format(Locale.US,"%.2f",leg[1]),ink,27);
        tableCell(row,String.format(Locale.US,"%.0f",leg[2]),ink,27);
      }
    }
    if (workspaceGraph != null) workspaceGraph.invalidate();
    if (workspaceScenario != null)
      try {
        double x = Math.max(0, n(spot) + workspaceMove);
        workspaceScenario.setText(String.format(Locale.US,"Spot %,.0f  ·  IV %.1f%%  ·  Before costs",x,chartIv*100));
        if(timePnl!=null){
          double[] pnl={theoretical(x,remainingDays()),theoretical(x),payoff(x)};
          String[] headings={"Today",String.format(Locale.US,"%.1f DTE",chartDays),"Expiry"};
          for(int i=0;i<timePnl.length;i++){
            timePnl[i].setText(headings[i]+String.format(Locale.US,"\n%+,.0f",pnl[i]));
            timePnl[i].setTextColor(pnl[i]>=0?0xff83edbb:0xffffa39d);
          }
        }
      } catch (Exception ignored) {
      }
    if (workspaceMonitor != null)
      workspaceMonitor.setText(
          "V9 service • "
              + Monitor.message
              + "\nLegacy • "
              + (getPreferences(0).contains("paperActive")
                  ? "Paper position open"
                  : "No paper position")
              + "\n"
              + (getPreferences(0).contains("armedExitPlan")
                  ? "Snapshot exit rules armed"
                  : "Automation disarmed")
              + "\nLive execution disabled");
  }

  void validateExitPlan() {
    try {
      JSONObject p = new JSONObject(getPreferences(0).getString("unvalidatedAiDraft", ""));
      JSONObject active = new JSONObject(getPreferences(0).getString("paperActive", ""));
      JSONObject req = new JSONObject(getPreferences(0).getString("lastAiRequest", ""));
      if (!p.getString("snapshotId").equals(req.getString("snapshotId"))
          || !active.getString("expiry").equals(req.getString("expiry")))
        throw new Exception("Snapshot or expiry mismatch");
      JSONArray a = active.getJSONArray("legs"), b = req.getJSONArray("legs");
      if (a.length() != b.length()) throw new Exception("Leg mismatch");
      for (int i = 0; i < a.length(); i++) {
        JSONArray l = a.getJSONArray(i);
        JSONObject r = b.getJSONObject(i);
        if (l.getDouble(0) != r.getDouble("strike")
            || l.getDouble(1) != r.getDouble("premium")
            || l.getDouble(2) != r.getDouble("quantity")
            || !(l.getInt(3) == 0 ? "CE" : "PE").equals(r.getString("type"))
            || !(l.getDouble(4) > 0 ? "BUY" : "SELL").equals(r.getString("side")))
          throw new Exception("Leg mismatch");
      }
      JSONObject rule = p.getJSONObject("paperExit");
      ManagementRisk.Limits limits = readLimits(rule);
      double cap = req.getDouble("maxCumulativeLoss");
      if (!ManagementRisk.finite(cap)
          || limits.loss > cap
          || limits.loss > active.optDouble("lossCap", cap))
        throw new Exception("Cannot increase the position loss limit");
      long opened = active.getLong("opened");
      JSONObject armed = new JSONObject();
      armed.put("opened", opened).put("maxLoss", limits.loss).put("targetProfit", limits.target);
      String trail = "No trailing exit.";
      if (limits.activation > 0) {
        armed.put("activation", limits.activation).put("drawdown", limits.drawdown);
        trail = "Trail by ₹" + limits.drawdown + " once peak reaches ₹" + limits.activation + ".";
      }
      if (getPreferences(0).contains("armedExitPlan")) {
        JSONObject prior = new JSONObject(getPreferences(0).getString("armedExitPlan", ""));
        if (prior.getLong("opened") == opened
            && !ManagementRisk.permitsReplacement(readLimits(prior), limits))
          throw new Exception("Cannot widen armed loss limit");
      }
      active.put("lossCap", limits.loss);
      new AlertDialog.Builder(this)
          .setTitle("Arm paper exit only?")
          .setMessage(
              "Loss ₹"
                  + limits.loss
                  + " • Target ₹"
                  + limits.target
                  + "\n"
                  + trail
                  + "\nRecorded peak ₹"
                  + active.optDouble("peak", 0)
                  + ". Only checked on matching fetches within 15 seconds. Exchange quote age"
                  + " unknown. Before costs. Gaps may exceed limits. No live orders.")
          .setPositiveButton(
              "Arm",
              (d, w) -> {
                if (!activeStillOpen(opened)) return;
                getPreferences(0)
                    .edit()
                    .putString("paperActive", active.toString())
                    .putString("armedExitPlan", armed.toString())
                    .apply();
                fetchSequence++;
                updateWorkspace();
                paperView();
              })
          .setNegativeButton("Cancel", null)
          .show();
    } catch (Exception e) {
      new AlertDialog.Builder(this)
          .setTitle("Validation blocked")
          .setMessage(e.getMessage())
          .setPositiveButton("OK", null)
          .show();
    }
  }

  boolean activeStillOpen(long opened) {
    try {
      return new JSONObject(getPreferences(0).getString("paperActive", "")).getLong("opened")
          == opened;
    } catch (JSONException e) {
      return false;
    }
  }

  ManagementRisk.Limits readLimits(JSONObject rule) throws JSONException {
    double loss = rule.getDouble("maxLoss"), target = rule.getDouble("targetProfit");
    if (rule.has("activation") || rule.has("drawdown"))
      return new ManagementRisk.Limits(
          loss, target, rule.getDouble("activation"), rule.getDouble("drawdown"));
    return new ManagementRisk.Limits(loss, target);
  }

  void evaluatePaperExit(long elapsed) {
    if(elapsed>15000||legacyExecuting)return;
    android.content.SharedPreferences prefs=getPreferences(0);
    if(!prefs.contains("armedExitPlan"))return;
    try{legacyExecute(new JSONObject(prefs.getString("paperActive","")),false,true);}
    catch(Exception error){status.append(" · Paper exit paused");}
  }

  void drawLegs() {
    if (legTable == null) return;
    legTable.removeAllViews();
    if (legs.isEmpty()) {
      legTable.addView(cell("No trades added", ink));
      return;
    }
    for (int i = 0; i < legs.size(); i++) {
      final int idx = i;
      double[] l = legs.get(i);
      LinearLayout row = new LinearLayout(this);
      android.graphics.drawable.GradientDrawable surface = new android.graphics.drawable.GradientDrawable();
      surface.setColor(panel);
      surface.setCornerRadius(dp(9));
      row.setBackground(surface);
      row.setGravity(Gravity.CENTER_VERTICAL);
      row.setMinimumHeight(dp(36));
      String[] vals = {
        l[4] > 0 ? "BUY" : "SELL",
        String.format(Locale.US, "%.0f %s", l[0], l[3] == 0 ? "CE" : "PE"),
        String.format(Locale.US, "₹%.2f", l[1]),
        String.format(Locale.US, "%.0f units", l[2])
      };
      for (int j = 0; j < vals.length; j++)
        row.addView(
            cell(vals[j], j == 0 ? (l[4] > 0 ? 0xff34d399 : 0xfffb7185) : ink),
            new LinearLayout.LayoutParams(0, -2, 1));
      row.setOnLongClickListener(
          v -> {
            new AlertDialog.Builder(this)
                .setTitle("Remove leg " + (idx + 1) + "?")
                .setPositiveButton(
                    "Remove",
                    (d, w) -> {
                      legs.remove(idx);
                      editing = -1;
                      refresh();
                    })
                .setNegativeButton("Cancel", null)
                .show();
            return true;
          });
      row.setOnClickListener(
          v -> {
            editing = idx;
            strike.setText("" + l[0]);
            premium.setText("" + l[1]);
            qty.setText("" + l[2]);
            type.setSelection((int) l[3]);
            side.setSelection(l[4] > 0 ? 0 : 1);
            openLegEditor();
          });
      legTable.addView(row);
    }
  }

  void marketStats() {
    try {
      if (chain == null || !chainExpiry.equals(expiry.getText().toString()))
        throw new Exception("Load matching chain first");
      ArrayList<Double> k = new ArrayList<>();
      Iterator<String> it = chain.keys();
      while (it.hasNext()) k.add(Double.parseDouble(it.next()));
      double ce = 0, pe = 0, best = Double.POSITIVE_INFINITY, pain = 0;
      for (double x : k) {
        ce += quote(x, 0).getDouble("oi");
        pe += quote(x, 1).getDouble("oi");
      }
      for (double x : k) {
        double cost = 0;
        for (double y : k)
          cost +=
              Math.max(0, x - y) * quote(y, 0).getDouble("oi")
                  + Math.max(0, y - x) * quote(y, 1).getDouble("oi");
        if (cost < best) {
          best = cost;
          pain = x;
        }
      }
      new AlertDialog.Builder(this)
          .setTitle("Snapshot market analytics")
          .setMessage(
              String.format(
                  Locale.US,
                  "PCR (OI): %.2f\n"
                      + "Max pain: %.0f\n"
                      + "Call OI: %.0f\n"
                      + "Put OI: %.0f\n"
                      + "Not a price forecast.",
                  pe / ce,
                  pain,
                  ce,
                  pe))
          .setPositiveButton("OK", null)
          .show();
    } catch (Exception e) {
      Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
    }
  }

  void saveDraft() {
    if (legs.isEmpty()) return;
    EditText name = new EditText(this);
    new AlertDialog.Builder(this)
        .setTitle("Draft name")
        .setView(name)
        .setPositiveButton(
            "Save",
            (d, w) -> {
              try {
                String key = name.getText().toString().trim();
                if (key.isEmpty()) return;
                JSONObject obj = new JSONObject();
                JSONArray a = new JSONArray();
                for (double[] l : legs) {
                  JSONArray r = new JSONArray();
                  for (double x : l) r.put(x);
                  a.put(r);
                }
                obj.put("legs", a);
                obj.put("expiry", expiry.getText().toString());
                obj.put("spot", spot.getText().toString());
                getSharedPreferences("drafts", 0).edit().putString(key, obj.toString()).apply();
                drawDrafts();
              } catch (Exception e) {
                Toast.makeText(this, "Save failed", Toast.LENGTH_SHORT).show();
              }
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void drawDrafts() {
    draftTable.removeAllViews();
    android.content.SharedPreferences prefs = getSharedPreferences("drafts", 0);
    for (String key : new TreeSet<String>(prefs.getAll().keySet())) {
      Button b = new Button(this);
      b.setText(key);
      b.setAllCaps(false);
      draftTable.addView(b);
      b.setOnClickListener(
          v ->
              new AlertDialog.Builder(this)
                  .setTitle(key)
                  .setItems(
                      new String[] {"Load (replace current)", "Delete"},
                      (d, i) -> {
                        if (i == 1) {
                          prefs.edit().remove(key).apply();
                          drawDrafts();
                          return;
                        }
                        try {
                          JSONObject o = new JSONObject(prefs.getString(key, ""));
                          JSONArray a = o.getJSONArray("legs");
                          ArrayList<double[]> next = new ArrayList<>();
                          for (int j = 0; j < a.length(); j++) {
                            double[] l = new double[5];
                            for (int z = 0; z < 5; z++) l[z] = a.getJSONArray(j).getDouble(z);
                            next.add(l);
                          }
                          legs = next;
                          editing = -1;
                          expiry.setText(o.getString("expiry"));
                          spot.setText(o.getString("spot"));
                          refresh();
                          show(1);
                        } catch (Exception e) {
                          Toast.makeText(this, "Load failed", Toast.LENGTH_SHORT).show();
                        }
                      })
                  .show());
    }
  }

  TextView labelForDte() {
    TextView title = new TextView(this);
    title.setTextColor(ink);
    title.setText("Days to expiry · model");
    root.addView(title);
    return title;
  }

  double remainingDays() {
    try {
      java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
      f.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
      return Math.max(0, (f.parse(expiry.getText() + " 15:30").getTime()
          - System.currentTimeMillis()) / 86400000.0);
    } catch (Exception e) {
      return 0;
    }
  }

  double theoretical(double x) { return theoretical(x, chartDays); }

  double theoretical(double x, double days) {
    if (days <= 0) return payoff(x);
    double p = 0;
    for (double[] l : legs)
      p += l[4] * l[2] * (bs(x, l[0], chartIv, days / 365, .06, (int) l[3]) - l[1]);
    return p;
  }

  void chartSettings() {
    LinearLayout f = new LinearLayout(this);
    f.setOrientation(LinearLayout.VERTICAL);
    EditText[] e = new EditText[3];
    String[] names = {"IV percent", "Days remaining", "Chart range ± percent"};
    double[] defaults = {chartIv * 100, chartDays, chartWidth * 100};
    for (int i = 0; i < 3; i++) {
      f.addView(cell(names[i], ink));
      e[i] = new EditText(this);
      e[i].setInputType(8194);
      e[i].setText("" + defaults[i]);
      f.addView(e[i]);
    }
    new AlertDialog.Builder(this)
        .setTitle("Model chart assumptions")
        .setView(f)
        .setPositiveButton(
            "Apply",
            (d, w) -> {
              try {
                double v = n(e[0]), t = n(e[1]), z = n(e[2]);
                if (!(v > 0 && v <= 300 && t >= 0 && t <= 365 && z >= 1 && z <= 50))
                  throw new Exception();
                chartIv = v / 100;
                chartDays = t;
                chartWidth = z / 100;
                graph.invalidate();
              } catch (Exception ex) {
                Toast.makeText(this, "Invalid inputs", Toast.LENGTH_SHORT).show();
              }
            })
        .show();
  }

  TextView positionResult; SignalPanel signals;

  private boolean legacyExecuting;

  private JSONObject legacyBasket(JSONObject position) throws Exception {
    JSONArray rows=position.getJSONArray("legs"),contracts=new JSONArray();
    for(int i=0;i<rows.length();i++){
      JSONArray row=rows.getJSONArray(i);
      contracts.put(new JSONObject().put("strike",row.getDouble(0)).put("premium",row.getDouble(1))
          .put("quantity",row.getDouble(2)).put("type",row.getInt(3)==0?"CE":"PE")
          .put("side",row.getDouble(4)>0?"BUY":"SELL"));
    }
    return new JSONObject().put("id","legacy-"+position.optLong("opened"))
        .put("expiry",position.getString("expiry")).put("legs",contracts).put("step",0)
        .put("plan",new JSONObject().put("rules",new JSONArray()));
  }

  void paperOpen() {
    try {
      Book.check(!getPreferences(0).contains("paperActive"),"Close the existing paper position first");
      JSONArray rows=new JSONArray();
      for(double[] leg:legs){
        JSONArray row=new JSONArray();
        for(double value:leg)row.put(value);
        rows.put(row);
      }
      JSONObject draft=new JSONObject().put("legs",rows).put("expiry",expiry.getText().toString())
          .put("opened",System.currentTimeMillis()).put("fee",n(fee)).put("lossBudget",n(cap));
      legacyExecute(draft,true,false);
    }catch(Exception error){warn(error);}
  }

  private void legacyExecute(JSONObject position,boolean entry,boolean automatic) {
    if(legacyExecuting)return;
    String c=client.getText().toString(), t=token.getText().toString();
    org.json.JSONObject basket;
    try{
      basket=legacyBasket(position);
      MarketExecution.guard(this).requireSession(basket,null,"PAPER",
          entry?"LEGACY_ENTRY":automatic?"LEGACY_AUTO_EXIT":"LEGACY_CLOSE",
          (entry||automatic)&&MarketExecution.stopped(this));
    }catch(Exception error){if(!automatic)warn(error);else status.append(" · Paper execution paused");return;}
    legacyExecuting=true;
    new Thread(()->{
      try{
        JSONObject q=Feed.load(c,t,position.getString("expiry"),Collections.singletonList(basket));
        runOnUiThread(()->{
          try{applyLegacyExecution(position,basket,q,entry,automatic);}
          catch(Exception error){if(!automatic)warn(error);else status.append(" · Paper execution paused");}
          finally{legacyExecuting=false;}
        });
      }catch(Exception error){runOnUiThread(()->{legacyExecuting=false;if(!automatic)warn(error);});}
    },"legacy-paper-quotes").start();
  }

  private void applyLegacyExecution(JSONObject position,JSONObject basket,JSONObject q,boolean entry,
      boolean automatic) throws Exception {
    android.content.SharedPreferences prefs=getPreferences(0);
    String action=entry?"LEGACY_ENTRY":automatic?"LEGACY_AUTO_EXIT":"LEGACY_CLOSE";
    ExecutionGuard guard=MarketExecution.guard(this);
    JSONArray contracts=basket.getJSONArray("legs");
    guard.require(basket,q,contracts,"PAPER",action,(entry||automatic)&&MarketExecution.stopped(this),true,true);
    JSONObject executable=new JSONObject(q.toString()).put("executionVerified",true)
        .put("slippage",PreferencesPanel.limit(this,"slippage",0));
    double feePerLeg=position.optDouble("fee",n(fee));
    Book.check(ManagementRisk.finite(feePerLeg)&&feePerLeg>=0,"Invalid paper costs");
    double costs=Book.times(feePerLeg,2*contracts.length());
    if(entry){
      Book.check(!prefs.contains("paperActive"),"Paper position already open");
      Book.validate(contracts,true);
      Book.value(contracts,executable,true);
      double budget=Book.positive(position,"lossBudget");
      double configured=PreferencesPanel.limit(this,"basket",Double.POSITIVE_INFINITY);
      // The legacy journal does not participate in the account-level basket ledger.
      boolean risk=Book.sum(budget,0)<=configured && ExpiryRisk.maxLoss(contracts,-costs)<=budget
          && !ManagementRisk.finite(PreferencesPanel.limit(this,"daily",Double.POSITIVE_INFINITY))
          && !ManagementRisk.finite(PreferencesPanel.limit(this,"total",Double.POSITIVE_INFINITY));
      guard.require(basket,q,contracts,"PAPER",action,MarketExecution.stopped(this),risk,true);
      for(int i=0;i<contracts.length();i++)position.getJSONArray("legs").getJSONArray(i)
          .put(1,contracts.getJSONObject(i).getDouble("premium"));
      position.put("entry",q.getDouble("spot")).put("lastExecutionQuote",q.getLong("time"));
      prefs.edit().putString("paperActive",position.toString()).apply();
      show(7);
    }else{
      JSONObject current=new JSONObject(prefs.getString("paperActive",""));
      Book.check(current.getLong("opened")==position.getLong("opened"),"Paper position changed");
      Book.check(q.getLong("time")>current.optLong("lastExecutionQuote"),"Duplicate paper quote");
      double pnl=Book.sum(Book.value(contracts,executable,false),-Book.basis(contracts),-costs);
      if(automatic){
        JSONObject plan=new JSONObject(prefs.getString("armedExitPlan",""));
        Book.check(plan.getLong("opened")==position.getLong("opened"),"Paper plan changed");
        double peak=Math.max(current.optDouble("peak",0),pnl);
        ManagementRisk.Action result=ManagementRisk.evaluate(readLimits(plan),pnl,peak,0,15000);
        if(result==ManagementRisk.Action.HOLD){
          prefs.edit().putString("paperActive",current.put("peak",peak)
              .put("lastExecutionQuote",q.getLong("time")).toString()).apply();
          return;
        }
        action=result.name();
      }
      guard.require(basket,q,contracts,"PAPER",action,automatic&&MarketExecution.stopped(this),true,true);
      prefs.edit().remove("paperActive").remove("armedExitPlan")
          .putString("paperHistory",String.format(Locale.US,"%s • ₹%.2f net\n",action,pnl)
              +prefs.getString("paperHistory","")).apply();
    }
    paperView();
    updateWorkspace();
  }

  double paperPnl(JSONObject o) throws Exception {
    if (!o.getString("expiry").equals(chainExpiry))
      throw new Exception("Load matching expiry snapshot");
    JSONArray a = o.getJSONArray("legs");
    double p = 0;
    for (int i = 0; i < a.length(); i++) {
      JSONArray l = a.getJSONArray(i);
      double price = quote(l.getDouble(0), l.getInt(3)).getDouble("last_price");
      if (!ManagementRisk.finite(price) || price <= 0)
        throw new Exception("Missing valid last trade");
      p += (price - l.getDouble(1)) * l.getDouble(2) * l.getDouble(4);
    }
    return p;
  }

  void paperView() {
    try {
      String raw = getPreferences(0).getString("paperActive", "");
      String history = getPreferences(0).getString("paperHistory", "");
      if (raw.isEmpty()) {
        positionResult.setText("No open paper position\n" + history);
        return;
      }
      JSONObject o = new JSONObject(raw);
      String mark;
      try {
        mark = String.format(Locale.US, "Snapshot P&L ₹%.2f", paperPnl(o));
      } catch (Exception e) {
        mark = "P&L unavailable: " + e.getMessage();
      }
      positionResult.setText(
          "OPEN PAPER POSITION\nExpiry "
              + o.getString("expiry")
              + "\nUnderlying entry "
              + o.getDouble("entry")
              + "\n"
              + mark
              + "\nPeak on armed snapshots ₹"
              + o.optDouble("peak", 0)
              + "\nBefore costs; not a broker position.\n"
              + history);
    } catch (Exception e) {
      positionResult.setText("Journal read failed");
    }
  }

  void paperClose() {
    try {
      JSONObject position=new JSONObject(getPreferences(0).getString("paperActive",""));
      new AlertDialog.Builder(this).setTitle("Close paper position?")
          .setMessage("Close using fresh bid and ask quotes after checking the exchange session.")
          .setNegativeButton("Cancel",null)
          .setPositiveButton("Close paper trade",(dialog,button)->legacyExecute(position,false,false)).show();
    }catch(Exception error){warn(error);}
  }

  void brokerRead(String endpoint) {
    String t = token.getText().toString(), id = client.getText().toString();
    new Thread(
            () -> {
              HttpURLConnection h = null;
              try {
                h =
                    (HttpURLConnection)
                        new URL("https://api.dhan.co/v2/" + endpoint).openConnection();
                h.setConnectTimeout(15000);
                h.setReadTimeout(15000);
                h.setRequestProperty("access-token", t);
                h.setRequestProperty("client-id", id);
                int code = h.getResponseCode();
                if (code != 200) throw new Exception("HTTP " + code);
                String raw;
                try (Scanner sc = new Scanner(h.getInputStream(), "UTF-8")) {
                  raw = sc.useDelimiter("\\A").next();
                }
                Object parsed = new JSONTokener(raw).nextValue();
                String formatted =
                    parsed instanceof JSONArray
                        ? ((JSONArray) parsed).toString(2)
                        : parsed instanceof JSONObject
                            ? ((JSONObject) parsed).toString(2)
                            : "Unexpected response";
                runOnUiThread(
                    () -> positionResult.setText(endpoint + " • read-only snapshot\n" + formatted));
              } catch (Exception e) {
                runOnUiThread(
                    () -> positionResult.setText("Broker request failed: " + e.getMessage()));
              } finally {
                if (h != null) h.disconnect();
              }
            })
        .start();
  }

  String aiPrompt(String objective, JSONObject request) {
    return "OPTIONEDGE PRO — ADVANCED STRATEGY ANALYSIS AND MANAGEMENT REQUEST\nObjective: "
        + objective
        + "\n"
        + "Analyse supplied market structure, weekly range, OI changes, IV, Greeks, liquidity,"
        + " strategy suitability and alternatives. Identify missing data. Assess entry day/time,"
        + " confirmation, cancellation, overnight holding and expiry. Calculate spot shocks ±0.25,"
        + " 0.5, 0.75, 1, 1.5, 2, 3 percent; IV shocks ±2, 5, 10 percentage points; time"
        + " progression through expiry where model inputs permit. Label calculations versus"
        + " estimates. Compare hold, close, reduce, hedge, shift strikes, restructure and roll for"
        + " each material branch. Cover P01-P16 slow/strong up/down, narrow/wide range,"
        + " breakout/breakdown, false breakouts, reversals, gaps, whipsaw and extreme moves;"
        + " R01-R12 early/moderate/severe loss, risk limit, recovery, breakeven,"
        + " early/moderate/high profit, drawdown, target, no feasible recovery; V01-V08 IV"
        + " expansion/contraction/crush, VIX, skew and events; T01-T06 morning, afternoon,"
        + " overnight, pre-expiry, expiry and roll; E01-E06 margin, stale data, liquidity,"
        + " execution failure, risk limit and conflicts. Each branch: measurable trigger,"
        + " confirmation, timing, exact verified contracts and quantities, alternatives, costs,"
        + " cumulative P&L, remaining risk, revised payoff, next trigger and exit. Never reset"
        + " cumulative loss on rolls. No invented quotes, margin, probabilities or simulation"
        + " results. Return ONE JSON object with protocol OptionEdge/1.0, snapshotId echoed"
        + " exactly, suitability, missingData, entryConditions, scenarios (array of objects),"
        + " adjustments (array), exitRules, riskLimits, and optional paperExit"
        + " {maxLoss,targetProfit} positive INR numbers before costs. For trailing protection"
        + " optionally include both activation and drawdown inside paperExit, with 0 < drawdown <"
        + " activation <= targetProfit. Unverified actions require manual approval. Only paper full"
        + " exit rules are currently supported by the app; all other rules advisory.\n"
        + "SNAPSHOT:\n"
        + request.toString();
  }

  void pasteManagement() {
    EditText e = new EditText(this);
    e.setMinLines(6);
    e.setGravity(Gravity.TOP);
    new AlertDialog.Builder(this)
        .setTitle("Input AI analysis")
        .setView(e)
        .setPositiveButton(
            "Import",
            (d, w) -> {
              try {
                Book.check(e.length() <= 24000, "Plan exceeds 24,000 characters");
                JSONObject p = new JSONObject(e.getText().toString());
                getPreferences(0).edit().putString("unvalidatedAiDraft", p.toString()).apply();
                if (p.has("management") || p.has("protocol")) deployApprovedPaper();
                else reviewManagement();
              } catch (Exception ex) {
                Toast.makeText(this, "Valid JSON required", Toast.LENGTH_LONG).show();
              }
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void reviewManagement() {
    try {
      JSONObject p = new JSONObject(getPreferences(0).getString("unvalidatedAiDraft", ""));
      StringBuilder report = new StringBuilder();
      for (String key :
          new String[] {
            "suitability",
            "missingData",
            "entryConditions",
            "scenarios",
            "adjustments",
            "exitRules",
            "riskLimits",
            "paperExit"
          }) {
        report.append(key.toUpperCase(Locale.US)).append("\n");
        Object value = p.opt(key);
        report
            .append(
                value == null
                    ? "Not supplied"
                    : value instanceof JSONObject
                        ? ((JSONObject) value).toString(2)
                        : value instanceof JSONArray
                            ? ((JSONArray) value).toString(2)
                            : value.toString())
            .append("\n\n");
      }
      TextView t = new TextView(this);
      t.setText(report.toString());
      t.setTextIsSelectable(true);
      t.setPadding(dp(16), dp(12), dp(16), dp(12));
      ScrollView scroll = new ScrollView(this);
      scroll.addView(t);
      new AlertDialog.Builder(this)
          .setTitle("Complete plan • unvalidated")
          .setView(scroll)
          .setPositiveButton("Close", null)
          .show();
    } catch (Exception e) {
      Toast.makeText(this, "Import AI JSON first", Toast.LENGTH_LONG).show();
    }
  }

  // MANAGEMENT
  EditText cap, fee;
  PositionPanel positions;
  Ledger ledger;

  void warn(Exception ex) {
    Toast.makeText(this, ex.getMessage() == null ? "Invalid input" : ex.getMessage(), Toast.LENGTH_LONG).show();
  }

  JSONObject editor() throws Exception {
    JSONArray a = new JSONArray();
    for (double[] l : legs)
      a.put(
          new JSONObject()
              .put("strike", l[0])
              .put("premium", l[1])
              .put("quantity", l[2])
              .put("type", l[3] == 0 ? "CE" : "PE")
              .put("side", l[4] > 0 ? "BUY" : "SELL"));
    Book.validate(a, true);
    JSONObject data = new JSONObject();
    if (chain != null && chainExpiry.equals(expiry.getText().toString()))
      data.put("structure", Scenario.structure(chain, n(spot))).put("chainFetchedAt", chainFetched);
    return data.put("legs", a).put("spot", n(spot)).put("expiry", expiry.getText().toString());
  }

  void lab(JSONObject basket) {
    LinearLayout old = root;
    root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(bg);
    root.setPadding(32, 20, 32, 20);
    EditText iv = field("ATM IV (%)", "18"),
        days = field("Remaining days", "7"),
        skew = field("Volatility skew per unit moneyness", "-0.2");
    LinearLayout form = root;
    root = old;
    new AlertDialog.Builder(this)
        .setTitle("Stress test • NIFTY")
        .setView(form)
        .setPositiveButton(
            "Calculate",
            (d, w) -> {
              try {
                String result =
                    Scenario.compare(
                        basket == null ? editor() : basket, n(iv) / 100, n(days), n(skew));
                new AlertDialog.Builder(this)
                    .setTitle("Scenario comparison")
                    .setMessage(
                        result
                            + "\nBlack–Scholes • 6.5% rate. Roll assumes latest snapshot prices.")
                    .setPositiveButton("Done", null)
                    .show();
              } catch (Exception e) {
                warn(e);
              }
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void requestPlan(JSONObject basket) {
    try {
      JSONObject req;
      if (basket == null) {
        req =
            editor()
                .put("version", 0)
                .put("snapshotSource", "BUILDER_DRAFT")
                .put("id", UUID.randomUUID().toString())
                .put("maxCumulativeLoss", n(cap))
                .put("fee", n(fee));
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setLenient(false);
        f.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
        double scenarioSpot = Math.max(1, n(spot) + workspaceMove);
        req.put("payoffScenario", new JSONObject().put("spot", scenarioSpot)
            .put("ivPercent", chartIv * 100).put("selectedDte", chartDays)
            .put("modelPnlBeforeCosts", theoretical(scenarioSpot))
            .put("expiryPnlBeforeCosts", payoff(scenarioSpot)));
        String date = req.getString("expiry");
        Book.check(
            f.format(f.parse(date)).equals(date)
                && f.parse(date).getTime() + 55800000L > System.currentTimeMillis(),
            "Enter a future expiry on Home");
        Book.positive(req, "maxCumulativeLoss");
        Book.positive(req, "spot");
        Book.check(n(fee) >= 0, "Check costs");
      } else {
        req = ledger.read(basket.getString("id"));
        PaperReview review=new PaperReview(req,System.currentTimeMillis(),
            LocalSession.policy(this));
        req.put("reviewReason",review.reason.isEmpty()?"Manual review":review.reason)
            .put("lastApproval",review.reviewed).put("nextReview",review.due)
            .put("staleMark",review.stale);
        req.remove("versions");
        req.remove("performance");
        req.remove("dailyMarks");
        req.remove("reviewHistory");
        Book.check("OPEN".equals(req.getString("status")), "Basket has closed");
        // Feed constructs quotes from selected market fields only. No account/session payload.
        req.put("snapshotSource", "PAPER_LEDGER");
        if (req.has("net")) {
          double open = Book.sum(req.getDouble("net"), -req.getDouble("realized"),
              req.getDouble("costs"), Book.times(req.getDouble("fee"), req.getJSONArray("legs").length()));
          req.put("unrealizedGross", open);
        }
      }
      req.put("unavailable", new JSONArray().put("verified margin").put("verified lot and tick")
          .put("broker fills").put("exchange calendar"));
      req.put("protocol", "OptionEdge/2.0")
          .put("requestId", UUID.randomUUID().toString())
          .put("snapshotId", UUID.randomUUID().toString())
          .put("asOf", System.currentTimeMillis())
          .put("symbol", "NIFTY");
      Book.check(req.toString().length() < 120000, "Archive too large to share");
      android.content.SharedPreferences.Editor cleanup = getPreferences(0).edit();
      for (String k : getPreferences(0).getAll().keySet())
        if (k.startsWith("request-")) {
          JSONObject prior = new JSONObject(getPreferences(0).getString(k, "{}"));
          if (System.currentTimeMillis() - prior.optLong("asOf") > 1800000
              || req.getString("id").equals(prior.optString("id"))) cleanup.remove(k);
        }
      cleanup.putString("request-" + req.getString("snapshotId"), req.toString()).apply();
      String prompt =
          "Assess suitability, entry timing, alternatives, weekly range, next trigger and expiry."
              + " Compare holding, closing, reducing, hedging and rolling with cumulative costs."
              + " In narrative arrays use applicable IDs from this advisory catalog. Identify gaps."
              + " " + Catalog.REFERENCE
              + " Do not invent prices, margin or probabilities. Label assumptions."
              + " Return only JSON. Echo protocol, requestId, snapshotId. Use kind STRATEGY_MANAGEMENT,"
              + " strategyId equal to id, unique string planId, version incremented by one,"
              + " createdAt equal to asOf and future expiresAt (UTC epoch milliseconds),"
              + " nonempty objective and rationale strings, fallback PAUSE, arrays of strings"
              + " assumptions, missingData, entryConditions, scenarios, adjustments, exitRules,"
              + " plus top-level rules and riskLimits. No extra fields. riskLimits contains positive"
              + " maxLoss and targetProfit (INR net), optional activation and drawdown (0 <"
              + " drawdown < activation <= targetProfit), optional locks array of increasing"
              + " {at,protect} net INR levels (0 < protect < at < targetProfit), and a separate top-level rules"
              + " array. Do not widen current loss. Each ordered one-use rule is"
              + " {when,level,maxDebit,legs}. when is spotAbove, spotBelow, netAbove or netBelow,"
              + " inclusive. maxDebit is signed INR new premium value minus old at market,"
              + " excluding fees. legs is the entire replacement using strike, type CE/PE, side"
              + " BUY/SELL, quantity in units, no premium. Never increase gross units or leave calls uncovered. Use empty"
              + " rules for exits only. Only rules and riskLimits affect decisions.\n"
              + " Read the request field in this attachment.";
      StrategyShare.send(this, new JSONObject().put("instructions", prompt).put("request", req));
    } catch (Exception e) {
      warn(e);
    }
  }

  void deployApprovedPaper() {
    try {
      AiReviewRepository.Review saved=aiReviews.selected();
      if(saved!=null && saved.request.optInt("version")==0){displayAiReview(saved);return;}
      JSONObject p = new JSONObject(getPreferences(0).getString("unvalidatedAiDraft", ""));
      String key = "request-" + p.getString("snapshotId");
      String raw = getPreferences(0).getString(key, "");
      Book.check(!raw.isEmpty(), "Export a V9 request and import its matching response");
      JSONObject req = new JSONObject(raw);
      if (Arrays.asList("AI_RESEARCH_DRAFT", "BUILDER_DRAFT").contains(req.optString("snapshotSource")))
        StrategyResearch.unchanged(req, editor(), n(cap), n(fee));
      JSONObject preview = ledger.approve(req, p, false);
      new BuilderPlanScreen(this,req,p,preview,()->commitReviewedPlan(req,p,key)).show();
    } catch (Exception e) {
      warn(e);
    }
  }

  void commitReviewedPlan(JSONObject request, JSONObject response, String key) {
    try {
      if(Arrays.asList("AI_RESEARCH_DRAFT","BUILDER_DRAFT").contains(request.optString("snapshotSource")))
        StrategyResearch.unchanged(request,editor(),n(cap),n(fee));
      if(request.optInt("version")==0){
        MarketExecution.guard(this).requireSession(request,null,"PAPER","ENTRY",MarketExecution.stopped(this));
        JSONObject candidate=ledger.approve(request,response,false);
        String c=client.getText().toString(), t=token.getText().toString();
        new Thread(()->{
          try{
            JSONObject quotes=Feed.load(c,t,request.getString("expiry"),Collections.singletonList(candidate));
            ledger.deploy(request,response,quotes);
            runOnUiThread(()->finishPaperApproval(request,key));
          }catch(Exception error){runOnUiThread(()->warn(error));}
        },"paper-entry-quotes").start();
        return;
      }
      ledger.approve(request,response,true);
      finishPaperApproval(request,key);
    } catch(Exception error){warn(error);}
  }

  private void finishPaperApproval(JSONObject request,String key){
    try{
      aiReviews.complete(request.getString("id"));
      getPreferences(0).edit().remove(key).apply();
      show(7);
      if(LocalSession.enabled(this) && !Monitor.running) restoreSession();
    } catch(Exception error){ warn(error); }
  }

  void startMonitoring(){
    if(client.length()==0 || token.length()==0)show(3);
    else connect();
  }

  void emergencyStop(){
    MarketExecution.stop(this,true);
    Orders.Dhan broker=sandboxBroker;
    JSONArray owned=sandboxOwned;
    if(broker!=null&&owned!=null)new Thread(()->{
      try{broker.cancelOutstanding(owned);}
      catch(Exception error){runOnUiThread(()->warn(new Exception("Sandbox cancellation could not be verified")));}
    },"sandbox-cancel").start();
    try{
      getPreferences(0).edit().remove("armedExitPlan").apply();
      LocalSession.disable(this);
      stopService(new android.content.Intent(this, Monitor.class));
      fetchSequence++;
      ledger.pauseAll();
      render();
      Toast.makeText(this,"Monitoring stopped · open paper baskets paused",Toast.LENGTH_LONG).show();
    }catch(Exception e){warn(e);}
  }

  void render(){
    if(positions!=null)positions.refresh();
  }

  void rehearse(JSONObject basket) {
    LinearLayout old = root;
    root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(bg);
    root.setPadding(dp(12), dp(8), dp(12), dp(8));
    EditText account = field("Sandbox client ID", ""), secret = field("Sandbox token only", "");
    secret.setInputType(129);
    secret.setSaveEnabled(false);
    LinearLayout fields = root;
    root = old;
    new AlertDialog.Builder(this)
        .setTitle("Dhan sandbox • isolated test")
        .setView(fields)
        .setNegativeButton("Cancel", null)
        .setPositiveButton(
            "Preview",
            (dialog, which) -> {
              try {
                String id = account.getText().toString().trim(),
                    key = secret.getText().toString().trim();
                Book.check(
                    !key.isEmpty() && !key.equals(token.getText().toString().trim()),
                    "Use a separate sandbox token");
                JSONArray batch = Orders.batch(basket, id);
                new AlertDialog.Builder(this)
                    .setTitle("Sandbox orders only")
                    .setMessage(
                        "Rehearse this basket at entry limits. Each tap reconciles prior orders and"
                            + " submits at most one new test order. This does not close existing"
                            + " sandbox positions or affect paper trades.\n"
                            + batch.toString(2))
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton(
                        "Advance sandbox",
                        (d, w) -> {
                          String clientId=client.getText().toString(), accessToken=token.getText().toString();
                            new Thread(
                                    () -> {
                                      try {
                                        JSONObject current = ledger.read(basket.getString("id"));
                                        Book.check(
                                            !current.optBoolean("paused")
                                                && Orders.batch(current, id)
                                                    .toString()
                                                    .equals(batch.toString()),
                                            "Paused or changed basket");
                                        ExecutionGuard guard=MarketExecution.guard(this);
                                        guard.requireSession(current,null,"SANDBOX","REHEARSE",MarketExecution.stopped(this));
                                        JSONObject fresh=Feed.load(clientId,accessToken,current.getString("expiry"),
                                            Collections.singletonList(current));
                                        Orders.Dhan broker=new Orders.Dhan(key,(order,margin)->{
                                          JSONObject latest=ledger.read(current.getString("id"));
                                          boolean unchanged=latest!=null && !latest.optBoolean("paused")
                                              && Orders.batch(latest,id).toString().equals(batch.toString());
                                          guard.require(current,fresh,current.getJSONArray("legs"),"SANDBOX",
                                              "REHEARSE",MarketExecution.stopped(this),unchanged,margin);
                                        });
                                        sandboxOwned=batch;
                                        sandboxBroker=broker;
                                        String result=Orders.progress(batch,ledger,broker);
                                        if(MarketExecution.stopped(this))broker.cancelOutstanding(batch);
                                        runOnUiThread(
                                            () ->
                                                new AlertDialog.Builder(this)
                                                    .setTitle("Dhan sandbox")
                                                    .setMessage(result)
                                                    .setPositiveButton("Done", null)
                                                    .show());
                                      } catch (Exception e) {
                                        runOnUiThread(() -> warn(e));
                                      }
                                    })
                                .start();})
                    .show();
              } catch (Exception e) {
                warn(e);
              }
            })
        .show();
  }

  void closeBasket(JSONObject s) {
    String c = client.getText().toString(), t = token.getText().toString();
    new Thread(
            () -> {
              try {
                MarketExecution.guard(this).requireSession(s,null,"PAPER","MANUAL_CLOSE",false);
                ledger.tick(
                    s, Feed.load(c, t, s.getString("expiry"), Collections.singletonList(s)), true);
                runOnUiThread(this::render);
              } catch (Exception e) {
                runOnUiThread(() -> warn(e));
              }
            })
        .start();
  }

  private void connect(){
    try{
      String c=client.getText().toString().trim(),t=token.getText().toString().trim();
      LocalSession.save(this,c,t);
      MarketExecution.stop(this,false);
      client.setText(c);token.setText(t);
      if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED)
        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},9);
      startLocal(true);
      show(0);
    }catch(Exception ex){warn(ex);}
  }
  private void startLocal(boolean renew){
    Monitor.requested=expiry.getText().toString();
    android.content.Intent i=new android.content.Intent(this,Monitor.class);
    if(renew)i.setAction("RENEW");
    if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);
  }
  private void restoreSession(){
    if(!LocalSession.enabled(this))return;
    try{
      JSONArray saved=LocalSession.read(this);
      if(client.length()==0 && token.length()==0){
        client.setText(saved.getString(0));token.setText(saved.getString(1));
      }
      if(!Monitor.running)startLocal(false);
    }catch(Exception e){warn(new Exception("Cannot resume local monitoring. Reconnect Dhan."));}
  }

  private long indexRequest;
  private void syncHome(){
    Monitor.Quote q=Monitor.latest;
    if(!Monitor.running || q==null || q.time<=chainFetched || !LocalSession.enabled(this))return;
    try{
      String current=expiry.getText().toString();
      if(current.isEmpty() && legs.isEmpty())expiry.setText(q.expiry);
      if(!q.expiry.equals(expiry.getText().toString()))return;
      JSONObject oc=q.data.getJSONObject("oc");
      OptionSnapshot snapshot=new OptionSnapshot(oc,q.data.getDouble("last_price"),q.expiry,q.time);
      JSONObject packet=MarketResearch.market(snapshot,oc);
      chain=oc;chainExpiry=q.expiry;chainFetched=q.time;
      if(legs.isEmpty()&&!spot.hasFocus())spot.setText(q.data.optString("last_price"));
      home.update(snapshot);analysis.update(snapshot,packet);
      if(System.currentTimeMillis()-indexRequest>30000){
        indexRequest=System.currentTimeMillis();
        new Thread(()->{
          try{
            JSONArray auth=LocalSession.read(this);
            JSONObject idx=MarketResearch.indexes((path,body)->Feed.post(auth.getString(0),auth.getString(1),path,body),System.currentTimeMillis());
            runOnUiThread(()->{if(!isDestroyed() && Monitor.running){home.indexes(idx);analysis.indexes(idx);}});
          }catch(Exception ignored){}
        }).start();
      }
    }catch(Exception ex){status.setText("Snapshot unavailable");}
  }

  final Runnable redraw =
      new Runnable() {
        public void run() {
          LocalFiles.daily(MainActivity.this,false);
          updateHeader();
          MarketExecution.refresh(false);
          if(active==1)renderMarketStatus();
          if (active == 0) {syncHome();home.tick();}
          TvInbox.poll(MainActivity.this); if(active==6)signals.tick();
          if (active == 4) analysis.tick();
          if (active == 7) render();
          shell.postDelayed(this, 2000);
        }
      };

  protected void onResume() {
    super.onResume();
    MarketExecution.refresh(true);
    restoreSession();
    getPreferences(0).edit().remove("aiHandoffPending").apply();
    LocalFiles.worker.execute(()->LocalFiles.prune(getApplicationContext()));
    shell.post(redraw);
  }

  @Override
  protected void onSaveInstanceState(Bundle state) {
    state.putInt("activeScreen",active);
    saveWorkingDraft();
    super.onSaveInstanceState(state);
  }

  protected void onPause() {
    saveWorkingDraft();
    shell.removeCallbacks(redraw);
    super.onPause();
  }

  void pickAiFile() {
    pickAiFile("");
  }

  void pickAiFile(String basketId) {
    getPreferences(0).edit().putString("pendingReviewBasket", basketId).apply();
    android.content.Intent i =
        new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
    i.addCategory(android.content.Intent.CATEGORY_OPENABLE);
    i.setType("*/*");
    i.putExtra(
        android.content.Intent.EXTRA_MIME_TYPES,
        new String[] {
          "application/json",
          "text/plain",
          "text/markdown",
          "application/pdf",
          "application/octet-stream"
        });
    startActivityForResult(i, 7301);
  }

  @Override
  protected void onActivityResult(int request, int result, android.content.Intent data) {
    super.onActivityResult(request, result, data);
    if(request==7414){
      if(result==RESULT_OK && data!=null && data.getData()!=null)signals.pairFile(data.getData());
      return;
    }
    if(request==8700 || request==8701){
      if(result==RESULT_OK && data!=null && data.getData()!=null)LocalFiles.export(this,request,data.getData());
      return;
    }
    if(request>=8600 && request<=8604){
      if(result==RESULT_OK && data!=null && data.getData()!=null){
        if(pendingReport!=null)pendingReport.save(request-8600,data.getData());
        else warn(new Exception("Reopen Performance and select your report again"));
      }
      pendingReport=null;return;
    }
    if(request>=8500 && request<=8503 && result==RESULT_OK && data!=null && data.getData()!=null){Performance.file(this,request-8500,data.getData());return;}
    if ((request == 8101 || request == 8102) && result == RESULT_OK && data != null && data.getData() != null) {
      analysis.file(request, data.getData());
      return;
    }
    if (request != 7301) return;
    String basketId=getPreferences(0).getString("pendingReviewBasket","");
    getPreferences(0).edit().remove("pendingReviewBasket").apply();
    if (result != RESULT_OK || data == null || data.getData() == null) return;
    importAiFile(data.getData(),basketId);
  }

  void importAiFile(android.net.Uri uri) { importAiFile(uri,""); }

  void importAiFile(android.net.Uri uri,String basketId) { importAiFile(uri,basketId,false); }

  void importAiFile(android.net.Uri uri,String basketId,boolean sharedReply) {
    try {
      java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
      try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
        if (in == null) throw new Exception("Cannot open file");
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) {
          if (out.size() + n > 5000000) throw new Exception("File exceeds 5 MB");
          out.write(buf, 0, n);
        }
      }
      byte[] bytes = out.toByteArray();
      boolean pdf=bytes.length>=5 && "%PDF-".equals(new String(bytes,0,5,java.nio.charset.StandardCharsets.US_ASCII));
      if(!pdf || sharedReply || !basketId.isEmpty()){
        Book.check(!pdf,"Select the JSON plan or a text file containing the plan");
        Book.check(bytes.length<=96000,"Plan file exceeds 96 KB");
        importAiReply(new String(bytes,java.nio.charset.StandardCharsets.UTF_8),basketId);
        return;
      }
      String name = "analysis-" + System.currentTimeMillis() + (pdf ? ".pdf" : ".txt");
      try (java.io.FileOutputStream file = openFileOutput(name, MODE_PRIVATE)) {
        file.write(bytes);
      }
      getPreferences(0).edit().putString("latestAiReport", name).apply();
      Toast.makeText(this, "Analysis saved locally; execution disabled", Toast.LENGTH_LONG).show();
      viewAiReport();
    } catch (Exception e) {
      Toast.makeText(this, "Import failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
    }
  }

  void viewAiReport() {
    try {
      String name = getPreferences(0).getString("latestAiReport", "");
      if (name.isEmpty()) throw new Exception("No report uploaded");
      java.io.File file = new java.io.File(getFilesDir(), name);
      if (name.endsWith(".pdf")) {
        android.os.ParcelFileDescriptor fd =
            android.os.ParcelFileDescriptor.open(
                file, android.os.ParcelFileDescriptor.MODE_READ_ONLY);
        android.graphics.pdf.PdfRenderer renderer = new android.graphics.pdf.PdfRenderer(fd);
        LinearLayout pages = new LinearLayout(this);
        pages.setOrientation(LinearLayout.VERTICAL);
        int count = Math.min(renderer.getPageCount(), 20);
        for (int i = 0; i < count; i++) {
          try (android.graphics.pdf.PdfRenderer.Page page = renderer.openPage(i)) {
            int w = 720, h = Math.min(1800, Math.max(1, w * page.getHeight() / page.getWidth()));
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(Color.WHITE);
            page.render(
                bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            ImageView image = new ImageView(this);
            image.setImageBitmap(bmp);
            image.setAdjustViewBounds(true);
            pages.addView(image);
          }
        }
        renderer.close();
        ScrollView scroll = new ScrollView(this);
        scroll.addView(pages);
        new AlertDialog.Builder(this)
            .setTitle("PDF report • first " + count + " pages")
            .setView(scroll)
            .setPositiveButton("Close", null)
            .show();
      } else {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
          byte[] b = new byte[8192];
          int n;
          while ((n = in.read(b)) != -1) out.write(b, 0, n);
        }
        String raw = new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        new AlertDialog.Builder(this)
            .setTitle("Imported report • unvalidated")
            .setMessage(raw.substring(0, Math.min(raw.length(), 50000)))
            .setPositiveButton("Close", null)
            .show();
      }
    } catch (Exception e) {
      Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
    }
  }

  void aiExchange() {
    aiExchange("ADJUSTMENT");
  }

  void aiExchange(String objective) {
    try {
      JSONObject request = new JSONObject();
      request.put("protocol", "OptionEdge/1.0");
      request.put("objective", objective);
      request.put("snapshotId", java.util.UUID.randomUUID().toString());
      request.put("asOf", System.currentTimeMillis());
      request.put("symbol", "NIFTY");
      request.put("expiry", expiry.getText().toString());
      request.put("spot", n(spot));
      JSONArray a = new JSONArray();
      for (double[] l : legs) {
        JSONObject j = new JSONObject();
        j.put("strike", l[0]);
        j.put("premium", l[1]);
        j.put("quantity", l[2]);
        j.put("type", l[3] == 0 ? "CE" : "PE");
        j.put("side", l[4] > 0 ? "BUY" : "SELL");
        a.put(j);
      }
      request.put("legs", a);
      request.put(
          "chain", chainExpiry.equals(expiry.getText().toString()) ? chain : JSONObject.NULL);
      request.put("dataStatus", "Manual or last retrieved snapshot; not streaming");
      LinearLayout form = new LinearLayout(this);
      form.setOrientation(LinearLayout.VERTICAL);
      EditText risk = new EditText(this);
      risk.setHint("Maximum cumulative loss INR");
      risk.setInputType(8194);
      form.addView(risk);
      TextView info = new TextView(this);
      info.setText(
          "Copy the strategy snapshot to your external AI app, then paste its JSON response below."
              + " No automatic execution.");
      form.addView(info);
      EditText response = new EditText(this);
      response.setHint("Paste external AI JSON plan");
      response.setMinLines(4);
      form.addView(response);
      Button share = new Button(this);
      share.setText("Share request with AI app");
      form.addView(share);
      share.setOnClickListener(
          v -> {
            try {
              double limit = n(risk);
              if (!ManagementRisk.finite(limit) || limit <= 0 || legs.isEmpty())
                throw new Exception();
              request.put("maxCumulativeLoss", limit);
              getPreferences(0).edit().putString("lastAiRequest", request.toString()).apply();
              android.content.Intent send =
                  new android.content.Intent(android.content.Intent.ACTION_SEND);
              send.setType("text/plain");
              send.putExtra(android.content.Intent.EXTRA_TEXT, aiPrompt(objective, request));
              startActivity(android.content.Intent.createChooser(send, "Share strategy with AI"));
            } catch (Exception ex) {
              Toast.makeText(this, "Add legs and valid risk limit", Toast.LENGTH_SHORT).show();
            }
          });
      Button upload = new Button(this);
      upload.setText("Upload analysis file");
      form.addView(upload);
      upload.setOnClickListener(v -> pickAiFile());
      AlertDialog d =
          new AlertDialog.Builder(this)
              .setTitle("AI • " + objective)
              .setView(form)
              .setNeutralButton("Copy request", null)
              .setPositiveButton("Save draft", null)
              .setNegativeButton("Close", null)
              .create();
      d.show();
      d.getButton(-3)
          .setOnClickListener(
              v -> {
                try {
                  double limit = n(risk);
                  if (!ManagementRisk.finite(limit) || limit <= 0 || legs.isEmpty())
                    throw new Exception();
                  request.put("maxCumulativeLoss", limit);
                  getPreferences(0).edit().putString("lastAiRequest", request.toString()).apply();
                  String prompt = aiPrompt(objective, request);
                  ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                      .setPrimaryClip(android.content.ClipData.newPlainText("AI request", prompt));
                  Toast.makeText(this, "Request copied", Toast.LENGTH_SHORT).show();
                } catch (Exception ex) {
                  Toast.makeText(this, "Add legs and valid risk limit", Toast.LENGTH_SHORT).show();
                }
              });
      d.getButton(-1)
          .setOnClickListener(
              v -> {
                try {
                  JSONObject plan = new JSONObject(response.getText().toString());
                  getPreferences(0).edit().putString("unvalidatedAiDraft", plan.toString()).apply();
                  Toast.makeText(this, "Saved unvalidated draft; execution disabled", Toast.LENGTH_LONG).show();
                  d.dismiss();
                } catch (Exception ex) {
                  response.setError("Valid JSON object required");
                }
              });
    } catch (Exception ex) {
      Toast.makeText(this, "Invalid strategy inputs", Toast.LENGTH_SHORT).show();
    }
  }

  void scenarioMatrix() {
    try {
      double x = n(spot);
      if (!ManagementRisk.finite(x) || x <= 0 || legs.isEmpty()) throw new Exception();
      StringBuilder b = new StringBuilder("Expiry P&L before costs\n");
      for (int m : new int[] {-1000, -500, -300, -100, 0, 100, 300, 500, 1000})
        b.append(String.format(Locale.US, "%+d pts   INR %.2f\n", m, payoff(Math.max(0, x + m))));
      new AlertDialog.Builder(this)
          .setTitle("Scenario matrix")
          .setMessage(b.toString())
          .setPositiveButton("OK", null)
          .show();
    } catch (Exception ex) {
      Toast.makeText(this, "Add legs and valid spot", Toast.LENGTH_SHORT).show();
    }
  }

  void scenario() {
    EditText e = new EditText(this);
    e.setInputType(8194);
    e.setText(spot.getText());
    new AlertDialog.Builder(this)
        .setTitle("Expiry scenario: NIFTY spot")
        .setView(e)
        .setPositiveButton(
            "Calculate",
            (d, w) -> {
              try {
                double x = n(e);
                if (!ManagementRisk.finite(x) || x < 0) throw new Exception();
                new AlertDialog.Builder(this)
                    .setMessage(
                        String.format(Locale.US, "Expiry P&L: INR %.2f (before costs)", payoff(x)))
                    .setPositiveButton("OK", null)
                    .show();
              } catch (Exception ex) {
                Toast.makeText(this, "Invalid spot", Toast.LENGTH_SHORT).show();
              }
            })
        .setNegativeButton("Cancel", null)
        .show();
  }

  void editLeg() {
    String[] names = new String[legs.size()];
    for (int i = 0; i < names.length; i++) {
      double[] l = legs.get(i);
      names[i] = (l[4] > 0 ? "BUY " : "SELL ") + l[0] + (l[3] == 0 ? " CE" : " PE");
    }
    new AlertDialog.Builder(this)
        .setTitle("Select leg")
        .setItems(
            names,
            (d, i) ->
                new AlertDialog.Builder(this)
                    .setItems(
                        new String[] {"Edit", "Remove"},
                        (a, j) -> {
                          if (j == 1) {
                            legs.remove(i);
                            editing = -1;
                            refresh();
                          } else {
                            double[] l = legs.get(i);
                            editing = i;
                            strike.setText("" + l[0]);
                            premium.setText("" + l[1]);
                            qty.setText("" + l[2]);
                            type.setSelection((int) l[3]);
                            side.setSelection(l[4] > 0 ? 0 : 1);
                            output.setText(
                                "Editing leg "
                                    + (i + 1)
                                    + ": change fields and tap Add leg to replace.");
                          }
                        })
                    .show())
        .show();
  }

  void saveWorkingDraft() {
    try {
      JSONArray entries=new JSONArray();
      for(double[] leg:legs){
        JSONArray entry=new JSONArray();
        for(double value:leg)entry.put(value);
        entries.put(entry);
      }
      JSONObject draft=new JSONObject().put("legs",entries)
          .put("expiry",expiry.getText().toString()).put("spot",spot.getText().toString())
          .put("budget",cap.getText().toString()).put("fee",fee.getText().toString())
          .put("strategy",strategyChoice.getText().toString()).put("stage",builderStage)
          .put("chartDays",chartDays).put("chartIv",chartIv)
          .put("chartWidth",chartWidth).put("spotShift",workspaceMove);
      getPreferences(0).edit().putString("workingBuilderDraft",draft.toString()).apply();
    }catch(Exception error){android.util.Log.w("OptionEdge","Could not save working draft");}
  }

  void restoreWorkingDraft() {
    String raw=getPreferences(0).getString("workingBuilderDraft","");
    if(raw.isEmpty())return;
    try {
      JSONObject draft=new JSONObject(raw);
      JSONArray entries=draft.getJSONArray("legs");
      ArrayList<double[]> restored=new ArrayList<>();
      for(int i=0;i<entries.length();i++){
        JSONArray entry=entries.getJSONArray(i);
        double[] leg=new double[5];
        for(int j=0;j<leg.length;j++)leg[j]=entry.getDouble(j);
        restored.add(leg);
      }
      legs=restored;
      expiry.setText(draft.getString("expiry"));
      spot.setText(draft.getString("spot"));
      cap.setText(draft.getString("budget"));
      fee.setText(draft.getString("fee"));
      strategyChoice.setText(draft.getString("strategy"));
      chartDays=draft.optDouble("chartDays",chartDays);
      chartIv=draft.optDouble("chartIv",chartIv);
      chartWidth=draft.optDouble("chartWidth",chartWidth);
      workspaceMove=draft.optInt("spotShift");
      int stage=draft.optInt("stage");
      if(stage==1)payoffTab.performClick();
      if(stage==2)aiPlanTab.performClick();
    }catch(Exception error){android.util.Log.w("OptionEdge","Could not restore working draft");}
  }

  void rememberAiHandoff() {
    saveWorkingDraft();
    getPreferences(0).edit().putBoolean("aiHandoffPending",true).putInt("handoffScreen",active).apply();
  }

  void save() {
    try {
      JSONArray a = new JSONArray();
      for (double[] l : legs) {
        JSONArray row = new JSONArray();
        for (double x : l) row.put(x);
        a.put(row);
      }
      getPreferences(0)
          .edit()
          .putString("legs", a.toString())
          .putString("expiry", expiry.getText().toString())
          .apply();
      Toast.makeText(this, "Strategy saved", Toast.LENGTH_SHORT).show();
    } catch (Exception e) {
      output.setText("Save failed");
    }
  }

  void restore() {
    try {
      JSONArray a = new JSONArray(getPreferences(0).getString("legs", "[]"));
      legs.clear();
      editing = -1;
      for (int i = 0; i < a.length(); i++) {
        double[] l = new double[5];
        for (int j = 0; j < 5; j++) l[j] = a.getJSONArray(i).getDouble(j);
        legs.add(l);
      }
      expiry.setText(getPreferences(0).getString("expiry", ""));
      refresh();
    } catch (Exception e) {
      output.setText("Restore failed");
    }
  }

  private LinearLayout compactBuilderCard(LinearLayout parent) {
    LinearLayout card=new SignalPanel(this).card(parent);
    card.setPadding(dp(10),dp(8),dp(10),dp(8));
    LinearLayout.LayoutParams layout=(LinearLayout.LayoutParams)card.getLayoutParams();
    layout.setMargins(0,dp(5),0,dp(5));
    card.setLayoutParams(layout);
    return card;
  }

  private TextView tableCell(LinearLayout row,String value,int color,int height) {
    TextView cell=new TextView(this);
    cell.setText(value);
    cell.setTextSize(12);
    cell.setTextColor(color);
    cell.setGravity(Gravity.CENTER);
    row.addView(cell,new LinearLayout.LayoutParams(0,dp(height),1));
    return cell;
  }

  void strategyCards() {
    strategyChoice = new SignalPanel(this).button(root, "Strategy  •  Custom ▾", this::templates);
  }

  void drawBuilderChain() {
    if (builderChain == null) return;
    builderExpiry.setText(expiry.length()==0?"Select expiry  ▾":expiry.getText()+"  ▾");
    builderChain.removeAllViews();
    SignalPanel ui = new SignalPanel(this);
    LinearLayout card = compactBuilderCard(builderChain);
    ui.label(card, "Option chain (NIFTY)", 17, ink);
    if (chain == null || !chainExpiry.equals(expiry.getText().toString())) {
      ui.label(card, "Select an expiry to load Dhan quotes.", 14, SignalPanel.SUB);
      return;
    }
    try {
      double underlying = n(spot);
      TreeMap<Double, JSONObject> rows = new TreeMap<>();
      Iterator<String> keys = chain.keys();
      while (keys.hasNext()) {
        String key = keys.next();
        rows.put(Double.parseDouble(key), chain.getJSONObject(key));
      }
      ArrayList<Double> strikes = new ArrayList<>(rows.keySet());
      if (strikes.isEmpty()) return;
      int atm = 0;
      for (int i = 0; i < strikes.size(); i++)
        if (Math.abs(strikes.get(i) - underlying) < Math.abs(strikes.get(atm) - underlying)) atm = i;
      ui.label(card, "Spot "+String.format(Locale.US,"%,.2f",underlying)
          +"   ·   ATM "+String.format(Locale.US,"%,.0f",strikes.get(atm)),12,SignalPanel.SUB);
      LinearLayout header=new LinearLayout(this);
      card.addView(header);
      header.setBackgroundColor(panel);
      for(String key:new String[]{"Put bid","Put ask","Strike","Call bid","Call ask"})
        tableCell(header,key,ink,28);
      int start=Math.max(0,Math.min(atm-2,strikes.size()-5));
      for(int i=start;i<Math.min(strikes.size(),start+5);i++) {
        double k=strikes.get(i);
        JSONObject pe=rows.get(k).optJSONObject("pe"),ce=rows.get(k).optJSONObject("ce");
        LinearLayout row=new LinearLayout(this);
        card.addView(row);
        row.setBackgroundColor(i==atm?0xff13535e:i%2==0?0xff0c1e32:0xff10243a);
        for(int col=0;col<5;col++){
          JSONObject quote=col<2?pe:ce;
          boolean bid=col==0||col==3;
          int option=col<2?1:0;
          String key=bid?"top_bid_price":"top_ask_price";
          String value=col==2?String.format(Locale.US,"%,.0f",k):SignalPanel.fmt(quote,key);
          TextView entry=tableCell(row,value,col==2?ink:col<2?0xffffa39d:0xff83edbb,34);
          if(col==2)entry.setTypeface(null,android.graphics.Typeface.BOLD);
          if(col!=2 && quote!=null)entry.setOnClickListener(v->{
            editing=-1;
            type.setSelection(option);
            side.setSelection(bid?1:0);
            strike.setText(String.valueOf(k));
            premium.setText(quote.optString(key,""));
            openLegEditor();
          });
        }
      }
      TextView full=ui.label(card,"Full chain  ›",13,accent);
      full.setGravity(Gravity.END);
      full.setOnClickListener(v->{show(4);analysis.select(false);});
    } catch (Exception e) {
      ui.label(card, "Quotes unavailable for this expiry.", 14, SignalPanel.SUB);
    }
  }

  String[] concatCalendar(String[] names) {
    String[] options = Arrays.copyOf(names, names.length + 1);
    options[names.length] = "Calendar spread · unavailable";
    return options;
  }

  void templates() {
    templates(null);
  }

  void templates(String chosen) {
    String[] names = {
      "Iron condor",
      "Bull put spread",
      "Bear call spread",
      "Iron fly",
      "Long straddle",
      "Bull call spread",
      "Bear put spread",
      "Short strangle",
      "Long strangle",
      "Call ratio spread",
      "Short straddle"
    };
    android.content.DialogInterface.OnClickListener pick =
        (d, i) -> {
          try {
            if (chain == null || !chainExpiry.equals(expiry.getText().toString()))
              throw new Exception("Fetch option chain for selected expiry first");
            if (!legs.isEmpty())
              throw new Exception("Clear existing legs before applying a template");
            double atm = Math.round(n(spot) / 50) * 50, q = n(qty);
            double[][][] defs = {
              {{-200, 1, 1}, {-100, 1, -1}, {100, 0, -1}, {200, 0, 1}},
              {{-200, 1, 1}, {-100, 1, -1}},
              {{100, 0, -1}, {200, 0, 1}},
              {{-100, 1, 1}, {0, 1, -1}, {0, 0, -1}, {100, 0, 1}},
              {{0, 0, 1}, {0, 1, 1}},
              {{0, 0, 1}, {100, 0, -1}},
              {{0, 1, 1}, {-100, 1, -1}},
              {{-100, 1, -1}, {100, 0, -1}},
              {{-100, 1, 1}, {100, 0, 1}},
              {{0, 0, 1}, {100, 0, -1}, {100, 0, -1}},
              {{0, 0, -1}, {0, 1, -1}}
            };
            ArrayList<double[]> next = new ArrayList<>();
            for (double[] x : defs[i]) {
              double k = atm + x[0];
              JSONObject row = null;
              Iterator<String> it = chain.keys();
              while (it.hasNext()) {
                String key = it.next();
                if (Double.parseDouble(key) == k) {
                  row = chain.getJSONObject(key);
                  break;
                }
              }
              if (row == null) throw new Exception("Strike missing: " + k);
              double p = row.getJSONObject(x[1] == 0 ? "ce" : "pe").getDouble("last_price");
              next.add(new double[] {k, p, q, x[1], x[2]});
            }
            legs = next;
            strategyChoice.setText("Strategy  •  " + names[i] + " ▾");
            editing = -1;
            refresh();
          } catch (Exception e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
          }
        };
    if ("Calendar spread".equalsIgnoreCase(chosen)) {
      warn(new Exception("Calendar spreads require separate expiries per leg."));
      return;
    }
    if (chosen == null) {
      Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);
      LinearLayout overlay=new LinearLayout(this);
      overlay.setOrientation(LinearLayout.VERTICAL);
      overlay.setGravity(Gravity.BOTTOM);
      overlay.setBackgroundColor(0xa0050e20);
      dialog.setContentView(overlay);
      overlay.setOnClickListener(v->dialog.dismiss());

      LinearLayout picker=new LinearLayout(this);
      picker.setOrientation(LinearLayout.VERTICAL);
      picker.setPadding(dp(16),dp(9),dp(16),dp(16));
      android.graphics.drawable.GradientDrawable background=new android.graphics.drawable.GradientDrawable();
      background.setColor(0xff101e32);
      background.setCornerRadii(new float[]{dp(22),dp(22),dp(22),dp(22),0,0,0,0});
      picker.setBackground(background);
      picker.setClickable(true);
      overlay.addView(picker,new LinearLayout.LayoutParams(-1,-2));
      View grip=new View(this);
      android.graphics.drawable.GradientDrawable handle=new android.graphics.drawable.GradientDrawable();
      handle.setColor(0xff64839e);
      handle.setCornerRadius(dp(3));
      grip.setBackground(handle);
      LinearLayout.LayoutParams gripSize=new LinearLayout.LayoutParams(dp(42),dp(4));
      gripSize.gravity=Gravity.CENTER_HORIZONTAL;
      picker.addView(grip,gripSize);

      SignalPanel ui=new SignalPanel(this);
      LinearLayout title=new LinearLayout(this);
      picker.addView(title);
      TextView heading=ui.label(title,"Choose strategy",21,ink);
      heading.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
      TextView close=ui.label(title,"×",22,accent);
      close.setMinWidth(dp(44));
      close.setGravity(Gravity.CENTER);
      close.setContentDescription("Close strategy picker");
      close.setOnClickListener(v->dialog.dismiss());
      EditText search=new EditText(new android.view.ContextThemeWrapper(this,android.R.style.Theme_Material));
      search.setHint("Search templates");
      search.setTextColor(ink);
      search.setHintTextColor(SignalPanel.SUB);
      search.setSingleLine(true);
      picker.addView(search);
      picker.setFocusableInTouchMode(true);
      picker.requestFocus();
      ui.button(picker,"+ Custom strategy",()->{
        if(legs.isEmpty()){
          strategyChoice.setText("Strategy  •  Custom ▾");
          dialog.dismiss();
        } else new AlertDialog.Builder(this).setTitle("Start with no legs?")
            .setNegativeButton("Cancel",null).setPositiveButton("Start custom",(popup,index)->{
              legs.clear();
              editing=-1;
              strategyChoice.setText("Strategy  •  Custom ▾");
              dialog.dismiss();
              refresh();
            }).show();
      });
      ListView list=new ListView(this);
      int maxListHeight=Math.min(dp(450),getResources().getDisplayMetrics().heightPixels/2);
      picker.addView(list,new LinearLayout.LayoutParams(-1,maxListHeight));
      ArrayAdapter<String> adapter = new ArrayAdapter<String>(this,
          android.R.layout.simple_list_item_1,new ArrayList<>(Arrays.asList(concatCalendar(names)))) {
        @Override public View getView(int index,View view,ViewGroup parent){
          TextView row=(TextView)super.getView(index,view,parent);
          String template=getItem(index);
          boolean selected=template!=null && strategyChoice.getText().toString()
              .toLowerCase(Locale.US).contains(template.toLowerCase(Locale.US)+" ▾");
          row.setText(selected?template+"   ✓":template);
          row.setTextColor(selected?accent:ink);
          row.setBackgroundColor(selected?0xff113e50:0xff101e32);
          row.setTextSize(15);
          row.setMinimumHeight(dp(38));
          return row;
        }
      };
      list.setAdapter(adapter);
      list.setOnItemClickListener((parent, row, index, id) -> {
        String selected = adapter.getItem(index);
        dialog.dismiss();
        if (selected != null) templates(selected.startsWith("Calendar") ? "Calendar spread" : selected);
      });
      search.addTextChangedListener(new android.text.TextWatcher() {
        public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
        public void onTextChanged(CharSequence text, int start, int before, int count) {
          adapter.getFilter().filter(text);
        }
        public void afterTextChanged(android.text.Editable text) {}
      });
      dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
      dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
      dialog.show();
      dialog.getWindow().setLayout(-1,-1);
    }
    else
      for (int i = 0; i < names.length; i++)
        if (names[i].equalsIgnoreCase(chosen)) {
          pick.onClick(null, i);
          break;
        }
  }

  class Graph extends View {
    Paint p = new Paint(3);

    Graph() {
      super(MainActivity.this);
      setContentDescription("Payoff chart. Drag to inspect spot or activate to inspect current spot.");
      setClickable(true);
    }

    @Override
    public boolean performClick() {
      super.performClick();
      try {
        if (Double.isNaN(selectedSpot) || selectedSpot <= 0) selectedSpot = n(spot);
        announceForAccessibility("Selected spot " + Math.round(selectedSpot));
        invalidate();
      } catch (Exception ignored) {
      }
      return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
      if (e.getActionMasked() == MotionEvent.ACTION_DOWN)
        getParent().requestDisallowInterceptTouchEvent(true);
      if (e.getActionMasked() == MotionEvent.ACTION_UP
          || e.getActionMasked() == MotionEvent.ACTION_CANCEL)
        getParent().requestDisallowInterceptTouchEvent(false);
      try {
        double center = n(spot), lo = Math.max(0, center * (1 - chartWidth));
        selectedSpot =
            lo + (center * (1 + chartWidth) - lo) * Math.min(1, Math.max(0, e.getX() / getWidth()));
        invalidate();
      } catch (Exception ignored) {
      }
      if (e.getActionMasked() == MotionEvent.ACTION_UP) performClick();
      return true;
    }

    protected void onDraw(Canvas c) {
      super.onDraw(c);
      double center;
      try {
        center = n(spot);
      } catch (Exception e) {
        center = 25000;
      }
      double lo = Math.max(0, center * (1 - chartWidth)), hi = center * (1 + chartWidth);
      if (hi <= lo) return;
      double m = 1;
      for (int i = 0; i <= 100; i++)
        m =
            Math.max(
                m,
                Math.max(
                    Math.abs(payoff(lo + (hi - lo) * i / 100)),
                    Math.abs(theoretical(lo + (hi - lo) * i / 100))));
      float w = getWidth(), h = getHeight();
      p.setStrokeWidth(dp(1));
      p.setColor(0xff25415b);
      for(int tick=1;tick<5;tick++) {
        float gx=w*tick/5, gy=h*tick/5;
        c.drawLine(gx,dp(17),gx,h-dp(15),p);
        c.drawLine(0,gy,w,gy,p);
      }
      p.setColor(ink);
      p.setTextSize(22);
      c.drawLine(0, h / 2, w, h / 2, p);
      c.drawText("0", 4, h / 2 - 5, p);
      c.drawText(String.format(Locale.US, "%.0f", m), 4, 50, p);
      c.drawText(String.format(Locale.US, "%.0f", -m), 4, h - 35, p);
      c.drawText(String.format(Locale.US, "%.0f", lo), 4, h - 5, p);
      c.drawText(String.format(Locale.US, "%.0f", hi), w - 85, h - 5, p);
      p.setColor(accent);
      p.setStrokeWidth(4);
      p.setPathEffect(new DashPathEffect(new float[]{dp(5),dp(3)},0));
      for (int i = 1; i <= 100; i++) {
        p.setColor(payoff(lo+(hi-lo)*i/100)>=0?0xff83edbb:0xffffa39d);
        c.drawLine(
            w * (i - 1) / 100,
            h / 2 - (float) (payoff(lo + (hi - lo) * (i - 1) / 100) / m * h * .45),
            w * i / 100,
            h / 2 - (float) (payoff(lo + (hi - lo) * i / 100) / m * h * .45),
            p);
      }
      p.setPathEffect(null);
      for (int i = 1; i <= 100; i++) {
        p.setColor(theoretical(lo + (hi - lo) * i / 100) >= 0 ? 0xff65ecaa : 0xffff7486);
        c.drawLine(
            w * (i - 1) / 100,
            h / 2 - (float) (theoretical(lo + (hi - lo) * (i - 1) / 100) / m * h * .45),
            w * i / 100,
            h / 2 - (float) (theoretical(lo + (hi - lo) * i / 100) / m * h * .45),
            p);
      }
      p.setColor(ink);
      p.setTextSize(24);
      if (selectedSpot >= lo && selectedSpot <= hi) {
        float x = (float) (w * (selectedSpot - lo) / (hi - lo));
        c.drawLine(x, 38, x, h - 30, p);
        c.drawText(
            String.format(
                Locale.US,
                "%.0f    Expiry ₹%+.0f    Model ₹%+.0f",
                selectedSpot,
                payoff(selectedSpot),
                theoretical(selectedSpot)),
            10,
            28,
            p);
      }
    }
  }
}
