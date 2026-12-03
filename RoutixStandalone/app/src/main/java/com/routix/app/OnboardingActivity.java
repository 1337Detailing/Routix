package com.routix.app;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.content.Context;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

/** Single-step, system-language location permission screen. */
public final class OnboardingActivity extends AppCompatActivity {
    private static final int LOCATION_REQUEST=41;
    private SharedPreferences prefs;
    private RoutixTheme.Tokens theme;
    private Button action;
    private TextView status;
    private boolean launching;

    @Override protected void onCreate(Bundle savedState) {
        prefs=getSharedPreferences("routix",MODE_PRIVATE);
        setTheme(RoutixTheme.activityStyle(prefs));
        super.onCreate(savedState);
        theme=RoutixTheme.from(prefs);
        if(prefs.getBoolean("onboarding_complete",false)&&hasLocation()){launchApp();return;}
        RoutixTheme.systemBars(this,theme);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(theme.base);
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand=label("ROUTIX  /  SIGNAL",12,Typeface.BOLD,theme.readable(theme.accent));brand.setLetterSpacing(.17f);
        page.setPadding(dp(RoutixTheme.CORNER_LARGE),dp(RoutixTheme.CORNER_LARGE),
            dp(RoutixTheme.CORNER_LARGE),dp(RoutixTheme.CORNER_LARGE));

        View illustration=new LocationSymbol(this);
        illustration.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        page.addView(brand);add(page,illustration,20);illustration.getLayoutParams().height=dp(190);illustration.setBackground(RoutixTheme.surface(theme,theme.surface0,28,getResources().getDisplayMetrics().density));illustration.setClipToOutline(true);

        TextView permission=label(getString(R.string.permission_location_title),32,Typeface.BOLD,theme.text);
        add(page,permission,RoutixTheme.CORNER_LARGE);
        TextView detail=label(getString(R.string.permission_location_explanation),17,Typeface.NORMAL,theme.muted());
        add(page,detail,12);
        status=label("",14,Typeface.NORMAL,theme.muted());
        androidx.core.view.ViewCompat.setAccessibilityLiveRegion(status,View.ACCESSIBILITY_LIVE_REGION_POLITE);
        add(page,status,24);

        action=new Button(this);
        action.setAllCaps(false);
        action.setTextSize(18);
        action.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        action.setTextColor(theme.onAccent());
        action.setMinHeight(dp(56));
        action.setPadding(dp(16),dp(12),dp(16),dp(12));
        action.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(theme.tint(theme.accent)),
            RoutixTheme.surface(theme,theme.accent,RoutixTheme.CORNER,getResources().getDisplayMetrics().density),null));
        action.setOnClickListener(v->{if(prefs.getBoolean("haptics",true))v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);requestLocation();});
        add(page,action,RoutixTheme.CORNER_LARGE);
        if(savedState==null&&RoutixTheme.motion(prefs)){
            page.setAlpha(0f);page.setTranslationY(dp(12));
            page.animate().alpha(1f).translationY(0f).setDuration(RoutixTheme.MOTION_MEDIUM).start();
        }
        scroll.addView(page);
        setContentView(scroll);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(scroll,(v,in)->{
            androidx.core.graphics.Insets b=in.getInsets(
                androidx.core.view.WindowInsetsCompat.Type.systemBars()|
                androidx.core.view.WindowInsetsCompat.Type.displayCutout());
            v.setPadding(0,b.top,0,b.bottom);
            return in;
        });
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        refresh();
    }

    private boolean hasLocation() {
        return ContextCompat.checkSelfPermission(this,Manifest.permission.ACCESS_FINE_LOCATION)
            ==PackageManager.PERMISSION_GRANTED;
    }
    private boolean settingsRequired() {
        return prefs.getBoolean("location_requested",false)
            &&!ActivityCompat.shouldShowRequestPermissionRationale(this,Manifest.permission.ACCESS_FINE_LOCATION);
    }
    private void requestLocation() {
        if(hasLocation()){complete();return;}
        if(settingsRequired()){
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:"+getPackageName())));
            return;
        }
        prefs.edit().putBoolean("location_requested",true).apply();
        ActivityCompat.requestPermissions(this,
            new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},LOCATION_REQUEST);
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] result) {
        super.onRequestPermissionsResult(code,permissions,result);
        if(code==LOCATION_REQUEST){if(hasLocation())complete();else refresh();}
    }
    @Override protected void onResume() {
        super.onResume();
        if(action!=null){if(hasLocation())complete();else refresh();}
    }
    private void refresh() {
        if(action==null)return;
        boolean settings=settingsRequired();
        status.setText(settings?R.string.permission_status_settings:R.string.permission_location_status);
        action.setText(settings?R.string.permission_settings:R.string.permission_continue);
    }
    private void complete() {
        prefs.edit().putBoolean("onboarding_complete",true).putBoolean("privacy_notice_seen",true)
            .putBoolean("location_usage_accepted",true).apply();
        launchApp();
    }
    private void launchApp() {
        if(launching)return;
        launching=true;
        startActivity(new Intent(this,RoutixActivity.class));finish();
        if(RoutixTheme.motion(prefs))overridePendingTransition(android.R.anim.fade_in,android.R.anim.fade_out);
    }
    private void add(LinearLayout parent,View child,int marginTop) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(marginTop);parent.addView(child,lp);
    }
    private TextView label(String value,float size,int weight,int color) {
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);
        t.setTypeface(Typeface.create("sans-serif",weight));
        t.setTextColor(theme.readable(color));t.setIncludeFontPadding(false);
        t.setLineSpacing(dp(3),1f);return t;
    }
    private final class LocationSymbol extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path arrow=new Path();
        LocationSymbol(Context context){super(context);}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float w=getWidth(),h=getHeight(),d=getResources().getDisplayMetrics().density;
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(d);paint.setColor(theme.surface1);
            for(float x=0;x<w;x+=24*d)canvas.drawLine(x,0,x,h,paint);
            for(float y=0;y<h;y+=24*d)canvas.drawLine(0,y,w,y,paint);
            paint.setStrokeWidth(9*d);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setColor(theme.accent);
            arrow.reset();arrow.moveTo(w*.1f,h*.78f);arrow.lineTo(w*.28f,h*.78f);arrow.lineTo(w*.28f,h*.42f);arrow.lineTo(w*.57f,h*.42f);arrow.lineTo(w*.57f,h*.25f);arrow.lineTo(w*.85f,h*.25f);canvas.drawPath(arrow,paint);
            paint.setStyle(Paint.Style.FILL);paint.setColor(theme.text);canvas.drawCircle(w*.1f,h*.78f,7*d,paint);
            paint.setColor(theme.accent);canvas.drawCircle(w*.85f,h*.25f,13*d,paint);
            paint.setColor(theme.onAccent());canvas.drawCircle(w*.85f,h*.25f,5*d,paint);
        }
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
