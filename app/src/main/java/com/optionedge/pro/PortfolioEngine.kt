package com.optionedge.pro
object PortfolioEngine {
 data class Contract(val symbol:String,val expiryMillis:Long,val leg:OptionLeg,val iv:Double)
 data class Comparison(val before:Double,val after:Double,val change:Double)
 fun value(positions:List<Contract>,symbol:String,spot:Double,at:Long):Double {
 require(spot>0&&spot.isFinite())
 return positions.filter{it.symbol==symbol}.sumOf{p->
 require(at<=p.expiryMillis){"Settlement price required for expired leg"}
 RiskEngine.model(listOf(p.leg),spot,p.iv,(p.expiryMillis-at)/86400000.0)
 }
 }
 fun compare(before:List<Contract>,after:List<Contract>,symbol:String,spot:Double,at:Long):Comparison {
 val a=value(before,symbol,spot,at);val b=value(after,symbol,spot,at);return Comparison(a,b,b-a)
 }
 fun scenarios(before:List<Contract>,after:List<Contract>,symbol:String,spot:Double,at:Long)=listOf(-.05,-.03,-.01,0.0,.01,.03,.05).map{val p=spot*(1+it);p to compare(before,after,symbol,p,at)}
}