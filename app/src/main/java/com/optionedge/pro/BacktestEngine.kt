package com.optionedge.pro
import kotlin.math.*
object BacktestEngine {
 data class Bar(val time:Long,val open:Double,val high:Double,val low:Double,val close:Double,val signal:Int=0)
 data class Result(val trades:Int,val wins:Int,val net:Double,val drawdown:Double)
 fun run(bars:List<Bar>,stop:Double,target:Double,quantity:Int,cost:Double):Result{
 require(stop>0&&target>0&&quantity>0&&cost>=0)
 require(bars.zipWithNext().all{it.first.time<it.second.time})
 var side=0;var entry=0.0;var net=0.0;var peak=0.0;var dd=0.0;var n=0;var wins=0
 fun close(price:Double){val p=(price-entry)*side*quantity-cost;net+=p;n++;if(p>0)wins++;peak=max(peak,net);dd=max(dd,peak-net);side=0}
 for(i in 1 until bars.size){val b=bars[i];if(side==0&&bars[i-1].signal in listOf(-1,1)){side=bars[i-1].signal;entry=b.open}
 if(side!=0){val s=entry-side*stop;val t=entry+side*target
 if(side==1){if(b.open<=s)close(b.open) else if(b.open>=t)close(b.open) else if(b.low<=s)close(s) else if(b.high>=t)close(t)}
 else{if(b.open>=s)close(b.open) else if(b.open<=t)close(b.open) else if(b.high>=s)close(s) else if(b.low<=t)close(t)}
 }}
 if(side!=0)close(bars.last().close)
 return Result(n,wins,net,dd)
 }
 fun sweep(bars:List<Bar>,stops:List<Double>,targets:List<Double>,quantity:Int,cost:Double)=stops.flatMap{s->targets.map{t->Triple(s,t,run(bars,s,t,quantity,cost))}}.sortedByDescending{it.third.net}
}