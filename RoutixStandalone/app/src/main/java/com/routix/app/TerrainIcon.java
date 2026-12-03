package com.routix.app;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Signal pictograms: solid endpoints, directional paths and geometric controls. */
final class TerrainIcon extends Drawable {
    private final String kind;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    TerrainIcon(String kind,int color){this.kind=kind;p.setColor(color);p.setStrokeWidth(1.9f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
    private void dot(Canvas c,float x,float y,float r){p.setStyle(Paint.Style.FILL);c.drawCircle(x,y,r,p);p.setStyle(Paint.Style.STROKE);}
    private void path(Canvas c,float... xy){Path a=new Path();a.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)a.lineTo(xy[i],xy[i+1]);c.drawPath(a,p);}
    @Override public void draw(Canvas c){
        c.save();c.translate(getBounds().left,getBounds().top);c.scale(getBounds().width()/24f,getBounds().height()/24f);p.setStyle(Paint.Style.STROKE);
        switch(kind){
            case "map":case "north": {
                Path a=new Path();a.moveTo(20,4);a.lineTo(15,21);a.lineTo(10,14);a.lineTo(3,9);a.close();
                p.setStyle(Paint.Style.FILL);c.drawPath(a,p);break;
            }
            case "record":c.drawRoundRect(3,3,21,21,6,6,p);dot(c,12,12,4);break;
            case "routes":path(c,5,5,18,5,18,12,6,12,6,19,18,19);dot(c,5,5,2.4f);dot(c,18,19,2.4f);break;
            case "more":case "settings":
                c.drawLine(4,6,20,6,p);c.drawLine(4,12,20,12,p);c.drawLine(4,18,20,18,p);
                dot(c,9,6,2.7f);dot(c,16,12,2.7f);dot(c,7,18,2.7f);break;
            case "chevron":path(c,9,5,16,12,9,19);break;
            case "back":path(c,15,5,8,12,15,19);break;
            case "locate":c.drawCircle(12,12,7,p);dot(c,12,12,2.8f);c.drawLine(12,1,12,5,p);c.drawLine(12,19,12,23,p);c.drawLine(1,12,5,12,p);c.drawLine(19,12,23,12,p);break;
            case "star": {
                Path s=new Path();for(int i=0;i<10;i++){double a=-Math.PI/2+i*Math.PI/5;float r=i%2==0?9:4;float x=12+(float)Math.cos(a)*r,y=12+(float)Math.sin(a)*r;if(i==0)s.moveTo(x,y);else s.lineTo(x,y);}s.close();c.drawPath(s,p);break;
            }
            case "folder":path(c,3,8,3,5,10,5,13,8,21,8,21,20,3,20,3,8);break;
            case "add":c.drawLine(12,4,12,20,p);c.drawLine(4,12,20,12,p);break;
            case "search":c.drawCircle(10,10,6,p);c.drawLine(14.5f,14.5f,20,20,p);break;
            case "menu":default:dot(c,5,12,1.8f);dot(c,12,12,1.8f);dot(c,19,12,1.8f);break;
        }
        c.restore();
    }
    @Override public void setAlpha(int alpha){p.setAlpha(alpha);}
    @Override public void setColorFilter(ColorFilter filter){p.setColorFilter(filter);}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
