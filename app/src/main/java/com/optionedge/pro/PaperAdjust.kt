package com.optionedge.pro
import android.content.SharedPreferences
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*
object PaperAdjust {
 fun encode(ls:List<OptionLeg>)=JSONArray().apply{ls.forEach{put(JSONObject().put("strike",it.strike).put("premium",it.premium).put("qty",it.quantity).put("call",it.call).put("buy",it.buy))}}
 fun decode(a:JSONArray)=(0 until a.length()).map{val j=a.getJSONObject(it);OptionLeg(j.getDouble("strike"),j.getDouble("premium"),j.getInt("qty"),j.getBoolean("call"),j.getBoolean("buy"))}
 fun load(p:SharedPreferences,key:String)=runCatching{JSONObject(p.getString("paper."+key,"{}")!!)}.getOrDefault(JSONObject())
 fun save(p:SharedPreferences,key:String,j:JSONObject){p.edit().putString("paper."+key,j.toString()).apply()}
 fun marks(ls:List<OptionLeg>,rows:List<Pair<Double,JSONObject>>):List<OptionLeg>? {
 val result=ls.map{l->val q=rows.firstOrNull{it.first==l.strike}?.second?.optJSONObject(if(l.call)"ce"else "pe")?.optDouble("last_price");if(q==null||!q.isFinite()||q<=0)return null;l.copy(premium=q)}
 return result
 }
 fun pnl(ls:List<OptionLeg>,marks:List<OptionLeg>)=ls.indices.sumOf{i->(marks[i].premium-ls[i].premium)*ls[i].quantity*(if(ls[i].buy)1 else -1)}
 fun tick(p:SharedPreferences,key:String,rows:List<Pair<Double,JSONObject>>,spot:Double,at:Long){
 val j=load(p,key);if(!j.optBoolean("armed")||at<=j.optLong("last")||System.currentTimeMillis()-at !in 0..60000)return
 val ls=decode(j.getJSONArray("legs"));val m=marks(ls,rows)?:return;val realized=j.optDouble("realized",0.0);val total=realized+pnl(ls,m)
 val spread=m.sumOf{it.premium*(if(it.buy)1 else -1)};val spreadMode=j.optBoolean("spreadMode");val reason=when{spreadMode&&spread<=j.getDouble("stopSpreadValue")->"Spread stop";spreadMode&&spread>=j.getDouble("targetSpreadValue")->"Spread target";total<=-j.getDouble("loss")->"Loss threshold";total>=j.getDouble("profit")->"Profit threshold";!spreadMode&&spot<=j.getDouble("lower")->"Lower spot trigger";!spreadMode&&spot>=j.getDouble("upper")->"Upper spot trigger";else->""}
 j.put("last",at).put("pnl",total)
 if(reason.isNotBlank()){
 val history=j.optJSONArray("history")?:JSONArray();val alternative=if(reason.contains("spot")&&j.optInt("count")==0)decode(j.getJSONArray("alternative"))else emptyList()
 val next=marks(alternative,rows)?:return
 val bound=RiskEngine.bounds(next).first+total
 val accepted=next.isNotEmpty()&&bound.isFinite()&&bound>=-j.getDouble("loss")
 val fills=JSONArray();m.forEach{fills.put(JSONObject().put("action",if(it.buy)"SELL"else "BUY").put("strike",it.strike).put("call",it.call).put("qty",it.quantity).put("price",it.premium))}
 if(accepted)next.forEach{fills.put(JSONObject().put("action",if(it.buy)"BUY"else "SELL").put("strike",it.strike).put("call",it.call).put("qty",it.quantity).put("price",it.premium))}
 history.put(JSONObject().put("at",at).put("reason",reason).put("pnl",total).put("action",if(accepted)"Replace virtual basket"else "Close virtual basket").put("fills",fills))
 j.put("history",history).put("realized",total).put("legs",encode(if(accepted)next else emptyList())).put("count",j.optInt("count")+1).put("armed",accepted)
 }
 save(p,key,j)
 }
}
@Composable fun PaperAdjustPanel(prefs:SharedPreferences,key:String,original:List<OptionLeg>,rows:List<Pair<Double,JSONObject>>,spot:Double,at:Long,lot:Int){
 var state by remember(key){mutableStateOf(PaperAdjust.load(prefs,key))}
 var loss by remember{mutableStateOf("5000")};var profit by remember{mutableStateOf("10000")}
 var lower by remember(key){mutableStateOf((spot*0.99).toString())};var upper by remember(key){mutableStateOf((spot*1.01).toString())}
 var objective by remember{mutableStateOf("Reduce loss")};var template by remember{mutableStateOf("Iron condor")};var status by remember{mutableStateOf("")}
 LaunchedEffect(key,at){state=PaperAdjust.load(prefs,key)}
 val armed=state.optBoolean("armed")
 ElevatedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
 Text("Paper Auto Adjust",style=MaterialTheme.typography.titleLarge);Text(if(armed)"ARMED · virtual orders only"else "Not armed · virtual orders only")
 Text("Paper P&L: "+state.optDouble("pnl",0.0));Text("Foreground snapshots only · no real orders")
 if(!armed){
 listOf("Reduce loss","Maximize profit","Balanced").forEach{v->FilterChip(objective==v,{objective=v},{Text(v)})}
 OutlinedTextField(loss,{loss=it},label={Text("Maximum loss ₹")});OutlinedTextField(profit,{profit=it},label={Text("Profit exit ₹")});OutlinedTextField(lower,{lower=it},label={Text("Lower spot trigger")});OutlinedTextField(upper,{upper=it},label={Text("Upper spot trigger")})
 Text("Replacement template");listOf("Iron condor","Bull put spread","Bear call spread","Long strangle").forEach{v->FilterChip(template==v,{template=v},{Text(v)})}
 val alt=runCatching{MarketAnalytics.build(template,rows,spot,lot)}.getOrDefault(emptyList())
 if(alt.isNotEmpty()){Text("Replacement expiry bounds "+RiskEngine.bounds(alt));InteractivePayoff(alt,spot,0.15,0.0,rows)}
 Button({runCatching{
 val l=loss.toDouble();val p=profit.toDouble();val lo=lower.toDouble();val hi=upper.toDouble()
 require(listOf(l,p,lo,hi,spot).all{it.isFinite()}&&l>0&&p>0&&lo>0&&lo<spot&&hi>spot)
 require(System.currentTimeMillis()-at in 0..60000&&original.isNotEmpty()&&lot>0&&original.all{it.quantity>0&&it.quantity%lot==0})
 val start=PaperAdjust.marks(original,rows)?:error("Missing quotes");require(alt.isNotEmpty())
 val old=RiskEngine.bounds(start);val next=RiskEngine.bounds(alt);require(next.first.isFinite()&&next.first>=-l)
 require(objective!="Reduce loss"||next.first>=old.first){"Alternative does not reduce maximum loss"}
 require(objective!="Maximize profit"||next.second>old.second){"Alternative does not increase maximum profit"}
 val j=JSONObject().put("armed",true).put("legs",PaperAdjust.encode(start)).put("alternative",PaperAdjust.encode(alt)).put("loss",l).put("profit",p).put("lower",lo).put("upper",hi).put("last",at).put("realized",0).put("pnl",0).put("count",0).put("history",state.optJSONArray("history")?:JSONArray());PaperAdjust.save(prefs,key,j);state=j;status="Paper plan armed at snapshot marks"
 }.onFailure{status=it.message?:"Invalid plan"}},modifier=Modifier.fillMaxWidth()){Text("Arm paper plan")}
 }else Button({state.put("armed",false);PaperAdjust.save(prefs,key,state);state=JSONObject(state.toString());status="Paused; virtual positions retained"}){Text("Disarm / kill switch")}
 Text(status);val h=state.optJSONArray("history")?:JSONArray();Text("Execution history");for(i in maxOf(0,h.length()-10) until h.length())Text(h.getJSONObject(i).toString(2),style=MaterialTheme.typography.labelSmall)
 Text("Simulated LTP fills; excludes fees, slippage, liquidity and margin. Thresholds are not guaranteed loss limits.")
 }}
}
