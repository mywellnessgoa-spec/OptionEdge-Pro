package com.optionedge.pro
import okhttp3.*
import okio.ByteString
import org.json.JSONObject
import org.json.JSONArray
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
object IndexStream {
 data class Tick(val id:Int,val price:Double,val close:Boolean)
 fun decode(bytes:ByteArray):Tick? {
 if(bytes.size!=16)return null
 val b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
 val code=b.get().toInt() and 255
 b.short
 val segment=b.get().toInt() and 255
 val id=b.int
 val price=b.float.toDouble()
 return if(segment==0&&code in listOf(2,6)&&id>0&&price.isFinite()&&price>0)Tick(id,price,code==6) else null
 }
 private val http=OkHttpClient.Builder().pingInterval(20,TimeUnit.SECONDS).build()
 fun open(client:String,token:String,ids:Set<Int>,onTick:(Tick)->Unit,onStatus:(String)->Unit):WebSocket {
 val url=HttpUrl.Builder().scheme("https").host("api-feed.dhan.co").addQueryParameter("version","2").addQueryParameter("token",token).addQueryParameter("clientId",client).addQueryParameter("authType","2").build()
 return http.newWebSocket(Request.Builder().url(url).build(),object:WebSocketListener(){
 override fun onOpen(ws:WebSocket,response:Response){
 val list=JSONArray();ids.forEach{list.put(JSONObject().put("ExchangeSegment","IDX_I").put("SecurityId",it.toString()))}
 ws.send(JSONObject().put("RequestCode",15).put("InstrumentCount",ids.size).put("InstrumentList",list).toString())
 onStatus("Connected; awaiting ticks")
 }
 override fun onMessage(ws:WebSocket,bytes:ByteString){val raw=bytes.toByteArray();if(raw.isNotEmpty()&&(raw[0].toInt() and 255)==50){onStatus("Feed disconnected");ws.close(1000,null);return};decode(raw)?.takeIf{it.id in ids}?.let(onTick)}
 override fun onFailure(ws:WebSocket,t:Throwable,response:Response?){onStatus("Stream unavailable; REST fallback")}
 override fun onClosed(ws:WebSocket,code:Int,reason:String){onStatus("Stream closed; REST fallback")}
 })
 }
}
