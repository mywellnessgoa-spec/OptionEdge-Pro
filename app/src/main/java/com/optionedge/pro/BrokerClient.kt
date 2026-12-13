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
 private fun request(url:String,headers:Map<String,String>):String {
 val h=URL(url).openConnection() as HttpURLConnection
 try {h.instanceFollowRedirects=false;h.connectTimeout=15000;h.readTimeout=15000;headers.forEach{(k,v)->h.setRequestProperty(k,v)};val code=h.responseCode;check(code==200){"HTTP "+code};return h.inputStream.bufferedReader().use{it.readText()}}finally{h.disconnect()}
 }
}