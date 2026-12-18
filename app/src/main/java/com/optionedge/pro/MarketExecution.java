package com.optionedge.pro;

import android.content.Context;
import android.os.SystemClock;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Refreshes exchange evidence independently of Dhan's authenticated connection. */
final class MarketExecution {
  private static volatile Set<Integer> holidays=Collections.emptySet();
  private static volatile Set<Integer> years=Collections.emptySet();
  private static volatile Map<Long,Contract> instruments=Collections.emptyMap();
  private static volatile long holidayAt, mapAt;
  private static long lastAttempt,lastContractAttempt;
  private static boolean busy, loadingContracts;
  static final String SOURCE="https://www.nseindia.in";
  static final MarketSessionManager SESSION=new MarketSessionManager(new MarketSessionManager.Clock(){
    public long wall(){return System.currentTimeMillis();}
    public long elapsed(){return SystemClock.elapsedRealtime();}
  },(exchange,date)->ExecutionGuard.NSE.equals(exchange)&&years.contains(date/10000)
      && SystemClock.elapsedRealtime()-holidayAt<3600000
      ?new MarketSessionManager.Day(holidays.contains(date),false,555,930):null);

  private static final class Contract {
    final String expiry,key;
    final int lot;
    Contract(String expiry,String key,int lot){this.expiry=expiry;this.key=key;this.lot=lot;}
  }

  static ExecutionGuard guard(Context context) {
    return new ExecutionGuard(SESSION,(id,expiry,key)->{
      Contract c=instruments.get(id);
      return c!=null&&SystemClock.elapsedRealtime()-mapAt<3600000&&c.expiry.equals(expiry)
          &&c.key.equals(key)?c.lot:0;
    },(time,basket,mode,action,status,quote,reason)->{
      try{
        LocalFiles.journal(context,"execution-rejection",new JSONObject().put("time",time)
            .put("basketId",basket).put("mode",mode).put("action",action).put("marketStatus",status.name())
            .put("quoteTime",quote).put("reason",reason.name()).toString());
      }catch(JSONException ignored){}
    });
  }

  static boolean stopped(Context context) {
    return context.getSharedPreferences("market-execution",0).getBoolean("emergencyStop",false);
  }

  static void stop(Context context,boolean stopped) {
    context.getSharedPreferences("market-execution",0).edit().putBoolean("emergencyStop",stopped).apply();
  }

  static synchronized void refresh(boolean force) {
    long age=SystemClock.elapsedRealtime()-lastAttempt;
    if(busy||(!force&&lastAttempt!=0&&age<10000))return;
    busy=true;
    lastAttempt=SystemClock.elapsedRealtime();
    new Thread(()->{
      try{
        if(years.isEmpty()||SystemClock.elapsedRealtime()-holidayAt>3500000)loadHolidays();
        HttpsURLConnection link=connection(SOURCE+"/api/marketStatus");
        try{
          JSONObject data=readJson(link);
          long server=link.getHeaderFieldDate("Date",-1);
          int ageSeconds=link.getHeaderFieldInt("Age",0);
          if(ageSeconds>3||server<=0)throw new IllegalStateException("Untrusted exchange timestamp");
          JSONArray markets=data.getJSONArray("marketState");
          Boolean segment=null, cash=null;
          SimpleDateFormat date=new SimpleDateFormat("dd-MMM-yyyy",Locale.US);
          date.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
          String today=date.format(new Date(server));
          for(int i=0;i<markets.length();i++){
            JSONObject row=markets.getJSONObject(i);
            if(!row.optString("tradeDate").startsWith(today))continue;
            String status=row.optString("marketStatus");
            Boolean open="Open".equalsIgnoreCase(status)?Boolean.TRUE:
                "Closed".equalsIgnoreCase(status)?Boolean.FALSE:null;
            String name=row.optString("market");
            if("Equity Derivatives".equalsIgnoreCase(name)) segment=open;
            if("Capital Market".equalsIgnoreCase(name)) cash=open;
          }
          // The regular FO calendar is checked independently. If only the cash row is
          // available, it is an additional veto; executable FO trades are still required.
          SESSION.verify(server,ExecutionGuard.NSE,segment!=null?segment:cash);
        }finally{link.disconnect();}
      }catch(Exception unavailable){SESSION.verify(-1,ExecutionGuard.NSE,null);}
      finally{synchronized(MarketExecution.class){busy=false;}}
    },"exchange-session").start();
    refreshContracts();
  }

  private static HttpsURLConnection connection(String url) throws Exception {
    HttpsURLConnection conn=(HttpsURLConnection)new URL(url).openConnection();
    conn.setInstanceFollowRedirects(false);
    conn.setConnectTimeout(4500);
    conn.setReadTimeout(5000);
    conn.setRequestProperty("Accept","application/json, text/csv");
    conn.setRequestProperty("Cache-Control","no-cache");
    return conn;
  }

  private static JSONObject readJson(HttpsURLConnection conn) throws Exception {
    try(BufferedReader reader=new BufferedReader(new InputStreamReader(conn.getInputStream(),"UTF-8"))){
      StringBuilder result=new StringBuilder();
      char[] buffer=new char[4096];
      for(int size;(size=reader.read(buffer))!=-1;){
        if(result.length()+size>1000000)throw new IllegalStateException("Exchange response too large");
        result.append(buffer,0,size);
      }
      return new JSONObject(result.toString());
    }
  }

  private static void loadHolidays() throws Exception {
    HttpsURLConnection conn=connection(SOURCE+"/api/holiday-master?type=trading");
    try{
      JSONArray entries=readJson(conn).getJSONArray("FO");
      Set<Integer> days=new HashSet<>(), available=new HashSet<>();
      SimpleDateFormat date=new SimpleDateFormat("dd-MMM-yyyy",Locale.US);
      date.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
      date.setLenient(false);
      for(int i=0;i<entries.length();i++){
        String time=entries.getJSONObject(i).getString("tradingDate");
        Date parsed=date.parse(time);
        if(!time.equals(date.format(parsed)))throw new IllegalStateException("Unrecognized exchange date");
        int key=MarketSessionManager.date(parsed.getTime());
        days.add(key); available.add(key/10000);
      }
      if(days.isEmpty())throw new IllegalStateException("No verified derivatives calendar");
      holidays=days; years=available; holidayAt=SystemClock.elapsedRealtime();
    }finally{conn.disconnect();}
  }

  private static synchronized void refreshContracts(){
    long now=SystemClock.elapsedRealtime();
    if(loadingContracts||(lastContractAttempt>0&&now-lastContractAttempt<60000)
        ||(!instruments.isEmpty()&&now-mapAt<3500000))return;
    loadingContracts=true;
    lastContractAttempt=now;
    new Thread(()->{
      try{
        HttpsURLConnection conn=connection("https://images.dhan.co/api-data/api-scrip-master-detailed.csv");
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(conn.getInputStream(),"UTF-8"))){
          String header=reader.readLine();
          if(header==null||!header.startsWith("EXCH_ID,SEGMENT,SECURITY_ID,ISIN,INSTRUMENT,UNDERLYING_SECURITY_ID,UNDERLYING_SYMBOL,"))
            throw new IllegalStateException("Instrument metadata format changed");
          String[] columns=header.split(",",-1);
          if(columns.length<16||!"LOT_SIZE".equals(columns[11])||!"SM_EXPIRY_DATE".equals(columns[12])
              ||!"STRIKE_PRICE".equals(columns[13])||!"OPTION_TYPE".equals(columns[14])
              || columns.length<=21 || !"BUY_SELL_INDICATOR".equals(columns[21]))
            throw new IllegalStateException("Instrument metadata format changed");
          Map<Long,Contract> next=new HashMap<>();
          int lines=0;
          for(String line;(line=reader.readLine())!=null;){
            if(++lines>800000||line.length()>4096)throw new IllegalStateException("Instrument source too large");
            if(!line.startsWith("NSE,D,"))continue;
            String[] fields=line.split(",",-1);
            if(fields.length!=columns.length||!"OPTIDX".equals(fields[4])||!"NIFTY".equals(fields[6])
                ||!fields[12].matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")
                ||!fields[14].matches("CE|PE")||!"A".equals(fields[21]))continue;
            try{
              double strike=Double.parseDouble(fields[13]), lot=Double.parseDouble(fields[11]);
              if(strike>0&&strike==Math.rint(strike)&&lot>0&&lot<=Integer.MAX_VALUE&&lot==Math.rint(lot))
                next.put(Long.parseLong(fields[2]),new Contract(fields[12],(long)strike+fields[14],(int)lot));
            }catch(NumberFormatException ignored){}
          }
          if(!next.isEmpty()){instruments=next;mapAt=SystemClock.elapsedRealtime();}
        }finally{conn.disconnect();}
      }catch(Exception unavailable){}
      finally{synchronized(MarketExecution.class){loadingContracts=false;}}
    },"dhan-instruments").start();
  }

  static String monitoring(Context context,JSONObject basket){
    if(stopped(context))return "EMERGENCY_STOPPED";
    if(basket.optBoolean("paused"))return "PAUSED_BY_USER";
    MarketSessionManager.State s=SESSION.status(ExecutionGuard.NSE);
    if(s==MarketSessionManager.State.UNKNOWN)return "PAUSED_DATA_UNAVAILABLE";
    if(!MarketSessionManager.open(s))return "PAUSED_MARKET_CLOSED";
    if(SESSION.now()>=basket.optLong("planExpiresAt",Long.MAX_VALUE))return "PAUSED_DATA_UNAVAILABLE";
    return ExecutionGuard.fresh(SESSION.now(),basket.optLong("last"))
        ?"ACTIVE":"WAITING_FOR_FRESH_QUOTES";
  }
}
