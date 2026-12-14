package com.optionedge.pro
import java.net.URL
object InstrumentMaster {
 data class Underlying(val name:String,val id:Int,val segment:String,val lot:Int)
 private fun csv(s:String):List<String>{val out=mutableListOf<String>();val b=StringBuilder();var quoted=false;var i=0;while(i<s.length){val c=s[i++];when{c=='"'&&quoted&&i<s.length&&s[i]=='"'->{b.append('"');i++};c=='"'->quoted=!quoted;c==','&&!quoted->{out.add(b.toString());b.clear()};else->b.append(c)}};out.add(b.toString());return out}
 data class FutureContract(val underlyingId:Int,val id:Int,val segment:String,val expiry:String)
 fun futures():List<FutureContract>{
 val c=URL("https://images.dhan.co/api-data/api-scrip-master-detailed.csv").openConnection();c.connectTimeout=20000;c.readTimeout=60000
 return c.getInputStream().bufferedReader().use{r->val ix=csv(r.readLine().removePrefix("\uFEFF")).withIndex().associate{it.value.trim() to it.index};r.lineSequence().mapNotNull{line->val a=csv(line);fun field(k:String)=a.getOrNull(ix[k]?:-1)?.trim().orEmpty()
 val type=field("INSTRUMENT");val ex=field("EXCH_ID");val seg=when(ex){"NSE"->"NSE_FNO";"BSE"->"BSE_FNO";else->""};val id=field("SECURITY_ID").toIntOrNull();val underlying=field("UNDERLYING_SECURITY_ID").toIntOrNull();val expiry=field("SM_EXPIRY_DATE").take(10)
 if(type in listOf("FUTIDX","FUTSTK")&&seg.isNotBlank()&&id!=null&&underlying!=null&&expiry.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")))FutureContract(underlying,id,seg,expiry) else null
 }.toList()}
 }
 fun load(includeCash:Boolean=false):List<Underlying>{
 val connection=URL("https://images.dhan.co/api-data/api-scrip-master-detailed.csv").openConnection();connection.connectTimeout=20000;connection.readTimeout=60000
 return connection.getInputStream().bufferedReader().use{r->val header=csv(r.readLine().removePrefix("\uFEFF"));val ix=header.withIndex().associate{it.value.trim() to it.index};val result=linkedMapOf<String,Underlying>();r.lineSequence().forEach{line->val a=csv(line);fun field(k:String):String=a.getOrNull(ix[k]?:-1)?.trim().orEmpty()
 val type=field("INSTRUMENT");val ex=field("EXCH_ID");val id=field("UNDERLYING_SECURITY_ID").toIntOrNull();val name=field("UNDERLYING_SYMBOL");val lot=field("LOT_SIZE").toDoubleOrNull()?.toInt()?:0
 val seg=when(type){"OPTIDX"->"IDX_I";"OPTSTK"->if(ex=="BSE")"BSE_EQ" else "NSE_EQ";"OPTFUT","OPTCOM"->if(ex=="MCX")"MCX_COMM" else ""; "OPTCUR"->if(ex=="BSE")"BSE_CURRENCY" else "NSE_CURRENCY";else->""}
 if(includeCash&&type=="EQUITY"&&field("SEGMENT")=="E"&&field("SERIES")=="EQ"&&ex in listOf("NSE","BSE")){val equityId=field("SECURITY_ID").toIntOrNull();val symbol=field("UNDERLYING_SYMBOL").ifBlank{field("SYMBOL_NAME")};val cashSeg=ex+"_EQ";if(equityId!=null&&equityId>0&&symbol.isNotBlank())result.putIfAbsent(cashSeg+":"+equityId,Underlying(symbol,equityId,cashSeg,1))}
 if(id!=null&&id>0&&name.isNotBlank()&&seg.isNotBlank())result.putIfAbsent(seg+":"+id,Underlying(name,id,seg,lot))
 };require(result.isNotEmpty()){"No supported instruments found; master schema may have changed"};result.values.sortedBy{it.name}}
 }
}