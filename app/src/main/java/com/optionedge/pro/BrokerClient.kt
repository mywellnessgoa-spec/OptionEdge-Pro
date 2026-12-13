package com.optionedge.pro
import java.net.HttpURLConnection
import java.net.URL
object BrokerClient {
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
 private fun request(url:String,headers:Map<String,String>):String {
 val h=URL(url).openConnection() as HttpURLConnection
 try {h.instanceFollowRedirects=false;h.connectTimeout=15000;h.readTimeout=15000;headers.forEach{(k,v)->h.setRequestProperty(k,v)};val code=h.responseCode;check(code==200){"HTTP "+code};return h.inputStream.bufferedReader().use{it.readText()}}finally{h.disconnect()}
 }
}