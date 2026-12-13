package com.optionedge.pro
import org.json.JSONObject
import org.json.JSONArray
import kotlin.math.abs
object AdjustmentBridge {
 const val prompt="Return only JSON with plans array (up to 4), each containing name, rationale, orders array of securityId, side (BUY or SELL), quantity (integer units). Use only supplied contract IDs. Include a hold alternative. Never invent prices or IDs. Echo snapshotAt at root."
 fun context(positions:String, at:Long, chain:List<Pair<Double,JSONObject>>, key:String, spot:Double):JSONObject {
 val p=JSONArray(positions);val safe=JSONArray()
 for(i in 0 until p.length()){val r=p.getJSONObject(i);val o=JSONObject();listOf("securityId","tradingSymbol","exchangeSegment","productType","netQty","buyAvg","sellAvg","drvExpiryDate","drvStrikePrice","drvOptionType","realizedProfit","unrealizedProfit").forEach{k->if(r.has(k))o.put(k,r.get(k))};safe.put(o)}
 val quotes=JSONArray();chain.sortedBy{abs(it.first-spot)}.take(40).forEach{quotes.put(JSONObject().put("strike",it.first).put("quotes",it.second))}
 return JSONObject().put("snapshotAt",at).put("positions",safe).put("contractKey",key).put("spot",spot).put("chain",quotes)
 }
 fun parse(raw:String,at:Long):JSONArray {
 require(raw.length<=100000){"Plan too large"}
 val root=JSONObject(raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
 require(root.getLong("snapshotAt")==at&&at>0&&System.currentTimeMillis()-at in 0..300000){"Refresh positions and request a new plan"}
 val plans=root.getJSONArray("plans");require(plans.length() in 1..4)
 for(i in 0 until plans.length()){val p=plans.getJSONObject(i);require(p.getString("name").isNotBlank());p.getString("rationale");val orders=p.getJSONArray("orders");require(orders.length()<=12);for(j in 0 until orders.length()){val o=orders.getJSONObject(j);require(o.getString("securityId").matches(Regex("[0-9]{1,15}")));require(o.getString("side") in listOf("BUY","SELL"));val q=o.getDouble("quantity");require(q.isFinite()&&q in 1.0..100000.0&&q==q.toInt().toDouble())}}
 return plans
 }
 fun review(plan:JSONObject,positions:String,chain:List<Pair<Double,JSONObject>>):List<String>{
 val p=JSONArray(positions);val orders=plan.getJSONArray("orders");val result=mutableListOf<String>();val used=mutableSetOf<String>()
 for(i in 0 until orders.length()){val o=orders.getJSONObject(i);val id=o.getString("securityId");require(used.add(id)){"Duplicate contract"};val q=o.getInt("quantity");val side=o.getString("side");val matches=(0 until p.length()).map{p.getJSONObject(it)}.filter{it.optString("securityId")==id};require(matches.size<=1){"Ambiguous broker product"};val existing=matches.firstOrNull();val net=existing?.optInt("netQty")?:0;val quote=chain.flatMap{r->listOfNotNull(r.second.optJSONObject("ce"),r.second.optJSONObject("pe"))}.firstOrNull{it.optString("security_id")==id};require(quote!=null){"Contract not in selected chain: "+id};val price=quote.optDouble("last_price");require(price.isFinite()&&price>0){"Missing price"};val signed=if(side=="BUY")q else -q;require(net!=0&&net.toLong()*signed<0&&q.toLong()<=abs(net.toLong())){"Only exposure-reducing orders supported until lot and margin validation is available"};result.add(side+" "+q+" × "+id+" @ snapshot "+price+" | net "+net+" → "+(net+signed))}
 return result
 }
 fun payoff(plan:JSONObject,positions:String,chain:List<Pair<Double,JSONObject>>,spot:Double):String{
 review(plan,positions,chain)
 val p=JSONArray(positions);val orders=plan.getJSONArray("orders");val changes=mutableMapOf<String,Int>()
 for(i in 0 until orders.length()){val o=orders.getJSONObject(i);changes[o.getString("securityId")]=o.getInt("quantity")*(if(o.getString("side")=="BUY")1 else -1)}
 val before=mutableListOf<OptionLeg>();val after=mutableListOf<OptionLeg>()
 for(i in 0 until p.length()){val r=p.getJSONObject(i);val net=r.optInt("netQty");if(net==0)continue
 val id=r.optString("securityId");val match=chain.flatMap{row->listOf("ce","pe").mapNotNull{type->row.second.optJSONObject(type)?.let{Triple(row.first,type,it)}}}.firstOrNull{it.third.optString("security_id")==id}?:error("All open contracts must match selected chain for portfolio payoff")
 val price=match.third.optDouble("last_price");require(price.isFinite()&&price>0)
 before.add(OptionLeg(match.first,price,abs(net),match.second=="ce",net>0))
 val remaining=net+(changes[id]?:0);if(remaining!=0)after.add(OptionLeg(match.first,price,abs(remaining),match.second=="ce",remaining>0))
 }
 fun value(legs:List<OptionLeg>,s:Double)=legs.sumOf{l->val intrinsic=if(l.call)kotlin.math.max(0.0,s-l.strike)else kotlin.math.max(0.0,l.strike-s);(intrinsic-l.premium)*l.quantity*(if(l.buy)1 else -1)}
 return "Incremental expiry P&L from snapshot marks (excludes fees and prior P&L)\n"+listOf(-5,-3,-1,0,1,3,5).joinToString("\n"){pct->val x=spot*(1+pct/100.0);"%.0f: before ₹%.0f / after ₹%.0f".format(x,value(before,x),value(after,x))}
 }
}
