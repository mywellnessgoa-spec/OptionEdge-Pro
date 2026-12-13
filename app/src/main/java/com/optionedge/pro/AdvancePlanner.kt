package com.optionedge.pro
import org.json.JSONObject
import org.json.JSONArray
import kotlin.math.*
import kotlin.random.Random
object AdvancePlanner {
 fun run(legs:List<OptionLeg>,spot:Double,iv:Double,days:Double,limit:Double,cost:Double):JSONObject {
 require(legs.isNotEmpty() && spot>0 && iv>0 && days>0 && limit>0 && cost>=0)
 val stress=JSONArray()
 for(m in -20..20) for(v in listOf(.7,.8,.9,1.0,1.1,1.2,1.3)) for(t in 0..4){
 val s=spot*(1+m*.0025); val p=RiskEngine.model(legs,s,iv*v,days*t/4)-cost
 stress.put(JSONObject().put("movePct",m*.25).put("ivMultiplier",v).put("daysRemaining",days*t/4).put("pnl",p))
 }
 val rng=Random(42); val results=DoubleArray(10000);val exitResults=DoubleArray(10000)
 for(i in results.indices){
 var s=spot;var stopped=false;var exit=0.0
 for(step in 1..20){
 val z=sqrt(-2*ln(rng.nextDouble().coerceAtLeast(1e-12)))*cos(2*PI*rng.nextDouble())
 val dt=days/365/20
 s*=exp(-iv*iv*dt/2+iv*sqrt(dt)*z)
 val p=RiskEngine.model(legs,s,iv,days*(20-step)/20)-cost
 if(!stopped && p<=-limit){stopped=true;exit=p}
 }
 results[i]=RiskEngine.payoff(legs,s)-cost;exitResults[i]=if(stopped)exit else results[i]
 }
 fun stats(a:DoubleArray):JSONObject {a.sort();return JSONObject().put("profitableFraction",a.count{it>0}.toDouble()/a.size).put("mean",a.average()).put("worst",a.first()).put("expectedShortfall95",a.take(500).average()).put("lossLimitBreaches",a.count{it < -limit})}
 val b=RiskEngine.bounds(legs)
 return JSONObject().put("protocol","OptionEdge/1.0").put("scenarioCount",stress.length()).put("pathCount",results.size).put("riskLimit",limit).put("assumedRoundTripCost",cost).put("expiryWorst",if(b.first.isFinite())b.first-cost else JSONObject.NULL).put("expiryBest",if(b.second.isFinite())b.second-cost else JSONObject.NULL).put("hold",stats(results)).put("stopReview",stats(exitResults)).put("stressWorst",(0 until stress.length()).minOf{stress.getJSONObject(it).getDouble("pnl")}).put("stressBest",(0 until stress.length()).maxOf{stress.getJSONObject(it).getDouble("pnl")}).put("assumptions","Single expiry, constant IV path model, 20 observations, zero drift, theoretical fills, no margin or historical calibration. Stress grid ±5%, IV ±30%. Stop simulation is not guaranteed. No multi-leg adjustment optimization yet.")
 }
}
