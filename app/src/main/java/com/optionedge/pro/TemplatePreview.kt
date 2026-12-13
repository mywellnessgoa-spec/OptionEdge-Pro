package com.optionedge.pro
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.*
@Composable fun TemplatePreview(name:String, marketLegs:List<OptionLeg>?){
 val legs=marketLegs?:MarketAnalytics.templates.getValue(name).map{s->val k=100.0+s.offset;val intrinsic=if(s.call)max(0.0,100-k)else max(0.0,k-100);OptionLeg(k,intrinsic+3.0*exp(-abs(s.offset)/3.0),s.multiplier,s.call,s.buy)}
 val low=legs.minOf{it.strike};val high=legs.maxOf{it.strike};val pad=if(marketLegs==null)5.0 else max((high-low)*0.8,low*0.015)
 val values=(0..100).map{i->val x=low-pad+(high-low+2*pad)*i/100.0;legs.sumOf{l->val intrinsic=if(l.call)max(0.0,x-l.strike)else max(0.0,l.strike-x);(intrinsic-l.premium)*l.quantity*(if(l.buy)1 else -1)}}
 val minY=min(0.0,values.minOrNull()?:0.0);val maxY=max(0.0,values.maxOrNull()?:0.0);val span=max(0.001,maxY-minY);val axis=MaterialTheme.colorScheme.outline
 Canvas(Modifier.fillMaxWidth().height(84.dp).padding(4.dp)){
 fun y(v:Double)=size.height*(1-(v-minY)/span).toFloat()
 drawLine(axis,Offset(0f,y(0.0)),Offset(size.width,y(0.0)),strokeWidth=1.dp.toPx())
 for(i in 0 until values.lastIndex){val a=values[i];val b=values[i+1];val x1=size.width*i/100f;val x2=size.width*(i+1)/100f;val green=Color(0xff34d399);val red=Color(0xfff87171);if(a*b<0){val cross=x1+(x2-x1)*(abs(a)/(abs(a)+abs(b))).toFloat();drawLine(if(a>=0)green else red,Offset(x1,y(a)),Offset(cross,y(0.0)),2.dp.toPx());drawLine(if(b>=0)green else red,Offset(cross,y(0.0)),Offset(x2,y(b)),2.dp.toPx())}else drawLine(if(a+b>=0)green else red,Offset(x1,y(a)),Offset(x2,y(b)),2.dp.toPx())}
 }
}
