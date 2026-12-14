package com.optionedge.pro
import java.net.HttpURLConnection
import java.net.URL
object BrokerClient {
 private val quoteCache=object:LinkedHashMap<String,Pair<Long,String>>(16,0.75f,true){override fun removeEldestEntry(eldest:MutableMap.MutableEntry<String,Pair<Long,String>>?)=size>32}
 private var quoteNext=0L
 private var quoteCooldown=0L
 @Synchronized private fun quoteRequest(path:String,client:String,token:String,body:org.json.JSONObject):org.json.JSONObject {
 val now=android.os.SystemClock.elapsedRealtime();val cacheKey=client+":"+java.security.MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString(""){ "%02x".format(it) }+":"+path+":"+body.toString();quoteCache[cacheKey]?.let{if(now-it.first<5000)return org.json.JSONObject(it.second)};check(now>=quoteCooldown){"HTTP 429 · cooling down"};val wait=quoteNext-now;if(wait>0)Thread.sleep(wait);try{val result=postRaw(path,client,token,body);quoteCache[cacheKey]=android.os.SystemClock.elapsedRealtime() to result.toString();return result}catch(e:Exception){if(e.message=="HTTP 429")quoteCooldown=android.os.SystemClock.elapsedRealtime()+60000;throw e}finally{quoteNext=android.os.SystemClock.elapsedRealtime()+1500}
 }
 fun post(path:String,client:String,token:String,body:org.json.JSONObject):org.json.JSONObject = if(path in listOf("marketfeed/ohlc","marketfeed/quote"))quoteRequest(path,client,token,body) else postRaw(path,client,token,body)
 fun get(path:String,client:String,token:String):String {
 require(path in listOf("fundlimit","positions","orders"))
 return request("https://api.dhan.co/v2/"+path,mapOf("client-id" to client,"access-token" to token))
 }
 fun signal(url:String,key:String):String {
 require(java.net.URI(url).scheme=="https"){"HTTPS feed required"}
 return request(url,mapOf("Authorization" to "Bearer "+key))
 }
 fun chain(client:String,token:String,scrip:Int,segment:String,expiry:String?):String {
 val body=org.json.JSONObject().put("UnderlyingScrip",scrip).put("UnderlyingSeg",segment)
 if(expiry!=null)body.put("Expiry",expiry)
 val h=URL("https://api.dhan.co/v2/optionchain"+(if(expiry==null)"/expirylist" else "")).openConnection() as HttpURLConnection
 try{h.instanceFollowRedirects=false;h.connectTimeout=15000;h.readTimeout=15000;h.requestMethod="POST";h.doOutput=true;h.setRequestProperty("client-id",client);h.setRequestProperty("access-token",token);h.setRequestProperty("Content-Type","application/json");h.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))};check(h.responseCode==200){"HTTP "+h.responseCode};return h.inputStream.bufferedReader().use{it.readText()}}finally{h.disconnect()}
 }
 private fun postRaw(path:String,client:String,token:String,body:org.json.JSONObject):org.json.JSONObject {
 require(path in listOf("charts/intraday","marketfeed/ohlc","marketfeed/quote"))
 val h=URL("https://api.dhan.co/v2/"+path).openConnection() as HttpURLConnection
 try{h.instanceFollowRedirects=false;h.connectTimeout=15000;h.readTimeout=20000;h.requestMethod="POST";h.doOutput=true;h.setRequestProperty("client-id",client);h.setRequestProperty("access-token",token);h.setRequestProperty("Content-Type","application/json");h.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))};check(h.responseCode==200){"HTTP "+h.responseCode};return org.json.JSONObject(h.inputStream.bufferedReader().use{it.readText()})}finally{h.disconnect()}
 }
 fun candles(client:String,token:String,id:String,segment:String,interval:Int):List<DashboardAnalytics.Bar>{
 require(interval in listOf(5,15));val instrument=when(segment){"IDX_I"->"INDEX";"NSE_EQ","BSE_EQ"->"EQUITY";else->error("Historical instrument mapping not verified")}
 return optionCandles(client,token,id,segment,instrument,interval)
 }
 fun optionCandles(client:String,token:String,id:String,segment:String,instrument:String,interval:Int=5):List<DashboardAnalytics.Bar>{
 val fmt=java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",java.util.Locale.US).apply{timeZone=java.util.TimeZone.getTimeZone("Asia/Kolkata")};val now=System.currentTimeMillis()
 val j=post("charts/intraday",client,token,org.json.JSONObject().put("securityId",id).put("exchangeSegment",segment).put("instrument",instrument).put("interval",interval.toString()).put("fromDate",fmt.format(java.util.Date(now-10L*86400000))).put("toDate",fmt.format(java.util.Date(now))))
 val ts=j.getJSONArray("timestamp");return (0 until ts.length()).map{i->DashboardAnalytics.Bar(ts.getLong(i)*1000,j.getJSONArray("open").getDouble(i),j.getJSONArray("high").getDouble(i),j.getJSONArray("low").getDouble(i),j.getJSONArray("close").getDouble(i),j.getJSONArray("volume").getDouble(i))}.filter{it.time+interval*60000L<=now}.sortedBy{it.time}
 }
 private fun request(url:String,headers:Map<String,String>):String {
 val h=URL(url).openConnection() as HttpURLConnection
 try {h.instanceFollowRedirects=false;h.connectTimeout=15000;h.readTimeout=15000;headers.forEach{(k,v)->h.setRequestProperty(k,v)};val code=h.responseCode;check(code==200){"HTTP "+code};return h.inputStream.bufferedReader().use{it.readText()}}finally{h.disconnect()}
 }
}