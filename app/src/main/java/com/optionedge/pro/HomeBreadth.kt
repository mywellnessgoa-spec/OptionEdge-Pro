package com.optionedge.pro
import org.json.JSONObject
import org.json.JSONArray
import java.net.URL
object HomeBreadth {
 data class Breadth(val name:String,val up:Int,val down:Int,val flat:Int,val missing:Int,val total:Int)
 private val urls=linkedMapOf("NIFTY 50" to "ind_nifty50list.csv","BANKNIFTY" to "ind_niftybanklist.csv","NIFTY IT" to "ind_niftyitlist.csv","NIFTY AUTO" to "ind_niftyautolist.csv","NIFTY PHARMA" to "ind_niftypharmalist.csv","NIFTY METAL" to "ind_niftymetallist.csv","NIFTY FMCG" to "ind_niftyfmcglist.csv")
 fun members():Map<String,List<String>> = urls.mapNotNull{(name,file)->runCatching{
 val c=URL("https://www.niftyindices.com/IndexConstituent/"+file).openConnection();c.connectTimeout=15000;c.readTimeout=15000;c.setRequestProperty("User-Agent","OptionEdgePro/1.0");c.setRequestProperty("Accept","text/csv,*/*")
 val lines=c.getInputStream().bufferedReader().use{it.readLines()};val i=lines.first().removePrefix("\uFEFF").split(",").indexOfFirst{it.trim().trim('"').equals("Symbol",true)};require(i>=0)
 val symbols=lines.drop(1).mapNotNull{it.split(Regex(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)")).getOrNull(i)?.trim()?.trim('"')?.takeIf{v->v.isNotBlank()}}.distinct();require(symbols.isNotEmpty());name to symbols
 }.getOrNull()}.toMap()
 fun calculate(client:String,token:String,universe:List<InstrumentMaster.Underlying>,members:Map<String,List<String>>):List<Breadth>{
 val ids=universe.filter{it.segment=="NSE_EQ"}.associate{it.name.uppercase() to it.id}
 val requested=members.values.flatten().mapNotNull{ids[it.uppercase()]}.distinct();require(requested.isNotEmpty()){"No matched constituent IDs"}
 val quotes=BrokerClient.post("marketfeed/ohlc",client,token,JSONObject().put("NSE_EQ",JSONArray(requested))).getJSONObject("data").getJSONObject("NSE_EQ")
 return members.map{(name,symbols)->var up=0;var down=0;var flat=0;var missing=0
 symbols.forEach{symbol->val q=ids[symbol.uppercase()]?.let{quotes.optJSONObject(it.toString())};val p=q?.optDouble("last_price")?:Double.NaN;val close=q?.optJSONObject("ohlc")?.optDouble("close")?:Double.NaN
 if(!p.isFinite()||!close.isFinite()||p<=0||close<=0)missing++ else if(p>close)up++ else if(p<close)down++ else flat++}
 Breadth(name,up,down,flat,missing,symbols.size)}
 }
}
