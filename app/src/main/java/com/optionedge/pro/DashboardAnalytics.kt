package com.optionedge.pro
import kotlin.math.*
object DashboardAnalytics {
 data class Bar(val time:Long,val open:Double,val high:Double,val low:Double,val close:Double,val volume:Double)
 data class Technical(val ema20:Double,val ema50:Double,val rsi:Double,val vwap:Double?,val supertrend:Double,val bullish:Boolean,val momentum:Double)
 fun technical(b:List<Bar>):Technical {
 require(b.size>=51&&b.zipWithNext().all{it.first.time<it.second.time})
 require(b.all{it.close>0&&it.high>=max(it.open,it.close)&&it.low<=min(it.open,it.close)&&it.volume>=0&&listOf(it.open,it.high,it.low,it.close,it.volume).all{v->v.isFinite()}})
 fun ema(n:Int):Double {var e=b.take(n).map{it.close}.average();for(x in b.drop(n))e+=(x.close-e)*2/(n+1);return e}
 val changes=b.zipWithNext().map{it.second.close-it.first.close}
 var gain=changes.take(14).map{max(0.0,it)}.average();var loss=changes.take(14).map{max(0.0,-it)}.average()
 for(d in changes.drop(14)){gain=(gain*13+max(0.0,d))/14;loss=(loss*13+max(0.0,-d))/14}
 val rsi=if(loss==0.0){if(gain==0.0)50.0 else 100.0}else 100-100/(1+gain/loss)
 val tr=b.mapIndexed{i,x->if(i==0)x.high-x.low else max(x.high-x.low,max(abs(x.high-b[i-1].close),abs(x.low-b[i-1].close)))}
 var atr=tr.take(10).average();var upper=(b[9].high+b[9].low)/2+3*atr;var lower=(b[9].high+b[9].low)/2-3*atr;var bull=false
 for(i in 10 until b.size){atr=(atr*9+tr[i])/10;val mid=(b[i].high+b[i].low)/2;val u=mid+3*atr;val l=mid-3*atr;upper=if(u<upper||b[i-1].close>upper)u else upper;lower=if(l>lower||b[i-1].close<lower)l else lower;bull=if(bull)b[i].close>=lower else b[i].close>upper}
 val tz=java.util.TimeZone.getTimeZone("Asia/Kolkata");val fmt=java.text.SimpleDateFormat("yyyyMMdd",java.util.Locale.US).apply{timeZone=tz};val day=fmt.format(java.util.Date(b.last().time));val session=b.filter{fmt.format(java.util.Date(it.time))==day};val vol=session.sumOf{it.volume}
 return Technical(ema(20),ema(50),rsi,if(vol>0)session.sumOf{(it.high+it.low+it.close)/3*it.volume}/vol else null,if(bull)lower else upper,bull,100*(b.last().close/b[b.size-11].close-1))
 }
 data class Quote(val sector:String,val last:Double,val previous:Double)
 data class Breadth(val advances:Int,val declines:Int,val unchanged:Int,val sectorReturns:Map<String,Double>)
 fun breadth(quotes:List<Quote>):Breadth {val q=quotes.filter{it.last.isFinite()&&it.previous.isFinite()&&it.previous>0&&it.last>0};return Breadth(q.count{it.last>it.previous},q.count{it.last<it.previous},q.count{it.last==it.previous},q.groupBy{it.sector}.mapValues{(_,v)->v.map{100*(it.last/it.previous-1)}.average()})}
 data class Range(val low:Double,val high:Double,val straddleLow:Double,val straddleHigh:Double)
 fun range(spot:Double,iv:Double,now:Long,expiry:Long,strike:Double,call:Double,put:Double):Range {require(spot>0&&iv>=0&&expiry>now&&strike>0&&call>=0&&put>=0&&listOf(spot,iv,strike,call,put).all{it.isFinite()});val move=spot*iv*sqrt((expiry-now)/31557600000.0);return Range(spot-move,spot+move,strike-call-put,strike+call+put)}
 fun alerts(delta:Double?,used:Double?,available:Double?,pnl:Double?,lossLimit:Double,deltaLimit:Double,marginLimit:Double,spot:Double?,lower:Double?,upper:Double?):List<String>{val a=mutableListOf<String>();if(delta!=null&&abs(delta)>deltaLimit)a.add("Net delta exceeds configured limit");if(used!=null&&available!=null&&used>=0&&available>=0&&used+available>0&&used/(used+available)>=marginLimit)a.add("Margin utilisation threshold breached");if(pnl!=null&&lossLimit>0&&pnl<=-lossLimit)a.add("Loss threshold breached");if(spot!=null&&lower!=null&&upper!=null&&(spot<=lower||spot>=upper))a.add("Review strikes: configured range breached");return a}
}