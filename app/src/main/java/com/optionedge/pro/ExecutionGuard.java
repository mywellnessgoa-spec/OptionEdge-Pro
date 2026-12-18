package com.optionedge.pro;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

final class ExecutionGuard {
  static final String NSE="NSE_FNO";
  static final String CLOSED_MESSAGE="Market closed. Paper and live execution are unavailable. "
      +"Save your strategy as a draft and deploy during the next valid trading session.";
  enum Code { MARKET_CLOSED, EXCHANGE_HOLIDAY, WEEKEND, SESSION_UNKNOWN, STALE_QUOTES,
    INVALID_CONTRACT, CONTRACT_EXPIRED, RISK_LIMIT_EXCEEDED, INSUFFICIENT_MARGIN,
    EMERGENCY_STOP_ACTIVE, PLAN_EXPIRED, LIVE_DISABLED }
  interface Audit { void rejected(long time,String basket,String mode,String action,
      MarketSessionManager.State status,long quoteTime,Code reason); }
  interface Contracts { int lot(long id,String expiry,String contract); }

  private final MarketSessionManager session;
  private final Contracts contracts;
  private final Audit audit;

  ExecutionGuard(MarketSessionManager session,Contracts contracts,Audit audit) {
    this.session=session;this.contracts=contracts;this.audit=audit;
  }

  static final class Rejected extends IllegalArgumentException {
    final Code code;
    Rejected(Code code,String message){super(message);this.code=code;}
  }

  private Rejected failure(Code code,String message,JSONObject basket,JSONObject quotes,String mode,
      String action,MarketSessionManager.State status){
    audit.rejected(System.currentTimeMillis(),basket.optString("id","draft"),mode,action,status,
        quotes==null?0:quotes.optLong("time"),code);
    return new Rejected(code,message);
  }

  long requireSession(JSONObject basket,JSONObject quotes,String mode,String action,boolean stop) {
    MarketSessionManager.State status=session.status(NSE);
    if(stop)throw failure(Code.EMERGENCY_STOP_ACTIVE,"Emergency stop is active",basket,quotes,mode,action,status);
    long now=session.now();
    if(now<0||status==MarketSessionManager.State.UNKNOWN)
      throw failure(Code.SESSION_UNKNOWN,"Exchange session could not be verified",basket,quotes,mode,action,status);
    if(!MarketSessionManager.open(status)){
      Code code=status==MarketSessionManager.State.HOLIDAY?Code.EXCHANGE_HOLIDAY:
          status==MarketSessionManager.State.WEEKEND?Code.WEEKEND:Code.MARKET_CLOSED;
      throw failure(code,CLOSED_MESSAGE,basket,quotes,mode,action,status);
    }
    return now;
  }

  long require(JSONObject basket,JSONObject quotes,JSONArray legs,String mode,String action,
      boolean stop,boolean risk,boolean margin) {
    long now=requireSession(basket,quotes,mode,action,stop);
    MarketSessionManager.State state=session.status(NSE);
    String expiry=basket.optString("expiry");
    if(!ExpiryRisk.beforeClose(expiry,now))
      throw failure(Code.CONTRACT_EXPIRED,"The contract has expired or its expiry is invalid",basket,quotes,mode,action,state);
    if(quotes==null||!expiry.equals(quotes.optString("expiry"))||(!fresh(now,quotes.optLong("time"))||!session.quoteInSession(NSE,quotes.optLong("time"))))
      throw failure(Code.STALE_QUOTES,"Refresh executable quotes for this expiry",basket,quotes,mode,action,state);
    if(!risk)throw failure(Code.RISK_LIMIT_EXCEEDED,"Risk limits prevent this order",basket,quotes,mode,action,state);
    if(!"PAPER".equals(mode)&&!margin)
      throw failure(Code.INSUFFICIENT_MARGIN,"Available broker margin is insufficient",basket,quotes,mode,action,state);
    try {
      Book.check(legs.length()>0,"No contracts");
      for(int i=0;i<legs.length();i++){
        JSONObject leg=legs.getJSONObject(i);
        String key=Book.key(leg);
        JSONObject times=quotes.optJSONObject("times");
        if(times==null||!fresh(now,times.optLong(key))||!session.quoteInSession(NSE,times.optLong(key)))
          throw failure(Code.STALE_QUOTES,"No recent exchange trade for "+key,basket,quotes,mode,action,state);
        JSONObject ids=quotes.getJSONObject("ids");
        int lot=contracts.lot(ids.getLong(key),expiry,key);
        int qty=Math.abs(Book.units(leg));
        Book.check(lot>0&&qty>0&&qty%lot==0,"Check the exchange lot size for "+key);
        JSONObject depth=quotes.getJSONObject("depth").getJSONObject(key);
        JSONObject bid=depth.getJSONObject("bid"),ask=depth.getJSONObject("ask");
        Book.check(Book.positive(bid,"price")<=Book.positive(ask,"price"),"Crossed quotes for "+key);
        Book.check(Book.positive(bid,"quantity")>0&&Book.positive(ask,"quantity")>0,"No executable depth");
      }
      return now;
    }catch(Rejected rejected){throw rejected;}
    catch(IllegalArgumentException | JSONException e){
      throw failure(Code.INVALID_CONTRACT,"Invalid contract or market depth: "+e.getMessage(),basket,quotes,mode,action,state);
    }
  }

  void reject(Code code,String message,JSONObject basket,JSONObject quotes,String mode,String action){
    throw failure(code,message,basket,quotes,mode,action,session.status(NSE));
  }

  static boolean fresh(long now,long time){return time>0&&now-time>=-2000&&now-time<=15000;}
}
