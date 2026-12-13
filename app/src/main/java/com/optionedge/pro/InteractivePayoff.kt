package com.optionedge.pro
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import kotlin.math.*
@Composable
fun InteractivePayoff(legs:List<OptionLeg>,spot:Double,iv:Double,days:Double,chain:List<Pair<Double,JSONObject>>){
 var range by remember{mutableFloatStateOf(6f)}
 var cursor by remember(spot){mutableFloatStateOf(.5f)}
 var showOi by remember{mutableStateOf(true)}
 val lo=spot*(1-range/100);val hi=spot*(1+range/100)
 val price=lo+(hi-lo)*cursor
 val expiry=RiskEngine.payoff(legs,price);val model=RiskEngine.model(legs,price,iv,days)
 val samples=(0..160).map{lo+(hi-lo)*it/160}
 val ex=samples.map{RiskEngine.payoff(legs,it)};val md=samples.map{RiskEngine.model(legs,it,iv,days)}
 val scale=max(1.0,(ex+md).maxOf{abs(it)})
 val green=Color(0xff24a86b);val red=Color(0xffd65b59);val blue=Color(0xff4298ed)
 val grid=MaterialTheme.colorScheme.outlineVariant
 val sd=RiskEngine.range(spot,iv,days)
 val nearest=chain.minByOrNull{abs(it.first-price)}
 ElevatedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp)){
 Text("Scenario price %.2f (%+.2f%%)".format(price,(price/spot-1)*100),style=MaterialTheme.typography.titleMedium)
 Text("Target date: ₹%.2f".format(model),color=if(model>=0)green else red)
 Text("Expiry: ₹%.2f".format(expiry),color=if(expiry>=0)green else red)
 nearest?.let{Text("OI at "+it.first+" • Call "+(it.second.optJSONObject("ce")?.optLong("oi")?:0)+" • Put "+(it.second.optJSONObject("pe")?.optLong("oi")?:0))}
 }}
 Row{Text("OI overlay",Modifier.weight(1f));Switch(showOi,{showOi=it})}
 Canvas(Modifier.fillMaxWidth().height(330.dp).pointerInput(Unit){detectTapGestures{cursor=(it.x/size.width).coerceIn(0f,1f)}}.pointerInput(Unit){detectDragGestures{change,_->change.consume();cursor=(change.position.x/size.width).coerceIn(0f,1f)}}){
 val mid=size.height/2
 fun x(p:Double)=((p-lo)/(hi-lo)*size.width).toFloat()
 fun y(p:Double)=mid-(p/scale*mid*.88).toFloat()
 for(i in -2..2){val xx=x(spot+i*sd);if(xx in 0f..size.width)drawLine(grid,Offset(xx,0f),Offset(xx,size.height),1f)}
 for(i in 0..4){val yy=size.height*i/4;drawLine(grid,Offset(0f,yy),Offset(size.width,yy),1f)}
 if(showOi){val visible=chain.filter{it.first in lo..hi};val maxOi=visible.maxOfOrNull{max(it.second.optJSONObject("ce")?.optLong("oi")?:0,it.second.optJSONObject("pe")?.optLong("oi")?:0)}?:0
 if(maxOi>0){val w=(size.width/max(1,visible.size)/3).coerceIn(1f,12f);visible.forEach{r->listOf("ce","pe").forEachIndexed{i,cp->val h=((r.second.optJSONObject(cp)?.optLong("oi")?:0).toDouble()/maxOi*mid*.85).toFloat();drawRect(if(i==0)red.copy(alpha=.45f) else green.copy(alpha=.45f),Offset(x(r.first)+(i-1)*w,mid-h),Size(w,h))}}}}
 drawLine(grid,Offset(0f,mid),Offset(size.width,mid),2f)
 drawLine(red,Offset(x(spot),0f),Offset(x(spot),size.height),1f)
 for(i in 1..160){drawLine(if(ex[i]>=0)green else red,Offset(x(samples[i-1]),y(ex[i-1])),Offset(x(samples[i]),y(ex[i])),3f);drawLine(blue,Offset(x(samples[i-1]),y(md[i-1])),Offset(x(samples[i]),y(md[i])),3f)}
 val cx=x(price);drawLine(Color.Gray,Offset(cx,0f),Offset(cx,size.height),2f);drawCircle(if(expiry>=0)green else red,6f,Offset(cx,y(expiry)));drawCircle(blue,5f,Offset(cx,y(model)))
 }
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text("%.0f".format(lo));Text("Spot %.0f".format(spot));Text("%.0f".format(hi))}
 Text("Green/red: expiry • Blue: target date")
 Text("±1 SD %.0f / %.0f • ±2 SD %.0f / %.0f".format(spot-sd,spot+sd,spot-2*sd,spot+2*sd))
 Text("Price range ±%.1f%%".format(range));Slider(range,{range=it},valueRange=1f..25f)
 Text("Drag across chart to inspect price and P&L")
}