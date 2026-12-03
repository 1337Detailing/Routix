package com.routix.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Signal route portrait. Path projection is cached; drawing never traverses an entire GPX. */
final class RoutePreviewView extends View {
    private final RoutixTheme.Tokens theme;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private List<RouteStore.Point> samples=Collections.emptyList();
    private double minLat,maxLat,minLon,maxLon;
    private float startX,startY,endX,endY;
    private boolean ready;
    private float d;
    RoutePreviewView(Context context){super(context);theme=RoutixTheme.from(context);d=getResources().getDisplayMetrics().density;setWillNotDraw(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void setPoints(List<RouteStore.Point> points){
        samples=new ArrayList<>();ready=false;
        if(points!=null&&!points.isEmpty()){
            minLat=minLon=Double.POSITIVE_INFINITY;maxLat=maxLon=Double.NEGATIVE_INFINITY;
            int stride=Math.max(1,(int)Math.ceil(points.size()/900d));
            for(int i=0;i<points.size();i++){
                RouteStore.Point p=points.get(i);
                minLat=Math.min(minLat,p.lat);maxLat=Math.max(maxLat,p.lat);minLon=Math.min(minLon,p.lon);maxLon=Math.max(maxLon,p.lon);
                if(i==0||i==points.size()-1||i%stride==0||p.breakBefore||(i+1<points.size()&&points.get(i+1).breakBefore))samples.add(p);
            }
        }
        rebuild(getWidth(),getHeight());invalidate();
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){super.onSizeChanged(w,h,oldW,oldH);rebuild(w,h);}
    private void rebuild(int w,int h){
        path.reset();ready=false;
        if(samples.size()<2||w<=0||h<=0)return;
        double latSpan=Math.max(1e-8,maxLat-minLat),lonSpan=Math.max(1e-8,maxLon-minLon);
        double lonCorrection=Math.max(.15,Math.cos(Math.toRadians((minLat+maxLat)/2)));
        float pad=Math.min(Math.min(w,h)*.21f,19*d);
        double scale=Math.min((w-2*pad)/(lonSpan*lonCorrection),(h-2*pad)/latSpan);
        double ox=(w-lonSpan*lonCorrection*scale)/2,oy=(h-latSpan*scale)/2;
        for(int i=0;i<samples.size();i++){
            RouteStore.Point p=samples.get(i);
            float x=(float)(ox+(p.lon-minLon)*lonCorrection*scale),y=(float)(oy+(maxLat-p.lat)*scale);
            if(i==0){startX=x;startY=y;path.moveTo(x,y);}else if(p.breakBefore)path.moveTo(x,y);else path.lineTo(x,y);
            if(i==samples.size()-1){endX=x;endY=y;}
        }
        ready=true;
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);int w=getWidth(),h=getHeight();if(w<=0||h<=0)return;
        c.drawColor(theme.surface0);paint.setStyle(Paint.Style.STROKE);paint.setColor(theme.surface1);paint.setStrokeWidth(Math.max(1,d*.75f));
        float step=18*d;for(float x=step;x<w;x+=step)c.drawLine(x,0,x,h,paint);for(float y=step;y<h;y+=step)c.drawLine(0,y,w,y,paint);
        if(!ready)return;
        paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(theme.crust);paint.setStrokeWidth(7*d);c.drawPath(path,paint);
        paint.setColor(theme.accent);paint.setStrokeWidth(3.6f*d);c.drawPath(path,paint);
        paint.setStyle(Paint.Style.FILL);paint.setColor(theme.text);c.drawCircle(startX,startY,4.7f*d,paint);
        paint.setColor(theme.accent);c.drawCircle(endX,endY,5.5f*d,paint);paint.setColor(theme.onAccent());c.drawCircle(endX,endY,2.1f*d,paint);
    }
}
