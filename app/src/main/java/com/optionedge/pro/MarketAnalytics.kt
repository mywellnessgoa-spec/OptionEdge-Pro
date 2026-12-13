package com.optionedge.pro
import org.json.JSONObject
import kotlin.math.*
object MarketAnalytics {
 data class Stats(val pcr:Double?,val maxPain:Double?,val callOi:Double,val putOi:Double)
 fun stats(rows:List<Pair<Double,JSONObject>>):Stats {
 val valid=rows.filter{it.second.optJSONObject("ce")?.has("oi")==true&&it.second.optJSONObject("pe")?.has("oi")==true}
 fun oi(r:Pair<Double,JSONObject>,cp:String)=r.second.getJSONObject(cp).getDouble("oi")
 val c=valid.sumOf{oi(it,"ce")};val p=valid.sumOf{oi(it,"pe")}
 val pain=valid.minByOrNull{candidate->valid.sumOf{r->max(0.0,candidate.first-r.first)*oi(r,"ce")+max(0.0,r.first-candidate.first)*oi(r,"pe")}}?.first
 return Stats(if(c>0)p/c else null,pain,c,p)
 }
 data class LegSpec(val offset:Int,val call:Boolean,val buy:Boolean,val multiplier:Int=1)
 val templates=linkedMapOf(
 "Bull call spread" to listOf(LegSpec(0,true,true),LegSpec(2,true,false)),
 "Bear put spread" to listOf(LegSpec(0,false,true),LegSpec(-2,false,false)),
 "Bull put spread" to listOf(LegSpec(-2,false,false),LegSpec(-4,false,true)),
 "Bear call spread" to listOf(LegSpec(2,true,false),LegSpec(4,true,true)),
 "Iron condor" to listOf(LegSpec(-4,false,true),LegSpec(-2,false,false),LegSpec(2,true,false),LegSpec(4,true,true)),
 "Iron butterfly" to listOf(LegSpec(-2,false,true),LegSpec(0,false,false),LegSpec(0,true,false),LegSpec(2,true,true)),
 "Long straddle" to listOf(LegSpec(0,true,true),LegSpec(0,false,true)),
 "Long strangle" to listOf(LegSpec(2,true,true),LegSpec(-2,false,true)),
 "Long call" to listOf(LegSpec(0,true,true)),
 "Long put" to listOf(LegSpec(0,false,true)),
 "Call butterfly" to listOf(LegSpec(-2,true,true),LegSpec(0,true,false,2),LegSpec(2,true,true)),
 "Put butterfly" to listOf(LegSpec(-2,false,true),LegSpec(0,false,false,2),LegSpec(2,false,true)),
 "Call backspread" to listOf(LegSpec(0,true,false),LegSpec(2,true,true,2)),
 "Put backspread" to listOf(LegSpec(0,false,false),LegSpec(-2,false,true,2)),
 "Reverse iron condor" to listOf(LegSpec(-4,false,false),LegSpec(-2,false,true),LegSpec(2,true,true),LegSpec(4,true,false)),
 "Reverse iron butterfly" to listOf(LegSpec(-2,false,false),LegSpec(0,false,true),LegSpec(0,true,true),LegSpec(2,true,false))
 )
 fun build(name:String,rows:List<Pair<Double,JSONObject>>,spot:Double,qty:Int):List<OptionLeg>{
 require(qty>0);val sorted=rows.sortedBy{it.first};val atm=sorted.indices.minByOrNull{abs(sorted[it].first-spot)}?:error("No chain")
 return templates.getValue(name).map{spec->val row=sorted.getOrNull(atm+spec.offset)?:error("Strike unavailable");val price=row.second.getJSONObject(if(spec.call)"ce" else "pe").getDouble("last_price");require(price.isFinite()&&price>0){"Invalid quote"};OptionLeg(row.first,price,Math.multiplyExact(qty,spec.multiplier),spec.call,spec.buy)}
 }
}