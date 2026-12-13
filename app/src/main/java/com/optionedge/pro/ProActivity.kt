package com.optionedge.pro
import android.os.Bundle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import org.json.JSONObject
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.*
class ProActivity:ComponentActivity(){
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContent{Terminal()}}
 @OptIn(ExperimentalMaterial3Api::class)
 @Composable fun Terminal(){
 var dark by remember{mutableStateOf(false)};var page by remember{mutableIntStateOf(0)}
 var spotText by remember{mutableStateOf("25000")};val spot=spotText.toDoubleOrNull()?.takeIf{it.isFinite()&&it>0}?:25000.0
 var iv by remember{mutableFloatStateOf(15f)};var days by remember{mutableFloatStateOf(3f)}
 val legs=remember{mutableStateListOf<OptionLeg>()};var strike by remember{mutableStateOf("25000")};var premium by remember{mutableStateOf("100")};var qty by remember{mutableStateOf("65")};var call by remember{mutableStateOf(true)};var buy by remember{mutableStateOf(true)}
 var entry by remember{mutableStateOf("25000")};var sl by remember{mutableStateOf("100")};var target by remember{mutableStateOf("350")};var be by remember{mutableStateOf("70")};var long by remember{mutableStateOf(true)}
 var selected by remember{mutableStateOf<Double?>(null)};var message by remember{mutableStateOf("")}
 var client by remember{mutableStateOf("")};var token by remember{mutableStateOf("")};var brokerStatus by remember{mutableStateOf("Not connected")};var brokerData by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)}
 var feed by remember{mutableStateOf("")};var feedKey by remember{mutableStateOf("")};var feedStatus by remember{mutableStateOf("No feed configured")}
 fun broker(endpoint:String){if(busy)return;val c=client.trim();val t=token.trim();if(c.isEmpty()||t.isEmpty()){brokerStatus="Enter client ID and access token";return};busy=true;Thread{try{val result=BrokerClient.get(endpoint,c,t);runOnUiThread{brokerStatus="Dhan authenticated • "+endpoint;brokerData=result;busy=false}}catch(e:Exception){runOnUiThread{brokerStatus="Request failed: "+e.message;brokerData="";busy=false}}}.start()}
 fun pullSignal(){if(busy)return;val u=feed.trim();val k=feedKey;busy=true;Thread{try{val j=JSONObject(BrokerClient.signal(u,k));require(j.getString("symbol")=="NSE:NIFTY");val direction=j.getString("side");require(direction in listOf("LONG","SHORT"));val time=j.getLong("timestamp");require(kotlin.math.abs(System.currentTimeMillis()-time)<300000){"Signal stale"};val price=j.getDouble("entry");require(price.isFinite()&&price>0);runOnUiThread{long=direction=="LONG";entry=price.toString();feedStatus="Received "+direction+" • "+java.util.Date(time);busy=false}}catch(e:Exception){runOnUiThread{feedStatus="Feed error: "+e.message;busy=false}}}.start()}
 val names=listOf("Home","Editor","Payoff","Algo","Account")
 MaterialTheme(colorScheme=if(dark)darkColorScheme() else lightColorScheme(primary=Color(0xff075bc5),surface=Color(0xfff6f8fc))){
 Scaffold(topBar={TopAppBar(title={Column{Text("OptionEdge PRO");Text("V8 • Professional preview",style=MaterialTheme.typography.labelSmall)}})},bottomBar={NavigationBar{names.forEachIndexed{i,name->NavigationBarItem(selected=page==i,onClick={page=i},icon={Text(listOf("⌂","＋","∿","◎","≡")[i])},label={Text(name)})}}}){pad->
 LazyColumn(Modifier.padding(pad).fillMaxSize().padding(horizontal=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(vertical=12.dp)){
 when(page){
 0->{item{ElevatedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(18.dp)){Text("NIFTY 50",style=MaterialTheme.typography.titleMedium);Text("%.2f".format(spot),style=MaterialTheme.typography.headlineLarge);Text("Manual scenario • not live");OutlinedTextField(spotText,{spotText=it},label={Text("Scenario spot")},singleLine=true)}}};item{Text("Expected range • model",style=MaterialTheme.typography.titleLarge);val r=RiskEngine.range(spot,iv/100.0,days.toDouble());Text("%.0f – %.0f".format(spot-r,spot+r));Text("IV %.1f%% • %.1f days".format(iv,days))};item{Button({page=1},Modifier.fillMaxWidth()){Text("Build strategy")};OutlinedButton({page=4},Modifier.fillMaxWidth()){Text("Connect Dhan account")}}}
 1->{item{Text("Strategy editor",style=MaterialTheme.typography.headlineSmall);Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){FilterChip(buy,{buy=true},{Text("Buy")});FilterChip(!buy,{buy=false},{Text("Sell")});FilterChip(call,{call=true},{Text("Call")});FilterChip(!call,{call=false},{Text("Put")})};OutlinedTextField(strike,{strike=it},label={Text("Strike")});OutlinedTextField(premium,{premium=it},label={Text("Premium")});OutlinedTextField(qty,{qty=it},label={Text("Quantity")});Button({val k=strike.toDoubleOrNull();val p=premium.toDoubleOrNull();val q=qty.toIntOrNull();if(k!=null&&p!=null&&q!=null&&k.isFinite()&&p.isFinite()&&k>0&&p>=0&&q>0){legs.add(OptionLeg(k,p,q,call,buy));message=""}else message="Invalid leg"},Modifier.fillMaxWidth()){Text("Add leg")};Text(message)};itemsIndexed(legs){i,l->ElevatedCard(Modifier.fillMaxWidth()){Row(Modifier.padding(12.dp),horizontalArrangement=Arrangement.SpaceBetween){Column(Modifier.weight(1f)){Text((if(l.buy)"BUY " else "SELL ")+l.strike.toInt()+(if(l.call)" CE" else " PE"));Text("₹"+l.premium+" × "+l.quantity)};TextButton({legs.removeAt(i)}){Text("Remove")}}}};item{Button({page=2},Modifier.fillMaxWidth()){Text("Analyse payoff")}}}
 2->{item{Text("Risk & payoff",style=MaterialTheme.typography.headlineSmall);val b=RiskEngine.bounds(legs);ElevatedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(16.dp)){Text("Expiry min / max P&L");Text("₹"+b.first+" / ₹"+b.second);Text("Before costs • single expiry")}}};item{val lo=spot*.94;val hi=spot*1.06;val points=(0..120).map{lo+(hi-lo)*it/120};val exp=points.map{RiskEngine.payoff(legs,it)};val model=points.map{RiskEngine.model(legs,it,iv/100.0,days.toDouble())};val scale=max(1.0,(exp+model).maxOf{abs(it)});Canvas(Modifier.fillMaxWidth().height(270.dp).pointerInput(spot){detectTapGestures{selected=lo+(hi-lo)*it.x/size.width}}){val mid=size.height/2;drawLine(Color.Gray,Offset(0f,mid),Offset(size.width,mid));for(i in 1..120){val x0=size.width*(i-1)/120;val x1=size.width*i/120;drawLine(if(exp[i]>=0)Color(0xff00875a) else Color(0xffc03939),Offset(x0,mid-(exp[i-1]/scale*mid*.9).toFloat()),Offset(x1,mid-(exp[i]/scale*mid*.9).toFloat()),3f);drawLine(Color(0xff0875d1),Offset(x0,mid-(model[i-1]/scale*mid*.9).toFloat()),Offset(x1,mid-(model[i]/scale*mid*.9).toFloat()),3f)}};Text("Red/green: expiry • Blue: theoretical");selected?.let{Text("Spot %.0f • expiry P&L ₹%.2f".format(it,RiskEngine.payoff(legs,it)))};Text("IV %.1f%%".format(iv));Slider(iv,{iv=it},valueRange=5f..80f);Text("Days %.1f".format(days));Slider(days,{days=it},valueRange=0f..30f)}}
 3->{item{Text("NIFTY strategy control",style=MaterialTheme.typography.headlineSmall);Text("TradingView signal feed • manual refresh");OutlinedTextField(feed,{feed=it},label={Text("HTTPS relay feed URL")});OutlinedTextField(feedKey,{feedKey=it},label={Text("Feed access key")},visualTransformation=PasswordVisualTransformation());Button({pullSignal()},enabled=!busy){Text("Fetch latest signal")};Text(feedStatus);Text("Manual inputs remain available; no automated orders");Row{FilterChip(long,{long=true},{Text("Long")});FilterChip(!long,{long=false},{Text("Short")})};OutlinedTextField(entry,{entry=it},label={Text("Entry")});OutlinedTextField(sl,{sl=it},label={Text("Stop points")});OutlinedTextField(target,{target=it},label={Text("Target points")});OutlinedTextField(be,{be=it},label={Text("Breakeven trigger")});val e=entry.toDoubleOrNull();val s=sl.toDoubleOrNull();val t=target.toDoubleOrNull();val b=be.toDoubleOrNull();if(e!=null&&s!=null&&t!=null&&b!=null&&s>0&&t>0&&b>0){val move=(spot-e)*(if(long)1 else -1);Text("Move %.1f points".format(move));Text(when{move<=-s->"Stop breached";move>=t->"Target reached";move>=b->"Breakeven eligible";else->"Monitor"})};Text("Snapshot assessment; no automatic execution")}}
 else->{item{Text("Account & settings",style=MaterialTheme.typography.headlineSmall);Row{Text("Dark theme",Modifier.weight(1f));Switch(dark,{dark=it})};Text("Dhan API authentication");OutlinedTextField(client,{client=it},label={Text("Dhan client ID")},singleLine=true);OutlinedTextField(token,{token=it},label={Text("Dhan access token")},singleLine=true,visualTransformation=PasswordVisualTransformation());Button({broker("fundlimit")},enabled=!busy){Text("Connect / verify")};Text(brokerStatus);Row{TextButton({broker("positions")},enabled=!busy){Text("Positions")};TextButton({broker("orders")},enabled=!busy){Text("Orders")};TextButton({broker("fundlimit")},enabled=!busy){Text("Funds")}};TextButton({client="";token="";brokerData="";brokerStatus="Disconnected"},enabled=!busy){Text("Disconnect")};Text("Session-only credentials • read-only API");Text(brokerData)}}
 }
 }
 }
 }
 }
}