package com.optionedge.pro
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
object PublicReports {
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
