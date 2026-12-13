package com.optionedge.pro
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import kotlin.math.*
data class ChainObservation(val key:String,val time:Long,val rows:List<Pair<Double,JSONObject>>)
@Composable fun AnalysePanel(mode:String, rows:List<Pair<Double,JSONObject>>, spot:Double, history:List<ChainObservation>, technical:String, refresh:()->Unit, choose:()->Unit){
 var strike by remember(mode){mutableStateOf<Double?>(null)}
 var second by remember(mode){mutableStateOf<Double?>(null)}
 var side by remember(mode){mutableStateOf("ce")}
 fun number(j:JSONObject?,k:String)=j?.optDouble(k)?.takeIf{it.isFinite()}
 fun value(r:Pair<Double,JSONObject>,s:String,k:String)=number(r.second.optJSONObject(s),k)
 fun fmt(x:Double?)=x?.let{"%.2f".format(it)}?:"—"
 Row{TextButton(choose){Text("Instrument / expiry")};TextButton(refresh){Text("Refresh snapshot")}}
 if(mode=="Technical signals"){Text(technical.ifBlank{"No completed candle analysis"});return}
 if(rows.isEmpty()){Text("Select an instrument and expiry, then retrieve a Dhan option-chain snapshot.");return}
 val near=rows.sortedBy{abs(it.first-spot)}.take(21).sortedBy{it.first}
 val k=strike?:near.minByOrNull{abs(it.first-spot)}!!.first
 val k2=second?:k
 val r=rows.firstOrNull{it.first==k}
 if(mode in listOf("Multi-strike OI","Options price history","Straddle / strangle","IV history")){
 Text("First strike")
 Row(Modifier.horizontalScroll(rememberScrollState())){near.forEach{p->FilterChip(k==p.first,{strike=p.first},{Text(p.first.toString())})}}
 if(mode in listOf("Multi-strike OI","Straddle / strangle")){Text("Second strike");Row(Modifier.horizontalScroll(rememberScrollState())){near.forEach{p->FilterChip(k2==p.first,{second=p.first},{Text(p.first.toString())})}}}
 if(mode!="Straddle / strangle")Row{listOf("ce","pe").forEach{s->FilterChip(side==s,{side=s},{Text(s.uppercase())})}}
 val field=when(mode){"Multi-strike OI"->"oi";"IV history"->"implied_volatility";else->"last_price"}
 val points=history.mapNotNull{h->val a=h.rows.firstOrNull{it.first==k}?:return@mapNotNull null;val b=h.rows.firstOrNull{it.first==k2};val v=if(mode=="Straddle / strangle"){val c=value(a,"ce",field);val p=b?.let{value(it,"pe",field)};if(c!=null&&p!=null)c+p else null}else value(a,side,field);v?.let{h.time to it}}
 Text("Recorded snapshots: "+points.size+" · session only")
 if(points.size<2)Text("Refresh at a later time to collect another observation.")else SeriesPlot(points,Color(0xff2dd4bf))
 if(mode=="Multi-strike OI"){val p2=history.mapNotNull{h->h.rows.firstOrNull{it.first==k2}?.let{value(it,side,field)}?.let{h.time to it}};Text("Second strike "+k2);if(p2.size>=2)SeriesPlot(p2,Color(0xff60a5fa))}
 Text("Latest: "+fmt(points.lastOrNull()?.second));return
 }
 if(mode=="Weekly range"){val a=near.minByOrNull{abs(it.first-spot)}!!;val c=value(a,"ce","last_price");val p=value(a,"pe","last_price");val ci=value(a,"ce","implied_volatility");val pi=value(a,"pe","implied_volatility");Text("ATM strike "+a.first);Text("ATM IV CE / PE: "+fmt(ci)+" / "+fmt(pi));if(c!=null&&p!=null){Text("Straddle "+fmt(c+p));Text("Expiry breakevens "+fmt(a.first-c-p)+" – "+fmt(a.first+c+p))};Text("Breakevens exclude costs; not a forecast.");return}
 val field=if(mode=="IV skew")"implied_volatility" else "oi"
 if(mode=="Chain screener"){Text("Highest combined OI strikes");rows.mapNotNull{p->val c=value(p,"ce","oi");val q=value(p,"pe","oi");if(c!=null&&q!=null)p.first to c+q else null}.sortedByDescending{it.second}.take(10).forEach{Text(it.first.toString()+" · "+fmt(it.second))};return}
 val maxV=near.flatMap{listOfNotNull(value(it,"ce",field),value(it,"pe",field))}.maxOrNull()?.coerceAtLeast(1.0)?:1.0
 Text(if(mode=="IV skew")"Call / put implied volatility by strike" else "Call / put open interest by strike")
 near.forEach{p->val c=value(p,"ce",field);val q=value(p,"pe",field);Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(fmt(c));Text(p.first.toString());Text(fmt(q))};Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){LinearProgressIndicator(progress={((c?:0.0)/maxV).toFloat().coerceIn(0f,1f)},modifier=Modifier.weight(1f),color=Color(0xfff87171));LinearProgressIndicator(progress={((q?:0.0)/maxV).toFloat().coerceIn(0f,1f)},modifier=Modifier.weight(1f),color=Color(0xff34d399))}}
}
@Composable private fun SeriesPlot(points:List<Pair<Long,Double>>,color:Color){
 val lo=points.minOf{it.second};val hi=points.maxOf{it.second};val start=points.first().first;val span=(points.last().first-start).coerceAtLeast(1)
 Text("%.2f – %.2f".format(lo,hi))
 Canvas(Modifier.fillMaxWidth().height(140.dp)){fun xy(p:Pair<Long,Double>)=Offset(((p.first-start).toDouble()/span*size.width).toFloat(),size.height-((p.second-lo)/(hi-lo).coerceAtLeast(0.000001)*size.height).toFloat())
 points.zipWithNext().forEach{(a,b)->drawLine(color,xy(a),xy(b),strokeWidth=3f)}}
 Text(java.util.Date(start).toString()+" → "+java.util.Date(points.last().first),style=MaterialTheme.typography.labelSmall)
}
