package com.optionedge.pro
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import kotlin.math.*
@Composable fun AiReviewPanel(original:List<OptionLeg>,chain:List<Pair<Double,JSONObject>>,spot:Double,iv:Double,days:Double,lot:Int,onReview:(List<OptionLeg>,String)->Unit,onApply:((List<OptionLeg>)->Unit)?=null){
 val edits=remember(original,chain){mutableStateListOf<OptionLeg>().apply{addAll(original)}}
 var template by remember{mutableStateOf(false)}
 var question by remember{mutableStateOf("")}
 var status by remember{mutableStateOf("")}
 var scenario by remember{mutableStateOf(0f)}
 var vol by remember(iv){mutableStateOf((iv*100).toFloat().coerceIn(5f,80f))}
 var time by remember(days){mutableStateOf(days.toFloat().coerceIn(0f,30f))}
 var mode by remember{mutableStateOf("Expiry")}
 fun validate():Boolean=edits.isNotEmpty()&&lot>0&&edits.all{l->l.quantity>0&&l.quantity%lot==0&&l.premium.isFinite()&&l.premium>0&&chain.any{it.first==l.strike&&it.second.optJSONObject(if(l.call)"ce"else "pe")?.optDouble("last_price")?.let{p->p.isFinite()&&p>0&&abs(p-l.premium)<0.000001}==true}}
 fun quote(l:OptionLeg,k:Double):OptionLeg?=chain.firstOrNull{it.first==k}?.second?.optJSONObject(if(l.call)"ce"else "pe")?.optDouble("last_price")?.takeIf{it.isFinite()&&it>0}?.let{l.copy(strike=k,premium=it)}
 ElevatedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
 Text("Interactive AI review",style=MaterialTheme.typography.titleLarge)
 Text("Edit alternative · original remains unchanged")
 Row{TextButton({edits.clear();edits.addAll(original)}){Text("Reset")};TextButton({template=true},enabled=chain.isNotEmpty()&&lot>0){Text("Templates")};TextButton({for(i in edits.indices){quote(edits[i],edits[i].strike)?.let{edits[i]=it}}}){Text("Reprice")}}
 if(template)AlertDialog(onDismissRequest={template=false},title={Text("Select alternative")},text={Column{MarketAnalytics.templates.keys.take(8).forEach{n->TextButton({runCatching{MarketAnalytics.build(n,chain,spot,lot)}.onSuccess{edits.clear();edits.addAll(it)}.onFailure{status=it.message.orEmpty()};template=false}){Text(n)}}}},confirmButton={TextButton({template=false}){Text("Close")}})
 edits.toList().forEachIndexed{i,l->Text((if(l.buy)"BUY "else "SELL ")+l.strike+(if(l.call)" CE"else " PE")+" × "+l.quantity+" @ "+l.premium);Row{TextButton({edits[i]=l.copy(buy=!l.buy)}){Text("Flip")};TextButton({if(l.quantity>lot&&lot>0)edits[i]=l.copy(quantity=l.quantity-lot)}){Text("−Lot")};TextButton({if(lot>0&&l.quantity<=100000-lot)edits[i]=l.copy(quantity=l.quantity+lot)}){Text("+Lot")};TextButton({edits.removeAt(i)}){Text("Remove")}};Row{TextButton({chain.map{it.first}.filter{it<l.strike}.maxOrNull()?.let{quote(l,it)}?.let{edits[i]=it}}){Text("Strike −")};TextButton({chain.map{it.first}.filter{it>l.strike}.minOrNull()?.let{quote(l,it)}?.let{edits[i]=it}}){Text("Strike +")}}}
 if(edits.isNotEmpty()&&spot.isFinite()&&spot>0){
 Row{listOf("Expiry","Target date").forEach{m->FilterChip(mode==m,{mode=m},{Text(m)})}}
 val xs=(0..100).map{spot*(0.9+it*0.002)}
 fun value(ls:List<OptionLeg>,x:Double)=if(mode=="Expiry")RiskEngine.payoff(ls,x)else RiskEngine.model(ls,x,vol/100.0,time.toDouble())
 val a=xs.map{value(original,it)};val b=xs.map{value(edits,it)};val low=min(0.0,(a+b).minOrNull()?:0.0);val high=max(0.0,(a+b).maxOrNull()?:0.0)
 Canvas(Modifier.fillMaxWidth().height(180.dp)){fun y(v:Double):Float { return size.height*((high-v)/max(1.0,high-low)).toFloat() }
drawLine(Color.Gray,Offset(0f,y(0.0)),Offset(size.width,y(0.0)));listOf(a to Color(0xff60a5fa),b to Color(0xff34d399)).forEach{(v,c)->for(i in 0 until 100)drawLine(c,Offset(size.width*i/100,y(v[i])),Offset(size.width*(i+1)/100,y(v[i+1])),2.dp.toPx())};val x=size.width*(scenario+10)/20;drawLine(Color(0xfffbbf24),Offset(x,0f),Offset(x,size.height))}
 Text("Blue original · Green alternative · Yellow scenario")
 Text("Scenario spot %.2f".format(spot*(1+scenario/100)));Slider(scenario,{scenario=it},valueRange=-10f..10f)
 Text("Original / alternative P&L: %.0f / %.0f".format(value(original,spot*(1+scenario/100)),value(edits,spot*(1+scenario/100))))
 Text("IV %.1f%%".format(vol));Slider(vol,{vol=it},valueRange=5f..80f);Text("Days %.1f".format(time));Slider(time,{time=it},valueRange=0f..30f)
 Text("Original expiry bounds "+RiskEngine.bounds(original));Text("Alternative expiry bounds "+RiskEngine.bounds(edits))
 }
 OutlinedTextField(question,{question=it},label={Text("Follow-up constraints")},modifier=Modifier.fillMaxWidth())
 Button({if(validate())onReview(edits.toList(),question+"; scenario IV "+vol+"%; days "+time+"; spot change "+scenario+"%")else status="Reprice all legs using matching chain and verify lot size"},modifier=Modifier.fillMaxWidth()){Text("Review modified strategy")}
 if(onApply!=null)OutlinedButton({if(validate())onApply(edits.toList())else status="Invalid quotes or lot size"},modifier=Modifier.fillMaxWidth()){Text("Apply to draft only")}
 Text(status);Text("Model only · no margin verification or automatic orders")
 }}
}
