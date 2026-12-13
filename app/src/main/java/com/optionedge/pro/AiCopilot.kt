package com.optionedge.pro
import org.json.JSONObject
import org.json.JSONArray
import java.net.URL
import java.net.HttpURLConnection
object AiCopilot {
 fun context(symbol:String,spot:Double,iv:Double,days:Double,legs:List<OptionLeg>,chain:List<Pair<Double,JSONObject>>):JSONObject {
 val bounds=RiskEngine.bounds(legs)
 val a=JSONArray();legs.forEach{a.put(JSONObject().put("strike",it.strike).put("premium",it.premium).put("quantity",it.quantity).put("call",it.call).put("buy",it.buy))}
 val c=JSONArray();chain.sortedBy{kotlin.math.abs(it.first-spot)}.take(24).forEach{c.put(JSONObject().put("strike",it.first).put("quotes",it.second))}
 return JSONObject().put("symbol",symbol).put("spot",spot).put("iv",iv).put("days",days).put("legs",a).put("chain",c).put("expiryMin",bounds.first.toString()).put("expiryMax",bounds.second.toString()).put("dataStatus","User scenario or last retrieved snapshot; not streaming")
 }
 fun analyze(endpoint:String,key:String,question:String,context:JSONObject,provider:String="ChatGPT"):String {
 require(java.net.URI(endpoint).scheme=="https")
 val h=URL(endpoint).openConnection() as HttpURLConnection
 try{h.instanceFollowRedirects=false;h.requestMethod="POST";h.connectTimeout=15000;h.readTimeout=60000;h.doOutput=true;h.setRequestProperty("Authorization","Bearer "+key);h.setRequestProperty("Content-Type","application/json")
 val payload=JSONObject().put("question",question.take(4000)).put("context",context).put("provider",provider)
 h.outputStream.use{it.write(payload.toString().toByteArray(Charsets.UTF_8))}
 check(h.responseCode==200){"AI service HTTP "+h.responseCode}
 return JSONObject(h.inputStream.bufferedReader().use{it.readText()}).getString("answer")
 }finally{h.disconnect()}
 }
}