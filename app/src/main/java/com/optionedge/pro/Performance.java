package com.optionedge.pro;

import android.app.*;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

final class Performance {
  final MainActivity a;
  final Calendar month=Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"),Locale.US);
  final Dialog dialog;
  final LinearLayout page;
  static final int BG=0xff030e20, PANEL=0xff10243d, SUB=0xffaac4df, WHITE=0xffeff6ff,
      BLUE=0xff27dffe, GREEN=0xff4af1af, RED=0xffff8593;
  long selected=PaperReview.day(System.currentTimeMillis());
  Performance(MainActivity activity){
    a=activity;dialog=new Dialog(a,android.R.style.Theme_Material_NoActionBar);
    ScrollView scroll=new ScrollView(a);
    scroll.setBackgroundColor(BG);
    page=new LinearLayout(a);page.setOrientation(LinearLayout.VERTICAL);
    page.setPadding(a.dp(14),a.dp(24),a.dp(14),a.dp(32));
    scroll.addView(page);dialog.setContentView(scroll);
  }
  LinearLayout row(){
    LinearLayout r=new LinearLayout(a);
    page.addView(r,new LinearLayout.LayoutParams(-1,-2));return r;
  }
  TextView label(LinearLayout parent,String title,int size,int color,Runnable click){
    TextView v=new TextView(a);v.setText(title);v.setTextSize(size);v.setTextColor(color);
    v.setPadding(a.dp(2),a.dp(8),a.dp(2),a.dp(8));
    v.setGravity(parent==page?Gravity.START:Gravity.CENTER);
    LinearLayout.LayoutParams lp=parent==page?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1);
    lp.setMargins(a.dp(1),a.dp(2),a.dp(1),a.dp(2));
    parent.addView(v,lp);
    if(click!=null){v.setMinHeight(a.dp(48));v.setOnClickListener(x->click.run());}
    return v;
  }
  void show(){draw();dialog.show();}
  void move(int delta){month.set(Calendar.DAY_OF_MONTH,1);month.add(Calendar.MONTH,delta);selected=-1;draw();}
  void draw(){
    try{
      Map<Long,PaperArchive.Day> days=PaperArchive.days(a.ledger.list());
      page.removeAllViews();
      LinearLayout top=row();
      label(top,"‹ Home",16,BLUE,dialog::dismiss);
      label(top,"Paper P&L",17,WHITE,null);
      label(top,"↓ Export",16,BLUE,()->menu(a));
      LinearLayout nav=row();
      label(nav,"‹",24,BLUE,()->move(-1));
      TextView title=label(nav,String.format(Locale.US,"%tB %tY",month,month),20,WHITE,null);
      ((LinearLayout.LayoutParams)title.getLayoutParams()).weight=3;
      label(nav,"›",24,BLUE,()->move(1));
      month.set(Calendar.DAY_OF_MONTH,1);
      int length=month.getActualMaximum(Calendar.DAY_OF_MONTH);
      long first=PaperReview.day(month.getTimeInMillis());
      int win=0,loss=0,known=0;
      boolean incomplete=false;
      double total=0;
      for(long i=first;i<first+length;i++){
        PaperArchive.Day d=days.get(i);if(d==null)continue;
        if(d.incomplete){incomplete=true;continue;}
        known++;total=Book.sum(total,d.net);
        if(d.net>0)win++;if(d.net<0)loss++;
      }
      label(page,"Recorded net P&L    "+(known==0||incomplete?"—":PaperArchive.money(total)),20,total<0?RED:GREEN,null);
      int cols=5,offset=(month.get(Calendar.DAY_OF_WEEK)+5)%7;
      for(int i=0;i<length;i++)if((i+offset)%7>=5 && days.containsKey(first+i))cols=7;
      LinearLayout names=row();
      String[] weekdays={"Mon","Tue","Wed","Thu","Fri","Sat","Sun"};
      for(int i=0;i<cols;i++)label(names,weekdays[i],13,SUB,null);
      LinearLayout week=null;
      for(int i=-offset;i<length || (i+offset)%7!=0;i++){
        int col=(i+offset)%7;
        if(col>=cols)continue;
        if(col==0)week=row();
        if(i<0||i>=length){label(week,"",12,SUB,null);continue;}
        long day=first+i;
        PaperArchive.Day d=days.get(day);
        boolean valid=d!=null&&!d.incomplete;
        String n=valid?String.format(Locale.US,"%+,.0f",d.net):d==null?"—":"?";
        TextView v=label(week,(i+1)+"\n"+n,cols==5?13:11,!valid?SUB:d.net>0?GREEN:d.net<0?RED:WHITE,()->{selected=day;draw();});
        v.setMinHeight(a.dp(60));
        GradientDrawable box=new GradientDrawable();box.setCornerRadius(a.dp(7));
        box.setColor(!valid||d.net==0?PANEL:d.net>0?0xff07362e:0xff381c2a);
        if(day==selected)box.setStroke(a.dp(2),BLUE);
        v.setBackground(box);
      }
      label(page,win+" winning days     "+loss+" losing days     "+(known==0?"—":Math.round(100.0*win/known)+"% wins"),14,SUB,null);
      if(selected>=first && selected<first+length){
        PaperArchive.Day d=days.get(selected);
        label(page,PaperArchive.iso(selected)+"     "+(d==null?"No marks":d.amount()),17,BLUE,null);
        if(d!=null)label(page,d.details,15,WHITE,null);
      }
      label(page,"Managed paper baskets · IST · ₹ rounded in cells. Only recorded marks count. Missing days and paused baskets can leave gaps. ? means the opening mark is missing.",12,SUB,null);
    }catch(Exception ex){a.warn(ex);}
  }

  static void menu(MainActivity a){
    new AlertDialog.Builder(a).setTitle("Paper data & backup")
      .setItems(new String[]{"Daily P&L by basket · CSV","Baskets, plans and events · JSON","Encrypted basket backup","Restore into empty ledger"},(d,i)->{
        if(i<2)new AlertDialog.Builder(a).setMessage("This unencrypted file contains private trading data. Save it somewhere secure.")
          .setPositiveButton("Save",(x,y)->pick(a,i)).setNegativeButton("Cancel",null).show();
        else pick(a,i);
      }).show();
  }
  static void pick(MainActivity a,int i){
    Intent file=new Intent(i==3?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
    file.setType(new String[]{"text/csv","application/json","application/octet-stream","*/*"}[i]);
    if(i!=3)file.putExtra(Intent.EXTRA_TITLE,"OptionEdge-paper."+new String[]{"csv","json","oep"}[i]);
    a.startActivityForResult(file,8500+i);
  }
  static void file(MainActivity a,int i,android.net.Uri uri){
    if(i<2){transfer(a,i,uri,null);return;}
    EditText pass=new EditText(a);pass.setInputType(129);pass.setSaveEnabled(false);
    pass.setHint("At least 10 characters");
    new AlertDialog.Builder(a).setTitle(i==2?"Encrypt basket backup":"Restore paper baskets")
      .setMessage(i==2?"Keep your password safe. Only managed paper baskets, plans, events and marks are included.":"Only restore your own backup. The ledger must be empty. Open baskets return paused. Reopen Calendar to refresh.")
      .setView(pass).setNegativeButton("Cancel",null).setPositiveButton(i==2?"Encrypt":"Restore",(x,y)->{
        char[] secret=pass.getText().toString().toCharArray();pass.setText("");transfer(a,i,uri,secret);
      }).show();
  }
  static void transfer(MainActivity a,int i,android.net.Uri uri,char[] password){
    new Thread(()->{
      String msg;
      try{
        if(i==3){
          ByteArrayOutputStream bytes=new ByteArrayOutputStream();
          try(InputStream in=a.getContentResolver().openInputStream(uri)){
            byte[] buf=new byte[8192];int n;
            while((n=in.read(buf))!=-1){
              Book.check(bytes.size()+n<=PaperArchive.LIMIT,"Backup too large");bytes.write(buf,0,n);
            }
          }
          JSONObject backup=new JSONObject(new String(PaperArchive.crypt(bytes.toByteArray(),password,false),"UTF-8"));
          Book.check("paper-v1".equals(backup.getString("format")),"Unknown archive");
          a.ledger.restore(backup.getJSONArray("baskets"));
          msg="Paper baskets restored. Check Manager before resuming.";
        }else{
          List<JSONObject> states=a.ledger.list();
          byte[] data=(i==0?PaperArchive.csv(states):new JSONObject().put("format","paper-v1")
            .put("baskets",new JSONArray(states)).toString()).getBytes("UTF-8");
          if(i==2)data=PaperArchive.crypt(data,password,true);
          try(OutputStream out=a.getContentResolver().openOutputStream(uri,"wt")){out.write(data);}
          msg="Saved "+states.size()+" paper baskets";
        }
      }catch(Exception e){msg=i==3?"Restore failed. Check file, password and empty ledger.":"Save failed. Check destination, password and size (32 MB backup limit).";}
      finally{if(password!=null)Arrays.fill(password,'\0');}
      String result=msg;
      a.runOnUiThread(()->{if(!a.isDestroyed())Toast.makeText(a,result,Toast.LENGTH_LONG).show();});
    }).start();
  }
}
