package com.optionedge.pro
import android.content.SharedPreferences
import org.json.JSONObject
import org.json.JSONArray
object BasketManager {
 fun key(r:JSONObject)=r.optString("exchangeSegment")+"|"+r.optString("securityId")+"|"+r.optString("productType")
 fun scope(client:String)=java.security.MessageDigest.getInstance("SHA-256").digest(client.toByteArray()).joinToString(""){"%02x".format(it)}
 fun groups(prefs:SharedPreferences,account:String,rows:List<JSONObject>):Map<String,List<JSONObject>>{
 val map=runCatching{JSONObject(prefs.getString("basket."+scope(account),"{}")!!)}.getOrDefault(JSONObject())
 return rows.filter{it.optInt("netQty")!=0}.groupBy{map.optString(key(it),"Ungrouped")}
 }
 fun assign(prefs:SharedPreferences,account:String,row:JSONObject,name:String){
 require(account.isNotBlank()&&name.isNotBlank()&&name.length<=80)
 val k="basket."+scope(account);val map=JSONObject(prefs.getString(k,"{}")!!);map.put(key(row),name.trim());prefs.edit().putString(k,map.toString()).apply()
 }
 fun history(prefs:SharedPreferences,account:String,name:String):JSONArray=runCatching{JSONArray(prefs.getString("history."+scope(account)+"."+name,"[]")!!)}.getOrDefault(JSONArray())
 fun save(prefs:SharedPreferences,account:String,name:String,entry:String){
 val a=history(prefs,account,name);val b=JSONArray();for(i in maxOf(0,a.length()-19) until a.length())b.put(a.get(i));b.put(JSONObject().put("at",System.currentTimeMillis()).put("review",entry.take(12000)));prefs.edit().putString("history."+scope(account)+"."+name,b.toString()).apply()
 }
 fun legs(rows:List<JSONObject>,chain:List<Pair<Double,JSONObject>>):List<OptionLeg>{
 return rows.map{r->val net=r.getInt("netQty");require(net!=0&&net!=Int.MIN_VALUE);val id=r.getString("securityId");val matches=chain.flatMap{v->listOf("ce","pe").mapNotNull{t->v.second.optJSONObject(t)?.let{Triple(v.first,t,it)}}}.filter{it.third.optString("security_id")==id};require(matches.size==1){"Select matching underlying and expiry"};val m=matches.single();val entry=r.optDouble(if(net>0)"buyAvg" else "sellAvg");require(entry.isFinite()&&entry>0);OptionLeg(m.first,entry,kotlin.math.abs(net),m.second=="ce",net>0)}
 }
}
