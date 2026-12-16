package com.optionedge.pro;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.math.BigDecimal;
import java.util.TreeSet;
import org.json.*;

/** Read-only expiry curve computed from imported legs before the editor is changed. */
final class DraftPayoff extends View {
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Path curve = new Path();
  private final float[] x,y;
  private float zero;

  DraftPayoff(Context context, JSONObject state) throws JSONException {
    super(context);
    JSONArray legs=state.getJSONArray("legs");
    BigDecimal carry=ExpiryRisk.amount(state,"costs").negate()
        .subtract(ExpiryRisk.amount(state,"fee").multiply(BigDecimal.valueOf(legs.length())));
    TreeSet<Long> strikes=new TreeSet<>();
    for(int i=0;i<legs.length();i++)strikes.add(legs.getJSONObject(i).getLong("strike"));
    long padding=Math.max(Math.round(state.getDouble("spot")*.005), (strikes.last()-strikes.first())/3+1);
    strikes.add(Math.max(0,strikes.first()-padding));
    strikes.add(strikes.last()+padding);
    x=new float[strikes.size()];y=new float[x.length];
    float min=0,max=0;
    int i=0;
    for(long strike:strikes){
      x[i]=(float)(strike-strikes.first())/(strikes.last()-strikes.first());
      y[i]=ExpiryRisk.payoff(legs,strike,carry).floatValue();
      min=Math.min(min,y[i]);max=Math.max(max,y[i]);i++;
    }
    float span=Math.max(1,max-min);
    zero=max/span;
    for(i=0;i<y.length;i++)y[i]=(max-y[i])/span;
    setContentDescription("Estimated expiry payoff including fees. "+ExpiryRisk.describe(state));
    paint.setStyle(Paint.Style.STROKE);
  }

  protected void onSizeChanged(int w,int h,int oldW,int oldH){
    curve.reset();
    for(int i=0;i<x.length;i++){
      float v=h*(.1f+.8f*y[i]);
      if(i==0)curve.moveTo(x[i]*w,v);else curve.lineTo(x[i]*w,v);
    }
  }

  protected void onDraw(Canvas c){
    super.onDraw(c);
    paint.setColor(0xff6684a0);paint.setStrokeWidth(2);
    float baseline=getHeight()*(.1f+.8f*zero);
    c.drawLine(0,baseline,getWidth(),baseline,paint);
    paint.setColor(0xff44efb4);paint.setStrokeWidth(4);
    c.drawPath(curve,paint);
  }
}
