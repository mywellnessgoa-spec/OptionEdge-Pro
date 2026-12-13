package com.optionedge.pro
import kotlin.math.*
data class OptionLeg(val strike:Double,val premium:Double,val quantity:Int,val call:Boolean,val buy:Boolean)
object RiskEngine {
 fun payoff(legs:List<OptionLeg>,spot:Double)=legs.sumOf { (if(it.buy) 1 else -1)*it.quantity*(max(0.0,if(it.call) spot-it.strike else it.strike-spot)-it.premium) }
 fun bounds(legs:List<OptionLeg>):Pair<Double,Double>{val values=(listOf(0.0)+legs.map{it.strike}).map{payoff(legs,it)};val slope=legs.filter{it.call}.sumOf{if(it.buy)it.quantity else -it.quantity};return (if(slope<0)Double.NEGATIVE_INFINITY else values.minOrNull()?:0.0) to (if(slope>0)Double.POSITIVE_INFINITY else values.maxOrNull()?:0.0)}
 fun normal(x:Double):Double{val z=abs(x);val t=1/(1+0.2316419*z);val p=1-exp(-z*z/2)/sqrt(2*PI)*t*(0.319381530+t*(-0.356563782+t*(1.781477937+t*(-1.821255978+t*1.330274429))));return if(x<0)1-p else p}
 fun model(legs:List<OptionLeg>,spot:Double,iv:Double,days:Double):Double {if(days<=0)return payoff(legs,spot);val t=days/365;return legs.sumOf{val d=(ln(spot/it.strike)+(0.06+iv*iv/2)*t)/(iv*sqrt(t));val d2=d-iv*sqrt(t);val p=if(it.call)spot*normal(d)-it.strike*exp(-0.06*t)*normal(d2) else it.strike*exp(-0.06*t)*normal(-d2)-spot*normal(-d);(if(it.buy)1 else -1)*it.quantity*(p-it.premium)}}
 fun range(spot:Double,iv:Double,days:Double)=spot*iv*sqrt(days/365)
}