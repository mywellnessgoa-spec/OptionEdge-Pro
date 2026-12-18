package com.optionedge.pro;

import java.util.Calendar;
import java.util.TimeZone;

/** An exchange schedule evaluated against a recent, authenticated server time sample. */
final class MarketSessionManager {
  enum State { PRE_MARKET, MARKET_OPEN, MARKET_CLOSED, HOLIDAY, WEEKEND, SPECIAL_SESSION, UNKNOWN }
  interface Clock { long wall(); long elapsed(); }
  interface Schedule { Day forDay(String exchange, int date); }
  static final class Day {
    final boolean holiday, special;
    final int start, end;
    Day(boolean holiday, boolean special, int start, int end) {
      this.holiday=holiday; this.special=special; this.start=start; this.end=end;
    }
  }
  static final long TTL=30000;
  private final Clock clock;
  private final Schedule calendar;
  private volatile Sample sample;

  private static final class Sample {
    final long server, elapsed;
    final int date;
    final String exchange;
    final Boolean exchangeOpen;
    Sample(long server,long elapsed,String exchange,Boolean exchangeOpen) {
      this.server=server; this.elapsed=elapsed; this.exchange=exchange; this.exchangeOpen=exchangeOpen;
      date=date(server);
    }
  }

  MarketSessionManager(Clock clock,Schedule calendar) { this.clock=clock; this.calendar=calendar; }

  void verify(long server,String exchange,Boolean exchangeOpen) {
    sample=server<=0?null:new Sample(server,clock.elapsed(),exchange,exchangeOpen);
  }

  long now() {
    Sample s=sample;
    return trustedTime(s);
  }

  private long trustedTime(Sample s) {
    if(s==null)return -1;
    long age=clock.elapsed()-s.elapsed;
    if(age<0||age>TTL||Math.abs(clock.wall()-(s.server+age))>4000)return -1;
    return s.server+age;
  }

  State status(String exchange) {
    Sample s=sample;
    long now=trustedTime(s);
    if(now<0||!s.exchange.equals(exchange)||s.date!=date(now))return State.UNKNOWN;
    Day day=calendar.forDay(exchange,s.date);
    if(day==null)return State.UNKNOWN;
    Calendar ist=calendar(now);
    int weekday=ist.get(Calendar.DAY_OF_WEEK), minute=ist.get(Calendar.HOUR_OF_DAY)*60+ist.get(Calendar.MINUTE);
    if(day.holiday&&!day.special)return State.HOLIDAY;
    if(!day.special&&(weekday==Calendar.SATURDAY||weekday==Calendar.SUNDAY))return State.WEEKEND;
    if(minute<day.start)return State.PRE_MARKET;
    if(minute>=day.end)return State.MARKET_CLOSED;
    if(s.exchangeOpen==null)return State.UNKNOWN;
    if(!s.exchangeOpen)return State.MARKET_CLOSED;
    return day.special?State.SPECIAL_SESSION:State.MARKET_OPEN;
  }

  boolean quoteInSession(String exchange,long time) {
    Sample s=sample;
    if(s==null||time<=0||s.date!=date(time))return false;
    Day day=calendar.forDay(exchange,s.date);
    if(day==null)return false;
    Calendar ist=calendar(time);
    int minute=ist.get(Calendar.HOUR_OF_DAY)*60+ist.get(Calendar.MINUTE);
    return minute>=day.start && minute<day.end;
  }

  static boolean open(State s) { return s==State.MARKET_OPEN||s==State.SPECIAL_SESSION; }

  static int date(long epoch) {
    Calendar calendar=calendar(epoch);
    return calendar.get(Calendar.YEAR)*10000+(calendar.get(Calendar.MONTH)+1)*100
        +calendar.get(Calendar.DAY_OF_MONTH);
  }

  static Calendar calendar(long epoch) {
    Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"));
    c.setTimeInMillis(epoch);
    return c;
  }

  String nextSession(String exchange) {
    long now=now();
    if(now<0)return "";
    Calendar c=calendar(now);
    for(int i=0;i<8;i++){
      Day day=calendar.forDay(exchange,date(c.getTimeInMillis()));
      if(day==null)return "";
      int weekday=c.get(Calendar.DAY_OF_WEEK);
      if(day.special||(!day.holiday&&weekday!=Calendar.SATURDAY&&weekday!=Calendar.SUNDAY)){
        Calendar start=(Calendar)c.clone();
        start.set(Calendar.HOUR_OF_DAY,day.start/60);
        start.set(Calendar.MINUTE,day.start%60);
        start.set(Calendar.SECOND,0); start.set(Calendar.MILLISECOND,0);
        if(start.getTimeInMillis()>now){
          java.text.SimpleDateFormat format=new java.text.SimpleDateFormat("dd MMM HH:mm 'IST'",java.util.Locale.US);
          format.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
          return format.format(start.getTime());
        }
      }
      c.add(Calendar.DAY_OF_MONTH,1);
    }
    return "";
  }
}
