package com.optionedge.pro
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
object PublicReports {
 fun cashFlow():JSONObject {
 val h=URL("https://www.nseindia.com/api/fiidiiTradeReact").openConnection() as HttpURLConnection
 try{h.connectTimeout=10000;h.readTimeout=10000;h.instanceFollowRedirects=false;h.setRequestProperty("Accept","application/json");h.setRequestProperty("User-Agent","OptionEdgePro/1.0");check(h.responseCode==200){"NSE cash report HTTP "+h.responseCode}
 val rows=JSONArray(h.inputStream.bufferedReader().use{it.readText()});require(rows.length()>0){"Empty cash report"}
 for(i in 0 until rows.length()){val row=rows.getJSONObject(i);require(row.getString("category").isNotBlank());require(row.getString("date").isNotBlank());require(row.getString("netValue").replace(",","").toDoubleOrNull()?.isFinite()==true)}
 return JSONObject().put("source","NSE FII/DII cash activity").put("asOf",rows.getJSONObject(0).getString("date")).put("rows",rows)
 }finally{h.disconnect()}
 }
 fun participant():JSONObject {
 val cal=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata"))
 val fmt=java.text.SimpleDateFormat("ddMMyyyy",java.util.Locale.US).apply{timeZone=cal.timeZone}
 repeat(7){
 val date=fmt.format(cal.time)
 val h=URL("https://nsearchives.nseindia.com/content/nsccl/fao_participant_oi_"+date+".csv").openConnection() as HttpURLConnection
 try{h.connectTimeout=5000;h.readTimeout=5000;h.instanceFollowRedirects=false
 if(h.responseCode==200){val lines=h.inputStream.bufferedReader().use{it.readLines()};val idx=lines.indexOfFirst{it.contains("Client Type",true)};if(idx>=0){val cols=lines[idx].split(",").map{it.trim()};val rows=JSONArray();lines.drop(idx+1).forEach{line->val v=line.split(",");if(v.size==cols.size&&v[0].isNotBlank()){val row=JSONObject();cols.forEachIndexed{i,k->row.put(k,v[i].trim())};rows.put(row)}};if(rows.length()>0)return JSONObject().put("source","NSE participant OI · daily report").put("asOf",date).put("rows",rows)}}
 }catch(e:java.io.IOException){}finally{h.disconnect()}
 cal.add(java.util.Calendar.DATE,-1)
 }
 error("No public NSE participant report retrieved in the last seven days")
 }
}
