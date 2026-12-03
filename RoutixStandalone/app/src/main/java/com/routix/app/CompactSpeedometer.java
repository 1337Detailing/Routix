package com.routix.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.location.Location;
import android.os.SystemClock;
import android.view.View;

/** A header-owned speed display, never a floating window over map controls. */
final class CompactSpeedometer extends View {
    private final RoutixTheme.Tokens theme;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float speed;
    private long fixNanos;
    private boolean valid;
    private Location previousFix;
    private final Runnable expire=()->{valid=false;setContentDescription(getResources().getString(R.string.speed_unavailable));invalidate();};
    CompactSpeedometer(Context context){super(context);theme=RoutixTheme.from(context);setContentDescription(getResources().getString(R.string.speed_unavailable));}
    void update(Location location){
        removeCallbacks(expire);
        if(location==null){expire.run();return;}
        long now=SystemClock.elapsedRealtimeNanos(),age=now-location.getElapsedRealtimeNanos();
        boolean fresh=location.getElapsedRealtimeNanos()>0&&age>=0&&age<5000000000L;
        boolean precise=location.hasAccuracy()&&location.getAccuracy()<=35;
        float metresPerSecond=Float.NaN;
        if(fresh&&precise&&location.hasSpeed()&&Float.isFinite(location.getSpeed())&&location.getSpeed()>=0)metresPerSecond=location.getSpeed();
        else if(fresh&&precise&&previousFix!=null&&previousFix.hasAccuracy()&&previousFix.getAccuracy()<=35){
            long dt=location.getElapsedRealtimeNanos()-previousFix.getElapsedRealtimeNanos();
            if(dt>=500000000L&&dt<=10000000000L){
                float d=previousFix.distanceTo(location);
                float candidate=d/(dt/1000000000f);
                if(Float.isFinite(candidate)&&candidate>=0&&candidate<=70)metresPerSecond=candidate;
            }
        }
        valid=Float.isFinite(metresPerSecond);
        speed=valid?Math.max(0,metresPerSecond*3.6f):0;
        fixNanos=location.getElapsedRealtimeNanos();
        if(fresh&&precise)previousFix=new Location(location);
        setContentDescription(valid?getResources().getString(R.string.speed_accessibility,Math.round(speed)):getResources().getString(R.string.speed_unavailable));
        invalidate();if(valid)postDelayed(expire,Math.max(1,5000-age/1000000));
    }
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();if(valid){long remaining=5000-(SystemClock.elapsedRealtimeNanos()-fixNanos)/1000000;if(remaining<=0)expire.run();else postDelayed(expire,remaining);}}
    @Override protected void onDetachedFromWindow(){removeCallbacks(expire);super.onDetachedFromWindow();}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        float d=getResources().getDisplayMetrics().density,w=getWidth()/d,h=getHeight()/d;
        if(w<=0||h<=0)return;
        String value=valid?String.valueOf(Math.round(speed)):"—";
        paint.setStyle(Paint.Style.FILL);paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));
        paint.setTextSize(Math.min(34,h*.61f)*d);paint.setColor(theme.text);
        canvas.drawText(value,getWidth()/2f,h*.65f*d,paint);
        paint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));
        paint.setTextSize(10*d);paint.setColor(theme.muted());
        canvas.drawText("km/h",getWidth()/2f,(h-3)*d,paint);
    }
}
