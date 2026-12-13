package com.optionedge.pro
import org.json.JSONObject
import org.json.JSONArray
object StrategyAi {
 const val prompt="Analyse this paper strategy. Explain risks and return only JSON: kind=STRATEGY, draftId copied exactly, plans array (1-4), each with name, rationale, legs array of strike, call boolean, buy boolean, quantity integer. Each plan is a complete replacement draft. Include unchanged alternative. Use only strikes in supplied chain. Do not invent prices."
 fun parse(raw:String,id:String,chain:List<Pair<Double,JSONObject>>,lot:Int):List<Pair<String,List<OptionLeg>>>{
 require(raw.length<=100000&&id.isNotBlank()&&lot>0)
 val root=JSONObject(raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
 require(root.getString("kind")=="STRATEGY"&&root.getString("draftId")==id){"Plan does not match exported draft"}
 val a=root.getJSONArray("plans");require(a.length() in 1..4)
 return (0 until a.length()).map{i->val p=a.getJSONObject(i);val l=p.getJSONArray("legs");require(l.length()<=12);val legs=(0 until l.length()).map{j->val x=l.getJSONObject(j);val k=x.getDouble("strike");val call=x.getBoolean("call");val buy=x.getBoolean("buy");val q=x.getDouble("quantity");require(q in 1.0..100000.0&&q==q.toInt().toDouble()&&q.toInt()%lot==0){"Invalid lot quantity"};val quote=chain.firstOrNull{it.first==k}?.second?.optJSONObject(if(call)"ce" else "pe")?:error("Strike unavailable");val price=quote.optDouble("last_price");require(price.isFinite()&&price>0){"Missing premium"};OptionLeg(k,price,q.toInt(),call,buy)}; (p.getString("name")+" — "+p.getString("rationale")) to legs}
 }
}
