package com.optionedge.pro;

import java.util.*;
import java.text.*;
import org.json.*;

/** Numeric allowlist shared by Analysis and the external research request. */
final class MarketResearch {
  static final String FIELDS = "security_id last_price previous_close_price oi previous_oi volume previous_volume implied_volatility top_bid_price top_bid_quantity top_ask_price top_ask_quantity";
  static void put(JSONObject o,String k,double n) throws JSONException {
    o.put(k,ManagementRisk.finite(n)?Double.valueOf(n):JSONObject.NULL);
  }

  static JSONObject contract(JSONObject raw,double strike,double spot,boolean call) throws JSONException {
    JSONObject q=new JSONObject();
    if(raw==null)return q;
    for(String field:FIELDS.split(" ")){
      double x=OptionSnapshot.Strike.read(raw,field);
      if(field.equals("security_id") || field.endsWith("price") || field.equals("implied_volatility"))
        if(x==0)x=Double.NaN;
      put(q,field,x);
    }
    JSONObject g=raw.optJSONObject("greeks");
    for(String key:"delta gamma theta vega rho".split(" "))
      put(q,key,g==null?Double.NaN:g.optDouble(key));
    double ltp=q.optDouble("last_price"),bid=q.optDouble("top_bid_price"),ask=q.optDouble("top_ask_price");
    double intrinsic=Math.max(0,(call?1:-1)*(spot-strike));
    put(q,"intrinsic",intrinsic);
    put(q,"timeValue",ltp-intrinsic);
    put(q,"spread",ask>=bid?ask-bid:Double.NaN);
    double oi=q.optDouble("oi")-q.optDouble("previous_oi");
    double change=ltp-q.optDouble("previous_close_price");
    put(q,"oiChange",oi);
    put(q,"priceChange",change);
    put(q,"volumeChange",q.optDouble("volume")-q.optDouble("previous_volume"));
    if(ManagementRisk.finite(oi,change) && oi!=0 && change!=0)
      q.put("buildupHeuristic",oi>0?(change>0?"Long buildup":"Short buildup")
          :(change>0?"Short covering":"Long unwinding"));
    return q;
  }

  static JSONObject market(OptionSnapshot s,JSONObject chain) throws JSONException {
    JSONObject contracts=new JSONObject(), out=new JSONObject();
    double[] totals=new double[6];
    for(Iterator<String> it=chain.keys();it.hasNext();){
      String key=it.next();
      double k=Double.parseDouble(key);
      JSONObject pair=chain.getJSONObject(key);
      for(int i=0;i<2;i++){
        JSONObject q=contract(pair.optJSONObject(i==0?"ce":"pe"),k,s.spot,i==0);
        String name=(k==Math.rint(k)?Long.toString((long)k):Double.toString(k))+(i==0?"CE":"PE");
        Book.check(!contracts.has(name),"Duplicate strike");
        contracts.put(name,q);
        totals[i]+=q.optDouble("oi");
        totals[i+2]+=q.optDouble("oiChange");
        totals[i+4]+=q.optDouble("volume");
      }
    }
    String[] names={"callOI","putOI","callChange","putChange","callVolume","putVolume"};
    for(int i=0;i<6;i++)put(out,names[i],totals[i]);
    put(out,"volumePCR",totals[4]>0?totals[5]/totals[4]:Double.NaN);
    put(out,"oiPCR",s.pcr);
    put(out,"maxPain",s.pain);
    put(out,"atmIV",s.iv);
    put(out,"putMinusCallIV",s.atm.piv-s.atm.civ);
    put(out,"straddle",s.straddle);
    put(out,"lowerBeforeFees",s.atm.k-s.straddle);
    put(out,"upperBeforeFees",s.atm.k+s.straddle);
    put(out,"highestPutBelowOrAtSpot",s.support);
    put(out,"highestCallAboveOrAtSpot",s.resistance);
    SimpleDateFormat date=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
    date.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
    date.setLenient(false);
    Date expiry=date.parse(s.expiry,new ParsePosition(0));
    Date today=date.parse(date.format(new Date(s.fetched)),new ParsePosition(0));
    if(expiry!=null && today!=null && date.format(expiry).equals(s.expiry)){
      long days=(expiry.getTime()-today.getTime())/86400000L;
      out.put("calendarDTE",days);
      if(days>0){
        double move=s.spot*s.iv/100*Math.sqrt(days/365.0);
        put(out,"oneSigmaPointsCalendarEstimate",move);
      }
    }
    put(out,"straddlePctSpot",100*s.straddle/s.spot);
    return out.put("spot",s.spot).put("expiry",s.expiry).put("atm",s.atm.k)
        .put("chainRequestedAt",s.fetched).put("contracts",contracts);
  }

  static JSONObject technicals(JSONObject series,int minutes,long now) throws JSONException {
    JSONArray times=series.getJSONArray("timestamp");
    long prior=0,day=-1;
    double high=0,low=Double.MAX_VALUE,prevHigh=Double.NaN,prevLow=Double.NaN;
    double ema=0,up=0,down=0,atr=0,last=0,orbHigh=0,orbLow=Double.MAX_VALUE;
    int count=0,opening=0;
    JSONArray bars=new JSONArray();
    for(int i=0;i<times.length();i++){
      long t=times.getLong(i)*1000;
      long ist=t+19800000L,minuteOfDay=(ist%86400000)/60000;
      if((ist/86400000+3)%7>=5 || minuteOfDay<555 || minuteOfDay+minutes>930
          || t%60000!=0 || (minuteOfDay-555)%minutes!=0)continue;
      Book.check(t>prior && t<=now,"Invalid candle sequence");
      prior=t;
      if(t+minutes*60000L>now)break;
      double o=series.getJSONArray("open").getDouble(i),h=series.getJSONArray("high").getDouble(i),
          l=series.getJSONArray("low").getDouble(i),c=series.getJSONArray("close").getDouble(i);
      Book.check(ManagementRisk.finite(o,h,l,c) && l>0 && h>=Math.max(o,c) && l<=Math.min(o,c),"Invalid OHLC");
      long local=t+19800000L;
      if(local/86400000!=day){
        if(day>=0){prevHigh=high;prevLow=low;}
        day=local/86400000;
        high=orbHigh=0;
        low=orbLow=Double.MAX_VALUE;
        opening=0;
      }
      long minute=(local%86400000)/60000;
      if(minute>=555 && minute<570){
        orbHigh=Math.max(orbHigh,h);orbLow=Math.min(orbLow,l);opening++;
      }
      high=Math.max(high,h);low=Math.min(low,l);
      if(count>0){
        double gain=Math.max(c-last,0),loss=Math.max(last-c,0);
        double tr=Math.max(h,last)-Math.min(l,last);
        if(count<=14){up+=gain/14;down+=loss/14;atr+=tr/14;}
        else{up=(up*13+gain)/14;down=(down*13+loss)/14;atr=(atr*13+tr)/14;}
      }
      ema=count<20?ema+c/20:ema+2*(c-ema)/21;
      last=c;
      count++;
      bars.put(new JSONArray().put(t).put(o).put(h).put(l).put(c));
    }
    Book.check(count>0,"No completed bars");
    JSONObject out=new JSONObject().put("close",last).put("sessionHigh",high).put("sessionLow",low)
        .put("lastBarEnd",bars.getJSONArray(count-1).getLong(0)+minutes*60000L);
    put(out,"previousHigh",prevHigh);put(out,"previousLow",prevLow);
    put(out,"EMA20",count>=20?ema:Double.NaN);
    put(out,"RSI14",count>=15 && up+down>0?100*up/(up+down):Double.NaN);
    put(out,"ATR14",count>=15?atr:Double.NaN);
    if(opening*minutes==15)out.put("openingHigh",orbHigh).put("openingLow",orbLow);
    JSONArray recent=new JSONArray();
    for(int i=Math.max(0,count-75);i<count;i++)recent.put(bars.get(i));
    return out.put("recentTimeOHLC",recent);
  }

  static JSONObject indexes(Feed.Source source,long now) throws JSONException {
    JSONObject out=new JSONObject().put("requestedAt",now);
    try{
      JSONObject ids=new JSONObject().put("IDX_I",new JSONArray().put(21).put(13));
      JSONObject quotes=source.get("marketfeed/ohlc",ids).getJSONObject("IDX_I");
      JSONObject spot=quotes.optJSONObject("13");
      if(spot!=null)put(out,"previousClose",OptionSnapshot.Strike.positive(spot.optJSONObject("ohlc"),"close"));
      double vix=Book.positive(quotes.getJSONObject("21"),"last_price");
      out.put("IndiaVIX",vix);
    }catch(Exception e){out.put("IndiaVIX",JSONObject.NULL);}
    return out;
  }

  static JSONObject context(Feed.Source source,long now) throws JSONException {
    JSONObject out=indexes(source,now);
    SimpleDateFormat f=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.US);
    f.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
    for(int minutes:new int[]{5,15}){
      String key=minutes+"m";
      try{
        JSONObject req=new JSONObject().put("securityId","13").put("exchangeSegment","IDX_I")
            .put("instrument","INDEX").put("interval",Integer.toString(minutes))
            .put("fromDate",f.format(new Date(now-10L*86400000))).put("toDate",f.format(new Date(now)));
        out.put(key,technicals(source.get("charts/intraday",req),minutes,now));
      }catch(Exception e){out.put(key,JSONObject.NULL);}
    }
    return out;
  }
}
