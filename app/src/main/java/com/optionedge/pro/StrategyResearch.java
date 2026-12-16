package com.optionedge.pro;

import org.json.*;
import java.util.*;

/** Proposal imports are drafts. Only a separately reviewed V2 plan may enter Book. */
final class StrategyResearch {
  static final String PROMPT =
      "Review this NIFTY options snapshot for a paper strategy. Compare alternatives, timing, "
      + "liquidity, spread costs, gaps, IV and expiry risk. No invented quotes, lot sizes or probabilities. "
      + "If unsuitable or essential data is absent, explain NO_TRADE instead of proposing orders. "
      + "Otherwise return a single JSON object with exactly name, expiry, legs, reviewPolicy, plan. "
      + "Use the exact expiry. legs is an array of {strike,type,side,quantity} using numeric strike, "
      + "CE or PE, BUY or SELL, positive integer units, no premiums. Use only listed contracts. "
      + "reviewPolicy is a short advisory string with normal review interval and event triggers. "
      + "plan must contain protocol OptionEdge/2.0, kind STRATEGY_MANAGEMENT, exact requestId, "
      + "snapshotId, strategyId equal to id, unique string planId, version 1, createdAt equal to "
      + "asOf, future expiresAt (epoch ms), objective and rationale strings, fallback PAUSE, "
      + "arrays of strings assumptions, missingData, entryConditions, scenarios, adjustments, exitRules, "
      + "riskLimits {maxLoss,targetProfit} in INR within budget, optional activation and drawdown "
      + "inside riskLimits (0 < drawdown < activation <= targetProfit), and rules. "
      + "Address management, reversals, time exits and profit protection. Only riskLimits and rules "
      + "are machine evaluated. rules may be [] or up to 12 sequential one-use "
      + "{when,level,maxDebit,legs} same-expiry replacements. when is spotAbove, spotBelow, netAbove "
      + "or netBelow inclusive, level numeric, maxDebit signed INR before fees. No increased gross units "
      + "or uncovered calls. No additional keys. Keep JSON below 24000 characters.";

  static JSONObject request(JSONObject market,JSONObject context,double capital,double loss,double fee,
      String horizon,String style,long now) throws JSONException {
    Book.check(ManagementRisk.finite(capital,loss,fee) && capital>0 && capital<=1e9 && loss>0
        && loss<=capital && fee>=0 && fee<=capital,"Check capital, loss limit and fees");
    long age=now-market.getLong("chainRequestedAt");
    Book.check(age>=0 && ExpiryRisk.beforeClose(market.getString("expiry"),now),"Invalid time or expired chain");
    return new JSONObject().put("instructions",PROMPT).put("protocol","OptionEdge/2.0")
        .put("id",UUID.randomUUID().toString()).put("requestId",UUID.randomUUID().toString())
        .put("snapshotId",UUID.randomUUID().toString()).put("version",0).put("asOf",now)
        .put("symbol","NIFTY").put("expiry",market.getString("expiry")).put("spot",market.getDouble("spot"))
        .put("capital",capital).put("maxCumulativeLoss",loss).put("fee",fee)
        .put("holdingPeriod",horizon).put("strategyType",style)
        .put("market",market).put("context",context==null?JSONObject.NULL:context)
        .put("snapshotAgeMsAtExport",age).put("staleAtExport",age>15000)
        .put("units","INR per unit, fee per leg per fill, exchange-reported OI and volume, IV in percent, broker Greeks, UTC epoch ms. Null or absent = unavailable.")
        .put("limitations","Research only. Chain request time is not a trade timestamp. Check bar end times. No verified lot, tick, margin, events, breadth, futures, VIX history, IV rank or term structure. Buildup labels are heuristics.");
  }

  static JSONObject draft(JSONObject request,JSONObject proposal,long now) throws JSONException {
    Book.keys(proposal,"name expiry legs reviewPolicy plan");
    PlanProtocol.text(proposal.get("name"));
    PlanProtocol.text(proposal.get("reviewPolicy"));
    Book.check(proposal.get("expiry").equals(request.get("expiry")),"Different expiry");
    JSONObject market=request.getJSONObject("market"), contracts=market.getJSONObject("contracts");
    JSONArray legs=new JSONArray(proposal.getJSONArray("legs").toString());
    Book.validate(legs,false);
    Set<String> seen=new HashSet<>();
    for(int i=0;i<legs.length();i++){
      JSONObject leg=legs.getJSONObject(i);
      String key=Book.key(leg);
      Book.check(seen.add(key),"Duplicate contract");
      double premium=Book.positive(contracts.getJSONObject(key),"last_price");
      leg.put("premium",premium);
    }
    JSONObject compact=new JSONObject();
    for(String key:"protocol id requestId snapshotId version asOf symbol expiry spot maxCumulativeLoss fee".split(" "))
      compact.put(key,request.get(key));
    compact.put("strategyName",proposal.getString("name")).put("legs",legs).put("snapshotSource","AI_RESEARCH_DRAFT")
        .put("chainFetchedAt",market.getLong("chainRequestedAt"));
    JSONObject plan=proposal.getJSONObject("plan");
    Book.approve(compact,plan,null,now);
    JSONArray rules=plan.getJSONArray("rules");
    for(int i=0;i<rules.length();i++){
      JSONArray next=rules.getJSONObject(i).getJSONArray("legs");
      for(int j=0;j<next.length();j++)
        Book.check(contracts.optJSONObject(Book.key(next.getJSONObject(j)))!=null
            && contracts.getJSONObject(Book.key(next.getJSONObject(j))).length()>0,"Roll contract unavailable");
    }
    return compact;
  }

  static void unchanged(JSONObject req,JSONObject editor,double cap,double fee) throws JSONException {
    JSONArray a=req.getJSONArray("legs"),b=editor.getJSONArray("legs");
    boolean same=a.length()==b.length() && req.getString("expiry").equals(editor.getString("expiry"))
        && cap==req.getDouble("maxCumulativeLoss") && fee==req.getDouble("fee");
    for(int i=0;same && i<a.length();i++){
      JSONObject l=a.getJSONObject(i),r=b.getJSONObject(i);
      same=Book.key(l).equals(Book.key(r)) && Book.units(l)==Book.units(r)
          && l.getDouble("premium")==r.getDouble("premium");
    }
    Book.check(same,"Builder changed. Request a fresh management plan.");
  }
}
