package com.optionedge.pro;

import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

public final class ExecutionGuardTest {
  private static final class Clock implements MarketSessionManager.Clock {
    long wall, elapsed;
    public long wall(){return wall;}
    public long elapsed(){return elapsed;}
  }

  private static long ist(String time) throws Exception {
    SimpleDateFormat format=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
    format.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
    return format.parse(time).getTime();
  }

  private static void check(boolean truth) {
    if(!truth)throw new AssertionError();
  }

  private static void reject(ExecutionGuard.Code expected,Runnable call) {
    try{call.run(); throw new AssertionError("Expected "+expected);}
    catch(ExecutionGuard.Rejected e){check(e.code==expected);}
  }

  public static void main(String[] args) throws Exception {
    Clock clock=new Clock();
    MarketSessionManager manager=new MarketSessionManager(clock,(exchange,date)->{
      if(!exchange.equals(ExecutionGuard.NSE))return null;
      if(date==20261225)return new MarketSessionManager.Day(true,false,555,930);
      if(date==20261219)return new MarketSessionManager.Day(false,true,600,660);
      return new MarketSessionManager.Day(false,false,555,930);
    });
    final int[] rejections={0};
    ExecutionGuard guard=new ExecutionGuard(manager,(id,expiry,key)->id==12?10:0,
        (time,id,mode,action,status,quote,reason)->rejections[0]++);
    JSONObject leg=new JSONObject().put("strike",25000).put("type","CE").put("side","BUY")
        .put("quantity",10).put("premium",80);
    JSONArray legs=new JSONArray().put(leg);
    JSONObject basket=new JSONObject().put("id","session-test").put("expiry","2099-01-01");
    JSONObject q=new JSONObject().put("expiry","2099-01-01").put("ids",new JSONObject().put("25000CE",12))
        .put("depth",new JSONObject().put("25000CE",new JSONObject()
            .put("bid",new JSONObject().put("price",79).put("quantity",20))
            .put("ask",new JSONObject().put("price",81).put("quantity",20))));
    String[][] schedule={
      {"2026-12-18 09:00:00","MARKET_CLOSED"},{"2026-12-18 09:14:59","MARKET_CLOSED"},
      {"2026-12-18 09:15:00","OPEN"},{"2026-12-18 12:30:00","OPEN"},{"2026-12-18 15:29:00","OPEN"},
      {"2026-12-18 15:30:00","MARKET_CLOSED"},{"2026-12-18 20:30:00","MARKET_CLOSED"},
      {"2026-12-20 12:00:00","WEEKEND"},{"2026-12-25 10:00:00","EXCHANGE_HOLIDAY"},
      {"2026-12-19 10:00:00","OPEN"},{"2026-12-19 11:00:00","MARKET_CLOSED"}};
    TimeZone previous=TimeZone.getDefault();
    TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"));
    try{
      for(String mode:new String[]{"PAPER","LIVE"}){
        for(String[] entry:schedule){
          clock.wall=ist(entry[0]); clock.elapsed+=1000;
          manager.verify(clock.wall,ExecutionGuard.NSE,true);
          q.put("time",clock.wall).put("times",new JSONObject().put("25000CE",clock.wall));
          Runnable order=()->guard.require(basket,q,legs,mode,"ENTRY",false,true,true);
          if(entry[1].equals("OPEN"))order.run();
          else reject(ExecutionGuard.Code.valueOf(entry[1]),order);
        }
        clock.wall=ist("2026-12-18 12:30:00");
        manager.verify(clock.wall,ExecutionGuard.NSE,null);
        reject(ExecutionGuard.Code.SESSION_UNKNOWN,()->guard.requireSession(basket,q,mode,"ENTRY",false));
        manager.verify(clock.wall,ExecutionGuard.NSE,true);
        q.put("time",clock.wall-16000);
        reject(ExecutionGuard.Code.STALE_QUOTES,()->guard.require(basket,q,legs,mode,"REOPEN",false,true,true));
        q.put("time",clock.wall).put("times",new JSONObject().put("25000CE",clock.wall));
        guard.require(basket,q,legs,mode,"REOPEN",false,true,true);
        reject(ExecutionGuard.Code.RISK_LIMIT_EXCEEDED,()->guard.require(basket,q,legs,mode,"ADJUST",false,false,true));
        if(mode.equals("LIVE"))
          reject(ExecutionGuard.Code.INSUFFICIENT_MARGIN,()->guard.require(basket,q,legs,mode,"ENTRY",false,true,false));
        leg.put("quantity",11);
        reject(ExecutionGuard.Code.INVALID_CONTRACT,()->guard.require(basket,q,legs,mode,"ENTRY",false,true,true));
        leg.put("quantity",10);
        clock.wall+=3600000;
        reject(ExecutionGuard.Code.SESSION_UNKNOWN,()->guard.requireSession(basket,q,mode,"ENTRY",false));
        clock.wall=ist("2026-12-18 20:30:00");
        manager.verify(clock.wall,ExecutionGuard.NSE,false);
        for(String action:new String[]{"ADJUSTMENT","STOP_LOSS","TARGET","EMERGENCY_LIQUIDATION"}){
          reject(ExecutionGuard.Code.MARKET_CLOSED,()->guard.requireSession(basket,q,mode,action,false));
          check(!basket.has("events")&&!basket.has("step"));
        }
        reject(ExecutionGuard.Code.EMERGENCY_STOP_ACTIVE,()->guard.requireSession(basket,q,mode,"ENTRY",true));
      }
    }finally{TimeZone.setDefault(previous);}
    // The live-style broker adapter uses an in-memory transport. No network orders.
    int[] placements={0};
    Orders.Dhan sandbox=new Orders.Dhan((path,body)->{
      if(path.startsWith("orders/external"))return null;
      if(path.equals("margincalculator"))return new JSONObject().put("totalMargin",10);
      if(path.equals("fundlimit"))return new JSONObject().put("availabelBalance",20);
      if(path.equals("orders")){placements[0]++;return new JSONObject().put("orderId","fixture");}
      throw new AssertionError(path);
    },(order,margin)->guard.require(basket,q,legs,"LIVE","SUBMIT",false,true,margin));
    Orders.Journal journal=new Orders.Journal(){
      private boolean reserved;
      public boolean reserve(String id,String payload){if(reserved)return false;reserved=true;return true;}
      public void update(String id,String status,int filled){}
    };
    JSONObject order=new JSONObject().put("correlationId","test").put("quantity",10)
        .put("dhanClientId","fixture").put("exchangeSegment","NSE_FNO").put("transactionType","BUY")
        .put("productType","INTRADAY").put("securityId","12").put("price",81).put("triggerPrice",0);
    try{Orders.advance(order,journal,sandbox);throw new AssertionError("Submitted after hours");}
    catch(ExecutionGuard.Rejected e){check(e.code==ExecutionGuard.Code.MARKET_CLOSED);}
    check(placements[0]==0);
    clock.wall=ist("2026-12-18 12:30:00");
    manager.verify(clock.wall,ExecutionGuard.NSE,true);
    q.put("time",clock.wall).put("times",new JSONObject().put("25000CE",clock.wall));
    check(Orders.advance(order,journal,sandbox).equals("SUBMITTED"));
    check(Orders.advance(order,journal,sandbox).equals("RECONCILE"));
    check(placements[0]==1);
    check(rejections[0]>20);
    System.out.println("PASS exchange boundaries, holidays, special sessions, stale and manipulated time, "
        +"reopening, contract size, risk, margin, shutdown and after-hours exits for paper and mock live");
  }
}
