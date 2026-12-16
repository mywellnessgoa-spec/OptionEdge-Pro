package com.optionedge.pro;
import java.util.*;
import org.json.*;

public class ArchiveTest {
  public static void main(String[] args)throws Exception{
    JSONObject state=new JSONObject().put("id","test-basket").put("strategyName","=bad,formula")
      .put("last",66599999).put("net",100).put("versions",new JSONArray().put(new JSONObject().put("approved",1)));
    state.put("dailyMarks",PaperArchive.marks(state));
    PaperReview.recordDay(state,66600000);
    state.put("last",66600000).put("net",60);
    Map<Long,PaperArchive.Day> days=PaperArchive.days(Collections.singletonList(state));
    assert days.size()==2 && days.get(0L).net==100 && days.get(1L).net==-40;
    assert PaperArchive.csv(Collections.singletonList(state)).contains("'=bad,formula");
    String password="fixture-password";
    byte[] data=state.toString().getBytes("UTF-8");
    byte[] encrypted=PaperArchive.crypt(data,password.toCharArray(),true);
    assert Arrays.equals(data,PaperArchive.crypt(encrypted,password.toCharArray(),false));
    encrypted[32]^=1;
    try{PaperArchive.crypt(encrypted,password.toCharArray(),false);throw new AssertionError();}
    catch(javax.crypto.AEADBadTagException expected){}
    System.out.println("PASS daily basket history, CSV formula escaping, encrypted round trip and tamper rejection");
  }
}
