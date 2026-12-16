package com.optionedge.pro;

import java.util.*;
import java.io.*;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.*;
import org.json.*;

final class PaperArchive {
  static final int LIMIT=32*1024*1024;
  static byte[] crypt(byte[] input,char[] password,boolean encrypt)throws Exception{
    try{
      Book.check(password.length>=10,"Use at least 10 characters");
      byte[] salt=new byte[16],nonce=new byte[12];
      if(encrypt){
        SecureRandom rand=new SecureRandom();
        rand.nextBytes(salt);rand.nextBytes(nonce);
      }else{
        Book.check(input.length>=44,"Invalid backup");
        System.arraycopy(input,0,salt,0,16);System.arraycopy(input,16,nonce,0,12);
      }
      PBEKeySpec spec=new PBEKeySpec(password,salt,600000,256);
      byte[] key=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(spec).getEncoded();
      spec.clearPassword();
      Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(encrypt?Cipher.ENCRYPT_MODE:Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,nonce));
      Arrays.fill(key,(byte)0);
      if(!encrypt)return cipher.doFinal(input,28,input.length-28);
      Book.check(input.length<=LIMIT-44,"Backup exceeds 32 MB");
      ByteArrayOutputStream out=new ByteArrayOutputStream();
      out.write(salt);out.write(nonce);out.write(cipher.doFinal(input));
      return out.toByteArray();
    }finally{Arrays.fill(password,'\0');}
  }

  static JSONObject marks(JSONObject s)throws JSONException{
    JSONObject result=new JSONObject(s.optString("dailyMarks","{}"));
    long last=s.optLong("last");
    if(last>0){
      long day=PaperReview.day(last);
      double base=s.optDouble("openingNet",PaperReview.day(PaperReview.approved(s,1))==day?0:Double.NaN);
      double net=s.optDouble("net",Double.NaN);
      result.put(""+day,ManagementRisk.finite(base,net)?Book.sum(net,-base):JSONObject.NULL);
    }
    return result;
  }

  static String iso(long day){
    java.text.SimpleDateFormat f=new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US);
    f.setTimeZone(TimeZone.getTimeZone("UTC"));
    return f.format(new Date(day*86400000L));
  }

  static final class Day {
    double net;
    boolean incomplete;
    String details="";
    void add(String name,double value){
      if(ManagementRisk.finite(value))net=Book.sum(net,value);else incomplete=true;
      details+=name+"    "+money(value)+"\n";
    }
    String amount(){return incomplete?"Incomplete":money(net);}
  }
  static String money(double n){
    return ManagementRisk.finite(n)?String.format(Locale.US,"₹%+,.2f",n):"—";
  }
  static Map<Long,Day> days(List<JSONObject> states)throws JSONException{
    Map<Long,Day> rows=new TreeMap<>();
    for(JSONObject s:states){
      JSONObject marks=marks(s);
      for(Iterator<String> it=marks.keys();it.hasNext();){
        String key=it.next();
        long day=Long.parseLong(key);
        if(!rows.containsKey(day))rows.put(day,new Day());
        rows.get(day).add(s.optString("strategyName",s.getString("id")),marks.optDouble(key,Double.NaN));
      }
    }
    return rows;
  }
  static String csv(List<JSONObject> states)throws JSONException{
    StringBuilder out=new StringBuilder("date_ist,mode,basket_id,strategy,net_inr\r\n");
    for(JSONObject s:states){
      JSONObject marks=marks(s);
      for(Iterator<String> it=marks.keys();it.hasNext();){
        String key=it.next();
        out.append(iso(Long.parseLong(key))).append(",Paper,").append(field(s.getString("id")))
           .append(",").append(field(s.optString("strategyName","NIFTY"))).append(",")
           .append(marks.isNull(key)?"":String.valueOf(marks.getDouble(key))).append("\r\n");
      }
    }
    return out.toString();
  }
  private static String field(String x){
    String v=x.replaceAll("[\\p{Cntrl}]"," ").trim();
    if(v.matches("^[=+@-].*"))v="'"+v;
    return "\""+v.replace("\"","\"\"")+"\"";
  }
}
