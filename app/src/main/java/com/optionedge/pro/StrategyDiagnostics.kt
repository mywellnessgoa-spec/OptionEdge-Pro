package com.optionedge.pro
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import kotlin.math.*
@Composable fun DiagnosticCard(title:String,content:@Composable ()->Unit){
 var open by remember{mutableStateOf(false)}
 ElevatedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){TextButton({open=!open},modifier=Modifier.fillMaxWidth()){Text(title,modifier=Modifier.weight(1f));Text(if(open)"−"else "+")};if(open)content()}}
}
@Composable fun StrategyDiagnostics(legs:List<OptionLeg>,chain:List<Pair<Double,JSONObject>>,spot:Double,iv:Double,days:Double,market:String){
 fun quote(l:OptionLeg)=chain.firstOrNull{it.first==l.strike}?.second?.optJSONObject(if(l.call)"ce"else "pe")
 fun fmt(v:Double)=if(v.isFinite())"%.2f".format(v)else if(v>0)"Unlimited"else if(v<0)"Unbounded loss"else "Unavailable"
 DiagnosticCard("P&L and breakeven"){
 if(legs.isEmpty())Text("Select a strategy")else{
 val marks=legs.map{quote(it)?.optDouble("last_price")?:Double.NaN}
 Text("Mark-to-market P&L: "+if(marks.all{it.isFinite()&&it>0})fmt(legs.indices.sumOf{i->(marks[i]-legs[i].premium)*legs[i].quantity*(if(legs[i].buy)1 else -1)})else "Unavailable")
 val bounds=RiskEngine.bounds(legs);Text("Expiry minimum / maximum: "+fmt(bounds.first)+" / "+fmt(bounds.second))
 val knots=(listOf(0.0)+legs.map{it.strike}).distinct().sorted();val roots=mutableListOf<Double>()
 knots.zipWithNext().forEach{(a,b)->val x=RiskEngine.payoff(legs,a);val y=RiskEngine.payoff(legs,b);if(x==0.0)roots.add(a);if(x*y<0)roots.add(a-x*(b-a)/(y-x))}
 val last=knots.last();val p=RiskEngine.payoff(legs,last);val slope=legs.filter{it.call}.sumOf{if(it.buy)it.quantity else -it.quantity};if(p==0.0)roots.add(last);if(slope!=0&&-p/slope>0)roots.add(last-p/slope)
 Text("Breakevens: "+roots.distinct().joinToString{fmt(it)}.ifBlank{"None found"});if(spot>0)Text("Distance: "+roots.distinct().joinToString{fmt((it/spot-1)*100)+"%"})
 if(spot>0)InteractivePayoff(legs,spot,iv,days,chain)
 }}
 DiagnosticCard("OI analysis"){
 val stats=runCatching{MarketAnalytics.stats(chain)}.getOrNull();Text("PCR: "+(stats?.pcr?.let{fmt(it)}?:"Unavailable"));Text("Max pain: "+(stats?.maxPain?.let{fmt(it)}?:"Unavailable"))
 val rows=chain.sortedBy{abs(it.first-spot)}.take(11).sortedBy{it.first};val pairs=rows.map{r->listOf("pe","ce").map{r.second.optJSONObject(it)?.optDouble("oi")?.takeIf{v->v.isFinite()&&v>=0}?:0.0}}
 val maxOi=pairs.flatten().maxOrNull()?:0.0
 if(maxOi>0){Canvas(Modifier.fillMaxWidth().height(120.dp)){val w=size.width/rows.size; pairs.forEachIndexed{i,p->p.forEachIndexed{j,v->val h=(v/maxOi*size.height).toFloat();drawRect(if(j==0)Color(0xff34d399)else Color(0xfff87171),Offset(i*w+j*w/2,size.height-h),androidx.compose.ui.geometry.Size(w/2-1,h))}}};Text("Green PE / red CE · "+rows.joinToString{it.first.toInt().toString()})}
 Text("OI change requires previous snapshot; OI is not confirmed support or resistance.")
 }
 DiagnosticCard("Greeks analysis"){
 if(legs.isEmpty())Text("Select a strategy")else listOf("delta","gamma","theta","vega").forEach{g->val values=legs.map{quote(it)?.optJSONObject("greeks")?.optDouble(g)?:Double.NaN};Text(g.replaceFirstChar{it.uppercase()}+": "+if(values.all{it.isFinite()})fmt(legs.indices.sumOf{i->values[i]*legs[i].quantity*(if(legs[i].buy)1 else -1)})else "Unavailable");legs.forEachIndexed{i,l->Text(l.strike.toString()+(if(l.call)" CE: "else " PE: ")+fmt(values[i]),style=MaterialTheme.typography.labelSmall)}}
 }
 DiagnosticCard("Market outlook"){Text(market);if(spot>0&&iv>0&&days>=0){val r=RiskEngine.range(spot,iv,days);Text("Scenario ±1 SD: "+fmt(spot-r)+" – "+fmt(spot+r))};Text("Range uses scenario IV and time, not a forecast.")}
 DiagnosticCard("Risk assessment"){if(legs.isNotEmpty()&&spot>0)listOf(-5,-3,-1,0,1,3,5).forEach{p->Text("$p% expiry scenario: "+fmt(RiskEngine.payoff(legs,spot*(1+p/100.0))))};Text("Broker margin and liquidity not verified")}
}
