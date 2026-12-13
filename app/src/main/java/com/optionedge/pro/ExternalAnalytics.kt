package com.optionedge.pro
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.json.JSONObject
@Composable fun ExternalAnalytics(mode:String, context:android.content.Context, selected:String, contract:String, client:String, token:String, rows:List<Pair<Double,JSONObject>>, segment:String, choose:()->Unit){
 val prefs=context.getSharedPreferences("analytics",0)
 var url by remember(mode){mutableStateOf(prefs.getString("url_"+mode,"")?:"")}
 var key by remember(mode){mutableStateOf("")}
 var status by remember(mode){mutableStateOf("")}
 var data by remember(mode){mutableStateOf<JSONObject?>(null)}
 var busy by remember(mode){mutableStateOf(false)}
 var watch by remember{mutableStateOf(prefs.getStringSet("watch",emptySet())!!.toSet())}
 var strike by remember(contract){mutableStateOf("")}
 var side by remember{mutableStateOf("ce")}
 var candles by remember(contract){mutableStateOf<List<DashboardAnalytics.Bar>>(emptyList())}
 if(mode=="Watchlist"){
 TextButton({choose()}){Text("Choose instrument")}
 Button({watch=watch+selected;prefs.edit().putStringSet("watch",watch).apply()}){Text("Add "+selected)}
 watch.sorted().forEach{name->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(name);TextButton({watch=watch-name;prefs.edit().putStringSet("watch",watch).apply()}){Text("Remove")}}};return
 }
 if(mode=="Historical option candles"){
 TextButton(choose){Text("Choose instrument / expiry")}
 OutlinedTextField(strike,{strike=it;candles=emptyList()},label={Text("Strike from selected chain")},singleLine=true)
 Row{listOf("ce","pe").forEach{s->FilterChip(side==s,{side=s;candles=emptyList()},{Text(s.uppercase())})}}
 Button({val id=rows.firstOrNull{it.first==strike.toDoubleOrNull()}?.second?.optJSONObject(side)?.optString("security_id").orEmpty();val seg=when(segment){"NSE_EQ"->"NSE_FNO";"BSE_EQ"->"BSE_FNO";else->""};if(id.isBlank()||seg.isBlank()){status="Contract ID or supported exchange unavailable; currently NSE/BSE stock options only"}else{busy=true;val c=client;val t=token;Thread{val result=runCatching{BrokerClient.optionCandles(c,t,id,seg,"OPTSTK")};android.os.Handler(android.os.Looper.getMainLooper()).post{candles=result.getOrDefault(emptyList());status=result.exceptionOrNull()?.message?:"Completed 5-minute candles: "+candles.size;busy=false}}.start()}},enabled=!busy&&token.isNotBlank()){Text("Load 5-minute candles")}
 Text(status);if(candles.isNotEmpty()){val bars=candles.takeLast(80);val lo=bars.minOf{it.low};val hi=bars.maxOf{it.high};Text("Range %.2f – %.2f".format(lo,hi));Canvas(Modifier.fillMaxWidth().height(220.dp)){val w=size.width/bars.size;fun y(v:Double):Float=size.height-((v-lo)/(hi-lo).coerceAtLeast(.00001)*size.height).toFloat()
 bars.forEachIndexed{i,b->val x=(i+.5f)*w;val color=if(b.close>=b.open)Color(0xff34d399)else Color(0xfff87171);drawLine(color,Offset(x,y(b.high)),Offset(x,y(b.low)),strokeWidth=1f);drawRect(color,Offset(x-w*.3f,minOf(y(b.open),y(b.close))),Size(w*.6f,kotlin.math.abs(y(b.open)-y(b.close)).coerceAtLeast(1f)))}};Text(java.util.Date(bars.first().time).toString()+" – "+java.util.Date(bars.last().time))};return
 }
 if(mode=="Participant OI"){
 Button({busy=true;data=null;Thread{val result=runCatching{PublicReports.participant()};android.os.Handler(android.os.Looper.getMainLooper()).post{data=result.getOrNull();status=result.exceptionOrNull()?.message?:"Latest available daily report";busy=false}}.start()},enabled=!busy){Text("Refresh NSE participant report")}
 }
 Text("Connect a licensed HTTPS data provider. Expected JSON: source, asOf, rows (array of objects).")
 OutlinedTextField(url,{url=it;data=null},label={Text("Dataset HTTPS URL")},singleLine=true)
 OutlinedTextField(key,{key=it},label={Text("Provider bearer key")},visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation())
 Button({val u=url;val k=key;prefs.edit().putString("url_"+mode,u).apply();busy=true;data=null;Thread{val result=runCatching{JSONObject(BrokerClient.signal(u,k)).also{require(it.getString("source").isNotBlank());require(it.getString("asOf").isNotBlank());it.getJSONArray("rows")}};android.os.Handler(android.os.Looper.getMainLooper()).post{data=result.getOrNull();status=result.exceptionOrNull()?.message?:"Dataset received";busy=false}}.start()},enabled=!busy&&url.startsWith("https://")){Text("Retrieve dataset")}
 Text(status)
 data?.let{d->Text(d.getString("source")+" · "+d.getString("asOf"));val a=d.getJSONArray("rows");for(i in 0 until minOf(a.length(),100)){val r=a.optJSONObject(i)?:continue;val change=r.optDouble("changePct");val color=if(mode=="Sector heatmap"&&change.isFinite())if(change>=0)Color(0xff164b3b)else Color(0xff572c35)else MaterialTheme.colorScheme.surfaceVariant;Card(colors=CardDefaults.cardColors(containerColor=color),modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(10.dp)){r.keys().forEach{k->Text(k+": "+r.optString(k))}}}}}
}
